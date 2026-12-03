package com.voxaccess.core.extractor

import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

/**
 * Convierte tablas HTML en listas secuenciales comprensibles para lectores de pantalla.
 * Anuncia el total de filas y columnas, soporta celdas combinadas (colspan y rowspan)
 * y evita recorridos repetidos sobre la misma tabla.
 */
class ConversorTablasAccesibles {

    private data class CeldaOriginal(
        val texto: String,
        val esEncabezado: Boolean,
        val colspan: Int,
        val rowspan: Int
    )

    private data class FilaExtraida(
        val celdas: List<CeldaOriginal>,
        val esSoloEncabezados: Boolean
    )

    fun convertirTablasEnDocumento(doc: Document): Int {
        // Recorrer de adentro hacia afuera evita volver a procesar tablas ya reemplazadas
        val tablas = doc.select("table").reversed()
        var convertidas = 0

        for (tabla in tablas) {
            if (tabla.parent() == null) continue

            val role = tabla.attr("role")
            if (role.equals("presentation", ignoreCase = true) ||
                role.equals("none", ignoreCase = true)
            ) {
                limpiarTablaMaquetacion(tabla)
                continue
            }

            val caption = tabla.children().firstOrNull { it.tagName().equals("caption", ignoreCase = true) }
                ?.text()?.trim()

            val filasExtraidas = extraerFilasDirectas(tabla)
            if (esTablaDatos(caption, filasExtraidas)) {
                val textoAccesible = transformarTablaATexto(caption, filasExtraidas)
                if (textoAccesible.isNotEmpty()) {
                    val pReemplazo = doc.createElement("p")
                    pReemplazo.attr("class", "vox-tabla-accesible")
                    pReemplazo.text(textoAccesible)
                    tabla.replaceWith(pReemplazo)
                    convertidas++
                }
            } else {
                limpiarTablaMaquetacion(tabla)
            }
        }

        return convertidas
    }

    private fun limpiarTablaMaquetacion(tabla: Element) {
        val texto = tabla.text().trim()
        if (texto.isEmpty()) {
            tabla.remove()
        }
    }

    /**
     * Extrae en una sola pasada las filas directas de la tabla (thead, tbody, tfoot o tr directos),
     * sin re-seleccionar nodos repetidamente.
     */
    private fun extraerFilasDirectas(tabla: Element): List<FilaExtraida> {
        val filas = mutableListOf<FilaExtraida>()

        fun procesarTr(tr: Element) {
            val celdas = mutableListOf<CeldaOriginal>()
            var cantidadTh = 0

            for (hijo in tr.children()) {
                val tag = hijo.tagName().lowercase()
                if (tag != "td" && tag != "th") continue

                val esTh = tag == "th"
                if (esTh) cantidadTh++

                val colspan = hijo.attr("colspan").toIntOrNull()?.coerceIn(1, 50) ?: 1
                val rowspan = hijo.attr("rowspan").toIntOrNull()?.coerceIn(1, 100) ?: 1

                celdas.add(
                    CeldaOriginal(
                        texto = hijo.text().trim(),
                        esEncabezado = esTh,
                        colspan = colspan,
                        rowspan = rowspan
                    )
                )
            }

            if (celdas.isNotEmpty()) {
                filas.add(
                    FilaExtraida(
                        celdas = celdas,
                        esSoloEncabezados = cantidadTh == celdas.size
                    )
                )
            }
        }

        for (hijo in tabla.children()) {
            when (hijo.tagName().lowercase()) {
                "tr" -> procesarTr(hijo)
                "thead", "tbody", "tfoot" -> {
                    for (sub in hijo.children()) {
                        if (sub.tagName().equals("tr", ignoreCase = true)) {
                            procesarTr(sub)
                        }
                    }
                }
            }
        }

        return filas
    }

    private fun esTablaDatos(caption: String?, filas: List<FilaExtraida>): Boolean {
        if (filas.isEmpty()) return false
        if (!caption.isNullOrEmpty()) return true
        if (filas.any { fila -> fila.celdas.any { it.esEncabezado } }) return true

        if (filas.size >= 2) {
            val columnasPrimeraFila = filas[0].celdas.sumOf { it.colspan }
            if (columnasPrimeraFila >= 2) return true
        }

        return false
    }

    private fun transformarTablaATexto(caption: String?, filas: List<FilaExtraida>): String {
        if (filas.isEmpty()) return ""

        // Construir matriz 2D lógica resolviendo colspan y rowspan
        val matriz = mutableListOf<MutableList<String?>>()
        var maxColumnas = 0

        for (r in filas.indices) {
            while (matriz.size <= r) {
                matriz.add(mutableListOf())
            }
            var colActual = 0

            for (celda in filas[r].celdas) {
                // Avanzar hasta la primera columna libre en esta fila
                while (colActual < matriz[r].size && matriz[r][colActual] != null) {
                    colActual++
                }

                for (dr in 0 until celda.rowspan) {
                    val filaDestino = r + dr
                    while (matriz.size <= filaDestino) {
                        matriz.add(mutableListOf())
                    }
                    val listaFila = matriz[filaDestino]
                    val colFinal = colActual + celda.colspan
                    while (listaFila.size < colFinal) {
                        listaFila.add(null)
                    }
                    for (dc in 0 until celda.colspan) {
                        if (listaFila[colActual + dc] == null) {
                            listaFila[colActual + dc] = celda.texto
                        }
                    }
                }

                colActual += celda.colspan
                if (colActual > maxColumnas) {
                    maxColumnas = colActual
                }
            }
        }

        if (maxColumnas == 0) return ""

        // Determinar fila de encabezados
        val indiceFilaEncabezado = filas.indexOfFirst { it.esSoloEncabezados }
            .takeIf { it >= 0 }
            ?: if (filas.size > 1 && filas[0].celdas.any { it.esEncabezado }) 0 else -1

        val encabezados: List<String> = when {
            indiceFilaEncabezado >= 0 -> matriz[indiceFilaEncabezado].map { it.orEmpty() }
            matriz.isNotEmpty() -> matriz[0].map { it.orEmpty() }
            else -> emptyList()
        }

        val filasDatosIndices = matriz.indices.filter { idx ->
            !(idx == indiceFilaEncabezado && matriz.size > 1)
        }
        val totalFilasDatos = filasDatosIndices.size

        val sb = StringBuilder()
        val descripcionDimensiones = "$totalFilasDatos ${if (totalFilasDatos == 1) "fila" else "filas"}, " +
            "$maxColumnas ${if (maxColumnas == 1) "columna" else "columnas"}"

        if (!caption.isNullOrEmpty()) {
            sb.append("Tabla: ").append(caption).append(" (").append(descripcionDimensiones).append("). ")
        } else {
            sb.append("Tabla de datos (").append(descripcionDimensiones).append("). ")
        }

        var numFila = 1
        for (r in filasDatosIndices) {
            val filaCeldas = matriz[r]
            val fragmentosCeldas = mutableListOf<String>()

            for (c in 0 until maxColumnas) {
                val celdaTexto = filaCeldas.getOrNull(c)?.trim().orEmpty()
                if (celdaTexto.isEmpty()) continue

                val nombreColumna = encabezados.getOrNull(c)?.trim()
                if (!nombreColumna.isNullOrEmpty() && !nombreColumna.equals(celdaTexto, ignoreCase = true)) {
                    fragmentosCeldas.add("$nombreColumna: $celdaTexto")
                } else {
                    fragmentosCeldas.add(celdaTexto)
                }
            }

            if (fragmentosCeldas.isNotEmpty()) {
                sb.append("Fila ").append(numFila).append(": ")
                sb.append(fragmentosCeldas.joinToString("; "))
                sb.append(". ")
                numFila++
            }
        }

        return sb.toString().trim()
    }
}
