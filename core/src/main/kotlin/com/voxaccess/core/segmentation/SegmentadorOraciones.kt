package com.voxaccess.core.segmentation

import java.text.BreakIterator
import java.util.Locale

class SegmentadorOraciones {

    companion object {
        private val REGEX_ESPACIOS = Regex("\\s+")
        private val REGEX_SIGLA_CON_PUNTOS = Regex("^(?:[\\p{L}]\\.){2,}$")
        private val REGEX_DECIMAL_FINAL = Regex(".*\\d+\\.$")
        private val REGEX_INICIO_DIGITO = Regex("^\\d.*")
        private val REGEX_FECHA_PARCIAL = Regex(".*\\b\\d{1,2}\\.$")
        private val REGEX_FECHA_CONTINUACION = Regex("^\\d{1,2}\\.\\d{2,4}\\b.*")

        private val ABREVIATURAS_ES = setOf(
            "dr", "dra", "sr", "sra", "srta", "prof", "profa", "ing", "lic", "arq", "mtro", "mtra",
            "ee", "uu", "ee. uu", "ee.uu", "eu", "etc", "pág", "págs", "pag", "pags",
            "vol", "núm", "num", "no", "art", "cap", "gob", "cia", "ud", "uds",
            "vs", "av", "calle", "tel", "a.m", "p.m", "m.n", "c.p", "col", "depto",
            "ej", "p.ej", "aprox", "fig", "s.a", "c.v", "d.c", "a.c"
        )

        private val ABREVIATURAS_EN = setOf(
            "mr", "mrs", "ms", "dr", "prof", "st", "jr", "sr", "vs", "etc",
            "e.g", "i.e", "u.s", "u.s.a", "u.k", "ph.d", "a.m", "p.m",
            "inc", "ltd", "corp", "dept", "fig", "no", "vol", "approx", "est",
            "jan", "feb", "mar", "apr", "aug", "sept", "oct", "nov", "dec"
        )

        private val TODAS_ABREVIATURAS = ABREVIATURAS_ES + ABREVIATURAS_EN
    }

    fun segmentar(texto: String, idioma: String = "es"): List<String> {
        val textoLimpio = texto.trim()
        if (textoLimpio.isEmpty()) return emptyList()

        val locale = if (idioma.startsWith("en", ignoreCase = true)) Locale.ENGLISH else Locale("es", "MX")
        val iterator = BreakIterator.getSentenceInstance(locale)
        iterator.setText(textoLimpio)

        val oracionesCandidatas = mutableListOf<String>()
        var start = iterator.first()
        var end = iterator.next()

        while (end != BreakIterator.DONE) {
            val oracion = textoLimpio.substring(start, end).trim()
            if (oracion.isNotEmpty()) {
                oracionesCandidatas.add(oracion)
            }
            start = end
            end = iterator.next()
        }

        // Unir oraciones cortadas por abreviaturas, siglas, fechas, decimales o iniciales usando StringBuilder
        val oracionesCorregidas = mutableListOf<String>()
        val buffer = StringBuilder()

        for (i in oracionesCandidatas.indices) {
            val actual = oracionesCandidatas[i]
            if (buffer.isNotEmpty()) {
                buffer.append(' ')
            }
            buffer.append(actual)

            val siguiente = oracionesCandidatas.getOrNull(i + 1)
            if (siguiente != null && debeFusionarseConSiguiente(actual, siguiente)) {
                continue
            }

            oracionesCorregidas.add(buffer.toString())
            buffer.setLength(0)
        }

        if (buffer.isNotEmpty()) {
            oracionesCorregidas.add(buffer.toString())
        }

        return oracionesCorregidas
    }

    private fun debeFusionarseConSiguiente(oracion: String, siguiente: String): Boolean {
        val limpia = oracion.trimEnd()
        if (!limpia.endsWith(".")) return false

        val siguienteLimpia = siguiente.trimStart()

        // Decimales o fechas partidas (ej. "3." + "14" o "12." + "05.2026")
        if (REGEX_FECHA_PARCIAL.matches(limpia) && REGEX_FECHA_CONTINUACION.matches(siguienteLimpia)) {
            return true
        }
        if (REGEX_DECIMAL_FINAL.matches(limpia) && REGEX_INICIO_DIGITO.matches(siguienteLimpia)) {
            return true
        }

        val palabras = limpia.split(REGEX_ESPACIOS)
        val ultimaConPunto = palabras.lastOrNull() ?: return false
        val ultimaSinPunto = ultimaConPunto.trimEnd('.').trimStart('(', '[', '"', '«', '“', '¡', '¿')
        if (ultimaSinPunto.isEmpty()) return false

        // Inicial suelta con punto, por ejemplo "J." o "A."
        if (ultimaSinPunto.length == 1 && ultimaSinPunto[0].isLetter()) {
            return true
        }

        // Siglas con puntos intercalados en español o inglés (ej. O.N.U., U.S.A., S.A., e.g., i.e.)
        val ultimaLimpiaConPunto = ultimaConPunto.trimStart('(', '[', '"', '«', '“', '¡', '¿')
        if (REGEX_SIGLA_CON_PUNTOS.matches(ultimaLimpiaConPunto)) {
            // Si la siguiente oración comienza con minúscula o número o conector, casi seguro continúa la misma oración
            val primerCaracterSiguiente = siguienteLimpia.firstOrNull()
            if (primerCaracterSiguiente != null &&
                (primerCaracterSiguiente.isLowerCase() || primerCaracterSiguiente.isDigit() || primerCaracterSiguiente == ',')
            ) {
                return true
            }
            // Siglas compuestas conocidas que normalmente preceden texto en la misma oración
            val lowerSinPunto = ultimaSinPunto.lowercase()
            if (lowerSinPunto in TODAS_ABREVIATURAS) {
                return true
            }
        }

        // Abreviatura conocida en español o inglés
        val palabraLower = ultimaSinPunto.lowercase()
        if (TODAS_ABREVIATURAS.contains(palabraLower)) {
            return true
        }

        // Casos compuestos como "EE. UU."
        if (palabras.size >= 2) {
            val par = "${palabras[palabras.size - 2].lowercase()} $palabraLower"
            if (par == "ee. uu" || par == "s. a" || par == "c. v") {
                return true
            }
        }

        // Número al final de la oración, por ejemplo "3." o "art. 5."
        if (ultimaSinPunto.all { it.isDigit() }) {
            return true
        }

        return false
    }
}
