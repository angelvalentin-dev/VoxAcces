package com.voxaccess.core.validator

import java.net.URI
import java.util.regex.Pattern

// Resultado sellado de la validación de una dirección web
sealed class ResultadoValidacionUrl {
    // Representa una dirección válida y normalizada
    data class Valida(val urlNormalizada: String) : ResultadoValidacionUrl()

    // Representa una dirección rechazada junto con su motivo accesible
    data class Invalida(val motivo: String) : ResultadoValidacionUrl()
}

// Valida, limpia y normaliza enlaces públicos seguros para lectura
object ValidadorUrl {

    // Patrón para ubicar una dirección web dentro de un texto libre
    private val PATRON_URL_TEXTO = Pattern.compile(
        "(?i)\\b((?:https?://|www\\d{0,3}[.]|[a-z0-9.\\-]+[.][a-z]{2,4}/)(?:[^\\s()<>]+|\\((?:[^\\s()<>]+|(?:\\([^\\s()<>]+\\)))*\\))+(?:\\((?:[^\\s()<>]+|(?:\\([^\\s()<>]+\\)))*\\)|[^\\s`!()\\[\\]{};:'\".,<>?«»“”‘’]))"
    )

    // Expresiones regulares para normalizar texto procedente de dictado por voz
    private val EXPRESION_ESPACIOS = Regex("\\s+")
    private val EXPRESION_PUNTO_DICTADO = Regex("\\s+punto\\s+", RegexOption.IGNORE_CASE)
    private val EXPRESION_BARRA_DICTADO = Regex("\\s+(?:barra|diagonal)\\s+", RegexOption.IGNORE_CASE)
    private val EXPRESION_DOS_PUNTOS_BARRAS = Regex("(?i)(https?)\\s*:\\s*/\\s*/\\s*")

    // Prefijos reservados para direcciones privadas o locales en IPv4
    private val PREFIJOS_IPV4_PRIVADAS = listOf(
        "127.",
        "10.",
        "192.168.",
        "169.254.",
        "172.16.", "172.17.", "172.18.", "172.19.",
        "172.20.", "172.21.", "172.22.", "172.23.",
        "172.24.", "172.25.", "172.26.", "172.27.",
        "172.28.", "172.29.", "172.30.", "172.31.",
        "0."
    )

    // Convierte palabras habladas y espacios sobrantes en una dirección editable
    fun limpiarTextoDictado(texto: String): String {
        var limpio = texto.trim()
        if (limpio.isEmpty()) return ""

        limpio = EXPRESION_ESPACIOS.replace(limpio, " ")
        limpio = EXPRESION_DOS_PUNTOS_BARRAS.replace(limpio, "$1://")
        limpio = EXPRESION_PUNTO_DICTADO.replace(limpio, ".")
        limpio = EXPRESION_BARRA_DICTADO.replace(limpio, "/")
        limpio = limpio
            .replace(" . ", ".")
            .replace(" .", ".")
            .replace(". ", ".")
            .replace(" / ", "/")
            .replace(" /", "/")
            .replace("/ ", "/")
            .trim()

        return limpio
    }

    // Extrae y valida la primera dirección web en un texto compartido
    fun extraerYValidar(texto: String): ResultadoValidacionUrl {
        val limpia = texto.trim()
        if (limpia.isEmpty()) {
            return ResultadoValidacionUrl.Invalida("El texto ingresado está vacío.")
        }

        val urlCandidata = if (limpia.startsWith("http://", ignoreCase = true) ||
            limpia.startsWith("https://", ignoreCase = true)
        ) {
            limpia.split(EXPRESION_ESPACIOS).firstOrNull() ?: limpia
        } else {
            val coincidencia = PATRON_URL_TEXTO.matcher(limpia)
            if (coincidencia.find()) {
                coincidencia.group(1)
            } else {
                return ResultadoValidacionUrl.Invalida(
                    "El enlace ingresado no es válido. Ingresa una dirección web pública con HTTPS."
                )
            }
        }

        return validarUrlDirecta(urlCandidata)
    }

    // Valida una dirección directa exigiendo esquema HTTPS y dominio público
    fun validarUrlDirecta(urlTexto: String): ResultadoValidacionUrl {
        var procesada = urlTexto.trim()

        if (esEsquemaProhibido(procesada)) {
            return ResultadoValidacionUrl.Invalida(
                "Esquema no permitido. Solo se permiten páginas web públicas HTTPS."
            )
        }

        // Agrega el esquema HTTPS cuando el usuario no lo incluye
        if (!procesada.startsWith("http://", ignoreCase = true) &&
            !procesada.startsWith("https://", ignoreCase = true)
        ) {
            procesada = "https://$procesada"
        }

        // Convierte direcciones HTTP simples a HTTPS seguro
        if (procesada.startsWith("http://", ignoreCase = true)) {
            procesada = "https://" + procesada.substring(7)
        }

        return validarUriInterna(procesada, exigirHttps = true)
    }

    // Valida el destino de cada salto durante una redirección HTTP
    fun validarUrlRedireccion(urlTexto: String, exigirHttps: Boolean = false): ResultadoValidacionUrl {
        val procesada = urlTexto.trim()
        if (procesada.isEmpty()) {
            return ResultadoValidacionUrl.Invalida("La redirección no contiene una dirección válida.")
        }
        if (esEsquemaProhibido(procesada)) {
            return ResultadoValidacionUrl.Invalida(
                "Redirección bloqueada: esquema no permitido."
            )
        }
        return validarUriInterna(procesada, exigirHttps = exigirHttps)
    }

    // Determina si un servidor corresponde a red local o privada
    fun esServidorPrivadoOLocal(servidor: String): Boolean {
        val servidorLimpio = servidor.trim()
            .removePrefix("[")
            .removeSuffix("]")
            .substringBefore('%')
            .lowercase()

        if (servidorLimpio.isEmpty()) return true

        // Rechaza nombres reservados de red local o interna
        if (servidorLimpio == "localhost" ||
            servidorLimpio.endsWith(".localhost") ||
            servidorLimpio.endsWith(".local") ||
            servidorLimpio.endsWith(".internal") ||
            servidorLimpio == "0.0.0.0"
        ) {
            return true
        }

        // Rechaza rangos privados y locales en IPv4
        if (PREFIJOS_IPV4_PRIVADAS.any { servidorLimpio.startsWith(it) }) {
            return true
        }

        // Rechaza el rango compartido de operador en IPv4
        if (servidorLimpio.startsWith("100.")) {
            val octetos = servidorLimpio.split(".")
            val segundo = octetos.getOrNull(1)?.toIntOrNull()
            if (octetos.size == 4 && segundo != null && segundo in 64..127) {
                return true
            }
        }

        // Rechaza rangos locales y privados en IPv6
        if (servidorLimpio.contains(":")) {
            return esIpv6LocalOPrivada(servidorLimpio)
        }

        return false
    }

    // Comprueba si una dirección IPv6 pertenece a rangos no públicos
    private fun esIpv6LocalOPrivada(ipv6: String): Boolean {
        val limpia = ipv6.lowercase()

        // Rechaza bucle local y dirección sin especificar en IPv6
        if (limpia == "::1" || limpia == "::" || limpia == "0:0:0:0:0:0:0:1" || limpia == "0:0:0:0:0:0:0:0") {
            return true
        }

        // Valida direcciones IPv4 incrustadas dentro de formato IPv6
        if (limpia.startsWith("::ffff:")) {
            val sufijo = limpia.removePrefix("::ffff:")
            if (sufijo.contains(".")) {
                return esServidorPrivadoOLocal(sufijo)
            }
            val partesHex = sufijo.split(":")
            if (partesHex.size == 2) {
                val alto = partesHex[0].toIntOrNull(16)
                val bajo = partesHex[1].toIntOrNull(16)
                if (alto != null && bajo != null) {
                    val ipv4 = "${(alto shr 8) and 0xFF}.${alto and 0xFF}.${(bajo shr 8) and 0xFF}.${bajo and 0xFF}"
                    return esServidorPrivadoOLocal(ipv4)
                }
            }
            return true
        }

        // Rechaza direcciones locales únicas y multidifusión en IPv6
        val primerBloque = limpia.substringBefore(":")
        if (primerBloque.length >= 2) {
            val dosPrimeros = primerBloque.take(2)
            if (dosPrimeros == "fc" || dosPrimeros == "fd") {
                return true
            }
            if (dosPrimeros == "ff") {
                return true
            }
        }

        // Rechaza direcciones de enlace local y sitio local en IPv6
        if (primerBloque.length >= 3) {
            val tresPrimeros = primerBloque.take(3)
            if (tresPrimeros == "fe8" || tresPrimeros == "fe9" || tresPrimeros == "fea" || tresPrimeros == "feb" ||
                tresPrimeros == "fec" || tresPrimeros == "fed" || tresPrimeros == "fee" || tresPrimeros == "fef"
            ) {
                return true
            }
        }

        // Rechaza variantes extendidas de ceros y bucle local
        val bloques = limpia.split(":").filter { it.isNotEmpty() }
        if (bloques.all { it.all { caracter -> caracter == '0' } } ||
            (bloques.isNotEmpty() && bloques.dropLast(1).all { it.all { caracter -> caracter == '0' } } && bloques.last().trimStart('0') == "1")
        ) {
            return true
        }

        return false
    }

    // Verifica si la dirección utiliza un esquema peligroso o local
    private fun esEsquemaProhibido(url: String): Boolean {
        val minusculas = url.lowercase()
        return minusculas.startsWith("javascript:") ||
            minusculas.startsWith("file:") ||
            minusculas.startsWith("content:") ||
            minusculas.startsWith("data:") ||
            minusculas.startsWith("ftp:") ||
            minusculas.startsWith("intent:")
    }

    // Analiza la URI interna verificando esquema, servidor y dominio público
    private fun validarUriInterna(urlNormalizada: String, exigirHttps: Boolean): ResultadoValidacionUrl {
        return try {
            val uri = URI(urlNormalizada)
            val esquema = uri.scheme?.lowercase()
            if (exigirHttps && esquema != "https") {
                return ResultadoValidacionUrl.Invalida(
                    "Solo se permiten direcciones web seguras HTTPS."
                )
            }
            if (!exigirHttps && esquema != "https" && esquema != "http") {
                return ResultadoValidacionUrl.Invalida(
                    "Esquema no permitido. Solo se permiten páginas web públicas."
                )
            }

            val servidor = uri.host ?: return ResultadoValidacionUrl.Invalida(
                "La dirección web no contiene un nombre de dominio válido."
            )

            if (esServidorPrivadoOLocal(servidor)) {
                return ResultadoValidacionUrl.Invalida(
                    "No se permiten direcciones locales ni privadas de red."
                )
            }

            val servidorMinusculas = servidor.lowercase()
            if (!servidorMinusculas.contains(".") && !servidorMinusculas.contains(":")) {
                return ResultadoValidacionUrl.Invalida(
                    "El dominio no parece válido. Debe incluir un sufijo público (ej. .com, .org, .mx)."
                )
            }

            ResultadoValidacionUrl.Valida(uri.toASCIIString())
        } catch (excepcion: Exception) {
            ResultadoValidacionUrl.Invalida(
                "El formato de la dirección web es inválido: ${excepcion.message}"
            )
        }
    }
}
