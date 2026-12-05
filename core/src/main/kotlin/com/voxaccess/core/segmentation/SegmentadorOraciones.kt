package com.voxaccess.core.segmentation

import java.text.BreakIterator
import java.util.Locale

// Divide texto en oraciones evitando cortes erróneos por abreviaturas o números
class SegmentadorOraciones {

    companion object {
        // Expresiones regulares para detectar siglas, fechas y decimales partidos
        private val EXPRESION_ESPACIOS = Regex("\\s+")
        private val EXPRESION_SIGLA_CON_PUNTOS = Regex("^(?:[\\p{L}]\\.){2,}$")
        private val EXPRESION_DECIMAL_FINAL = Regex(".*\\d+\\.$")
        private val EXPRESION_INICIO_DIGITO = Regex("^\\d.*")
        private val EXPRESION_FECHA_PARCIAL = Regex(".*\\b\\d{1,2}\\.$")
        private val EXPRESION_FECHA_CONTINUACION = Regex("^\\d{1,2}\\.\\d{2,4}\\b.*")

        // Abreviaturas frecuentes en español que no terminan una oración
        private val ABREVIATURAS_ES = setOf(
            "dr", "dra", "sr", "sra", "srta", "prof", "profa", "ing", "lic", "arq", "mtro", "mtra",
            "ee", "uu", "ee. uu", "ee.uu", "eu", "etc", "pág", "págs", "pag", "pags",
            "vol", "núm", "num", "no", "art", "cap", "gob", "cia", "ud", "uds",
            "vs", "av", "calle", "tel", "a.m", "p.m", "m.n", "c.p", "col", "depto",
            "ej", "p.ej", "aprox", "fig", "s.a", "c.v", "d.c", "a.c"
        )

        // Abreviaturas frecuentes en inglés que no terminan una oración
        private val ABREVIATURAS_EN = setOf(
            "mr", "mrs", "ms", "dr", "prof", "st", "jr", "sr", "vs", "etc",
            "e.g", "i.e", "u.s", "u.s.a", "u.k", "ph.d", "a.m", "p.m",
            "inc", "ltd", "corp", "dept", "fig", "no", "vol", "approx", "est",
            "jan", "feb", "mar", "apr", "aug", "sept", "oct", "nov", "dec"
        )

        // Conjunto unificado de abreviaturas protegidas en ambos idiomas
        private val TODAS_ABREVIATURAS = ABREVIATURAS_ES + ABREVIATURAS_EN
    }

    // Segmenta un texto en oraciones limpias y corrige cortes falsos
    fun segmentar(texto: String, idioma: String = "es"): List<String> {
        val textoLimpio = texto.trim()
        if (textoLimpio.isEmpty()) return emptyList()

        // Obtiene límites iniciales de oración según el idioma indicado
        val configuracionRegional = if (idioma.startsWith("en", ignoreCase = true)) Locale.ENGLISH else Locale("es", "MX")
        val iterador = BreakIterator.getSentenceInstance(configuracionRegional)
        iterador.setText(textoLimpio)

        val oracionesCandidatas = mutableListOf<String>()
        var inicio = iterador.first()
        var fin = iterador.next()

        while (fin != BreakIterator.DONE) {
            val oracion = textoLimpio.substring(inicio, fin).trim()
            if (oracion.isNotEmpty()) {
                oracionesCandidatas.add(oracion)
            }
            inicio = fin
            fin = iterador.next()
        }

        // Recombina fragmentos partidos por abreviaturas, siglas, fechas o decimales
        val oracionesCorregidas = mutableListOf<String>()
        val acumulador = StringBuilder()

        for (indice in oracionesCandidatas.indices) {
            val actual = oracionesCandidatas[indice]
            if (acumulador.isNotEmpty()) {
                acumulador.append(' ')
            }
            acumulador.append(actual)

            val siguiente = oracionesCandidatas.getOrNull(indice + 1)
            if (siguiente != null && debeFusionarseConSiguiente(actual, siguiente)) {
                continue
            }

            oracionesCorregidas.add(acumulador.toString())
            acumulador.setLength(0)
        }

        if (acumulador.isNotEmpty()) {
            oracionesCorregidas.add(acumulador.toString())
        }

        return oracionesCorregidas
    }

    // Determina si dos fragmentos consecutivos pertenecen a la misma oración
    private fun debeFusionarseConSiguiente(oracion: String, siguiente: String): Boolean {
        val limpia = oracion.trimEnd()
        if (!limpia.endsWith(".")) return false

        val siguienteLimpia = siguiente.trimStart()

        // Detecta fechas numéricas o decimales divididos en el punto
        if (EXPRESION_FECHA_PARCIAL.matches(limpia) && EXPRESION_FECHA_CONTINUACION.matches(siguienteLimpia)) {
            return true
        }
        if (EXPRESION_DECIMAL_FINAL.matches(limpia) && EXPRESION_INICIO_DIGITO.matches(siguienteLimpia)) {
            return true
        }

        val palabras = limpia.split(EXPRESION_ESPACIOS)
        val ultimaConPunto = palabras.lastOrNull() ?: return false
        val ultimaSinPunto = ultimaConPunto.trimEnd('.').trimStart('(', '[', '"', '«', '“', '¡', '¿')
        if (ultimaSinPunto.isEmpty()) return false

        // Protege iniciales de una letra seguidas de punto
        if (ultimaSinPunto.length == 1 && ultimaSinPunto[0].isLetter()) {
            return true
        }

        // Protege siglas con puntos intercalados cuando la frase continúa
        val ultimaLimpiaConPunto = ultimaConPunto.trimStart('(', '[', '"', '«', '“', '¡', '¿')
        if (EXPRESION_SIGLA_CON_PUNTOS.matches(ultimaLimpiaConPunto)) {
            val primerCaracterSiguiente = siguienteLimpia.firstOrNull()
            if (primerCaracterSiguiente != null &&
                (primerCaracterSiguiente.isLowerCase() || primerCaracterSiguiente.isDigit() || primerCaracterSiguiente == ',')
            ) {
                return true
            }
            val minusculasSinPunto = ultimaSinPunto.lowercase()
            if (minusculasSinPunto in TODAS_ABREVIATURAS) {
                return true
            }
        }

        // Protege abreviaturas conocidas en español o inglés
        val palabraMinusculas = ultimaSinPunto.lowercase()
        if (TODAS_ABREVIATURAS.contains(palabraMinusculas)) {
            return true
        }

        // Protege abreviaturas compuestas de dos términos separados por espacio
        if (palabras.size >= 2) {
            val par = "${palabras[palabras.size - 2].lowercase()} $palabraMinusculas"
            if (par == "ee. uu" || par == "s. a" || par == "c. v") {
                return true
            }
        }

        // Protege numeraciones terminadas en punto antes de su contenido
        if (ultimaSinPunto.all { it.isDigit() }) {
            return true
        }

        return false
    }
}
