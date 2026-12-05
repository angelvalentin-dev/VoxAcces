package com.voxaccess.core.extractor

import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

// Convierte tablas HTML de datos en párrafos secuenciales accesibles
class ConversorTablasAccesibles {

    // Representa una celda HTML con sus dimensiones combinadas
    private data class CeldaOriginal(
        val texto: String,
        val esEncabezado: Boolean,
        val columnasCombinadas: Int,
        val filasCombinadas: Int
    )

    // Agrupa las celdas extraídas de una fila HTML
    private data class FilaExtraida(
        val celdas: List<CeldaOriginal>,
        val esSoloEncabezados: Boolean
    )

    // Reemplaza tablas de datos en el documento por texto secuencial
    fun convertirTablasEnDocumento(documento: Document): Int {
        // Recorre desde tablas internas hacia externas para evitar reprocesamiento
        val tablas = documento.select("table").reversed()
        var convertidas = 0

        for (tabla in tablas) {
            if (tabla.parent() == null) continue

            val rol = tabla.attr("role")
            if (rol.equals("presentation", ignoreCase = true) ||
                rol.equals("none", ignoreCase = true)
            ) {
                limpiarTablaMaquetacion(tabla)
                continue
            }

            val tituloTabla = tabla.children().firstOrNull { it.tagName().equals("caption", ignoreCase = true) }
                ?.text()?.trim()

            val filasExtraidas = extraerFilasDirectas(tabla)
            if (esTablaDatos(tituloTabla, filasExtraidas)) {
                val textoAccesible = transformarTablaATexto(tituloTabla, filasExtraidas)
                if (textoAccesible.isNotEmpty()) {
                    val parrafoReemplazo = documento.createElement("p")
                    parrafoReemplazo.attr("class", "vox-tabla-accesible")
                    parrafoReemplazo.text(textoAccesible)
                    tabla.replaceWith(parrafoReemplazo)
                    convertidas++
                }
            } else {
                limpiarTablaMaquetacion(tabla)
            }
        }

        return convertidas
    }

    // Elimina tablas usadas solo para maquetación cuando están vacías
    private fun limpiarTablaMaquetacion(tabla: Element) {
        val texto = tabla.text().trim()
        if (texto.isEmpty()) {
            tabla.remove()
        }
    }

    // Extrae en una sola pasada las filas directas de la tabla
    private fun extraerFilasDirectas(tabla: Element): List<FilaExtraida> {
        val filas = mutableListOf<FilaExtraida>()

        // Extrae todas las celdas válidas de una fila HTML
        fun procesarFila(filaElemento: Element) {
            val celdas = mutableListOf<CeldaOriginal>()
            var cantidadEncabezados = 0

            for (hijo in filaElemento.children()) {
                val etiqueta = hijo.tagName().lowercase()
                if (etiqueta != "td" && etiqueta != "th") continue

                val esCeldaEncabezado = etiqueta == "th"
                if (esCeldaEncabezado) cantidadEncabezados++

                val columnasCombinadas = hijo.attr("colspan").toIntOrNull()?.coerceIn(1, 50) ?: 1
                val filasCombinadas = hijo.attr("rowspan").toIntOrNull()?.coerceIn(1, 100) ?: 1

                celdas.add(
                    CeldaOriginal(
                        texto = hijo.text().trim(),
                        esEncabezado = esCeldaEncabezado,
                        columnasCombinadas = columnasCombinadas,
                        filasCombinadas = filasCombinadas
                    )
                )
            }

            if (celdas.isNotEmpty()) {
                filas.add(
                    FilaExtraida(
                        celdas = celdas,
                        esSoloEncabezados = cantidadEncabezados == celdas.size
                    )
                )
            }
        }

        for (hijo in tabla.children()) {
            when (hijo.tagName().lowercase()) {
                "tr" -> procesarFila(hijo)
                "thead", "tbody", "tfoot" -> {
                    for (subElemento in hijo.children()) {
                        if (subElemento.tagName().equals("tr", ignoreCase = true)) {
                            procesarFila(subElemento)
                        }
                    }
                }
            }
        }

        return filas
    }

    // Determina si la estructura corresponde a una tabla de datos real
    private fun esTablaDatos(tituloTabla: String?, filas: List<FilaExtraida>): Boolean {
        if (filas.isEmpty()) return false
        if (!tituloTabla.isNullOrEmpty()) return true
        if (filas.any { fila -> fila.celdas.any { it.esEncabezado } }) return true

        if (filas.size >= 2) {
            val columnasPrimeraFila = filas[0].celdas.sumOf { it.columnasCombinadas }
            if (columnasPrimeraFila >= 2) return true
        }

        return false
    }

    // Construye la representación textual fila por fila resolviendo celdas combinadas
    private fun transformarTablaATexto(tituloTabla: String?, filas: List<FilaExtraida>): String {
        if (filas.isEmpty()) return ""

        // Expande la tabla a una matriz bidimensional lógica
        val matriz = mutableListOf<MutableList<String?>>()
        var maximoColumnas = 0

        for (indiceFila in filas.indices) {
            while (matriz.size <= indiceFila) {
                matriz.add(mutableListOf())
            }
            var columnaActual = 0

            for (celda in filas[indiceFila].celdas) {
                // Avanza hasta la primera columna libre en la fila actual
                while (columnaActual < matriz[indiceFila].size && matriz[indiceFila][columnaActual] != null) {
                    columnaActual++
                }

                for (desplazamientoFila in 0 until celda.filasCombinadas) {
                    val filaDestino = indiceFila + desplazamientoFila
                    while (matriz.size <= filaDestino) {
                        matriz.add(mutableListOf())
                    }
                    val listaFila = matriz[filaDestino]
                    val columnaFinal = columnaActual + celda.columnasCombinadas
                    while (listaFila.size < columnaFinal) {
                        listaFila.add(null)
                    }
                    for (desplazamientoColumna in 0 until celda.columnasCombinadas) {
                        if (listaFila[columnaActual + desplazamientoColumna] == null) {
                            listaFila[columnaActual + desplazamientoColumna] = celda.texto
                        }
                    }
                }

                columnaActual += celda.columnasCombinadas
                if (columnaActual > maximoColumnas) {
                    maximoColumnas = columnaActual
                }
            }
        }

        if (maximoColumnas == 0) return ""

        // Identifica la fila que contiene los encabezados de columna
        val indiceFilaEncabezado = filas.indexOfFirst { it.esSoloEncabezados }
            .takeIf { it >= 0 }
            ?: if (filas.size > 1 && filas[0].celdas.any { it.esEncabezado }) 0 else -1

        val encabezados: List<String> = when {
            indiceFilaEncabezado >= 0 -> matriz[indiceFilaEncabezado].map { it.orEmpty() }
            matriz.isNotEmpty() -> matriz[0].map { it.orEmpty() }
            else -> emptyList()
        }

        val indicesFilasDatos = matriz.indices.filter { indice ->
            !(indice == indiceFilaEncabezado && matriz.size > 1)
        }
        val totalFilasDatos = indicesFilasDatos.size

        // Redacta el encabezado descriptivo con el tamaño de la tabla
        val constructorTexto = StringBuilder()
        val descripcionDimensiones = "$totalFilasDatos ${if (totalFilasDatos == 1) "fila" else "filas"}, " +
            "$maximoColumnas ${if (maximoColumnas == 1) "columna" else "columnas"}"

        if (!tituloTabla.isNullOrEmpty()) {
            constructorTexto.append("Tabla: ").append(tituloTabla).append(" (").append(descripcionDimensiones).append("). ")
        } else {
            constructorTexto.append("Tabla de datos (").append(descripcionDimensiones).append("). ")
        }

        // Emite cada fila asociando cada celda con su encabezado
        var numeroFila = 1
        for (indiceFila in indicesFilasDatos) {
            val filaCeldas = matriz[indiceFila]
            val fragmentosCeldas = mutableListOf<String>()

            for (indiceColumna in 0 until maximoColumnas) {
                val celdaTexto = filaCeldas.getOrNull(indiceColumna)?.trim().orEmpty()
                if (celdaTexto.isEmpty()) continue

                val nombreColumna = encabezados.getOrNull(indiceColumna)?.trim()
                if (!nombreColumna.isNullOrEmpty() && !nombreColumna.equals(celdaTexto, ignoreCase = true)) {
                    fragmentosCeldas.add("$nombreColumna: $celdaTexto")
                } else {
                    fragmentosCeldas.add(celdaTexto)
                }
            }

            if (fragmentosCeldas.isNotEmpty()) {
                constructorTexto.append("Fila ").append(numeroFila).append(": ")
                constructorTexto.append(fragmentosCeldas.joinToString("; "))
                constructorTexto.append(". ")
                numeroFila++
            }
        }

        return constructorTexto.toString().trim()
    }
}
