package com.voxaccess.core.validator

import java.net.URI
import java.util.regex.Pattern

sealed class ResultadoValidacionUrl {
    data class Valida(val urlNormalizada: String) : ResultadoValidacionUrl()
    data class Invalida(val motivo: String) : ResultadoValidacionUrl()
}

object ValidadorUrl {

    private val PATRON_URL_TEXTO = Pattern.compile(
        "(?i)\\b((?:https?://|www\\d{0,3}[.]|[a-z0-9.\\-]+[.][a-z]{2,4}/)(?:[^\\s()<>]+|\\((?:[^\\s()<>]+|(?:\\([^\\s()<>]+\\)))*\\))+(?:\\((?:[^\\s()<>]+|(?:\\([^\\s()<>]+\\)))*\\)|[^\\s`!()\\[\\]{};:'\".,<>?«»“”‘’]))"
    )

    private val REGEX_ESPACIOS = Regex("\\s+")
    private val REGEX_PUNTO_DICTADO = Regex("\\s+punto\\s+", RegexOption.IGNORE_CASE)
    private val REGEX_BARRA_DICTADO = Regex("\\s+(?:barra|diagonal)\\s+", RegexOption.IGNORE_CASE)
    private val REGEX_DOS_PUNTOS_BARRAS = Regex("(?i)(https?)\\s*:\\s*/\\s*/\\s*")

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

    /**
     * Limpia espacios sobrantes y expresiones habituales del dictado por voz
     * para colocar una dirección editable en el campo de entrada.
     */
    fun limpiarTextoDictado(texto: String): String {
        var limpio = texto.trim()
        if (limpio.isEmpty()) return ""

        limpio = REGEX_ESPACIOS.replace(limpio, " ")
        limpio = REGEX_DOS_PUNTOS_BARRAS.replace(limpio, "$1://")
        limpio = REGEX_PUNTO_DICTADO.replace(limpio, ".")
        limpio = REGEX_BARRA_DICTADO.replace(limpio, "/")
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

    /**
     * Busca y valida la primera URL de un texto compartido o pegado.
     */
    fun extraerYValidar(texto: String): ResultadoValidacionUrl {
        val limpia = texto.trim()
        if (limpia.isEmpty()) {
            return ResultadoValidacionUrl.Invalida("El texto ingresado está vacío.")
        }

        val urlCandidata = if (limpia.startsWith("http://", ignoreCase = true) ||
            limpia.startsWith("https://", ignoreCase = true)
        ) {
            limpia.split(REGEX_ESPACIOS).firstOrNull() ?: limpia
        } else {
            val matcher = PATRON_URL_TEXTO.matcher(limpia)
            if (matcher.find()) {
                matcher.group(1)
            } else {
                return ResultadoValidacionUrl.Invalida(
                    "El enlace ingresado no es válido. Ingresa una dirección web pública con HTTPS."
                )
            }
        }

        return validarUrlDirecta(urlCandidata)
    }

    /**
     * Valida una URL con HTTPS, dominio público y esquema permitido.
     */
    fun validarUrlDirecta(urlStr: String): ResultadoValidacionUrl {
        var procesada = urlStr.trim()

        if (esEsquemaProhibido(procesada)) {
            return ResultadoValidacionUrl.Invalida(
                "Esquema no permitido. Solo se permiten páginas web públicas HTTPS."
            )
        }

        // Agregar https:// si falta el esquema
        if (!procesada.startsWith("http://", ignoreCase = true) &&
            !procesada.startsWith("https://", ignoreCase = true)
        ) {
            procesada = "https://$procesada"
        }

        // Forzar HTTPS
        if (procesada.startsWith("http://", ignoreCase = true)) {
            procesada = "https://" + procesada.substring(7)
        }

        return validarUriInterna(procesada, exigirHttps = true)
    }

    /**
     * Valida cada salto en una redirección HTTP (301, 302, 307, 308).
     * Bloquea esquemas inseguros y cualquier dirección local o privada IPv4/IPv6.
     */
    fun validarUrlRedireccion(urlStr: String, exigirHttps: Boolean = false): ResultadoValidacionUrl {
        val procesada = urlStr.trim()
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

    /**
     * Determina si un host corresponde a localhost, red privada IPv4 o rango local IPv6.
     */
    fun esHostPrivadoOLocal(host: String): Boolean {
        val hostLimpio = host.trim()
            .removePrefix("[")
            .removeSuffix("]")
            .substringBefore('%')
            .lowercase()

        if (hostLimpio.isEmpty()) return true

        if (hostLimpio == "localhost" ||
            hostLimpio.endsWith(".localhost") ||
            hostLimpio.endsWith(".local") ||
            hostLimpio.endsWith(".internal") ||
            hostLimpio == "0.0.0.0"
        ) {
            return true
        }

        // Rangos privados/locales IPv4
        if (PREFIJOS_IPV4_PRIVADAS.any { hostLimpio.startsWith(it) }) {
            return true
        }
        // CGNAT 100.64.0.0/10
        if (hostLimpio.startsWith("100.")) {
            val octetos = hostLimpio.split(".")
            val segundo = octetos.getOrNull(1)?.toIntOrNull()
            if (octetos.size == 4 && segundo != null && segundo in 64..127) {
                return true
            }
        }

        // Rangos locales/privados IPv6
        if (hostLimpio.contains(":")) {
            return esIpv6LocalOPrivada(hostLimpio)
        }

        return false
    }

    private fun esIpv6LocalOPrivada(ipv6: String): Boolean {
        val limpia = ipv6.lowercase()

        // Loopback (::1) y sin especificar (::)
        if (limpia == "::1" || limpia == "::" || limpia == "0:0:0:0:0:0:0:1" || limpia == "0:0:0:0:0:0:0:0") {
            return true
        }

        // IPv4 mapeada en IPv6 (::ffff:127.0.0.1 o ::ffff:7f00:1)
        if (limpia.startsWith("::ffff:")) {
            val sufijo = limpia.removePrefix("::ffff:")
            if (sufijo.contains(".")) {
                return esHostPrivadoOLocal(sufijo)
            }
            // Formato hexadecimal ::ffff:XXXX:YYYY
            val partesHex = sufijo.split(":")
            if (partesHex.size == 2) {
                val alto = partesHex[0].toIntOrNull(16)
                val bajo = partesHex[1].toIntOrNull(16)
                if (alto != null && bajo != null) {
                    val ipv4 = "${(alto shr 8) and 0xFF}.${alto and 0xFF}.${(bajo shr 8) and 0xFF}.${bajo and 0xFF}"
                    return esHostPrivadoOLocal(ipv4)
                }
            }
            return true
        }

        // Unique Local Addresses fc00::/7 (fc00..fdff)
        val primerBloque = limpia.substringBefore(":")
        if (primerBloque.length >= 2) {
            val dosPrimeros = primerBloque.take(2)
            if (dosPrimeros == "fc" || dosPrimeros == "fd") {
                return true
            }
            // Multicast ff00::/8
            if (dosPrimeros == "ff") {
                return true
            }
        }

        // Link-local fe80::/10 (fe80..febf) y site-local fec0::/10
        if (primerBloque.length >= 3) {
            val tresPrimeros = primerBloque.take(3)
            if (tresPrimeros == "fe8" || tresPrimeros == "fe9" || tresPrimeros == "fea" || tresPrimeros == "feb" ||
                tresPrimeros == "fec" || tresPrimeros == "fed" || tresPrimeros == "fee" || tresPrimeros == "fef"
            ) {
                return true
            }
        }

        // Cualquier dirección compuesta solo por ceros y un 1 final
        val bloques = limpia.split(":").filter { it.isNotEmpty() }
        if (bloques.all { it.all { c -> c == '0' } } ||
            (bloques.isNotEmpty() && bloques.dropLast(1).all { it.all { c -> c == '0' } } && bloques.last().trimStart('0') == "1")
        ) {
            return true
        }

        return false
    }

    private fun esEsquemaProhibido(url: String): Boolean {
        val lower = url.lowercase()
        return lower.startsWith("javascript:") ||
            lower.startsWith("file:") ||
            lower.startsWith("content:") ||
            lower.startsWith("data:") ||
            lower.startsWith("ftp:") ||
            lower.startsWith("intent:")
    }

    private fun validarUriInterna(urlNormalizada: String, exigirHttps: Boolean): ResultadoValidacionUrl {
        return try {
            val uri = URI(urlNormalizada)
            val scheme = uri.scheme?.lowercase()
            if (exigirHttps && scheme != "https") {
                return ResultadoValidacionUrl.Invalida(
                    "Solo se permiten direcciones web seguras HTTPS."
                )
            }
            if (!exigirHttps && scheme != "https" && scheme != "http") {
                return ResultadoValidacionUrl.Invalida(
                    "Esquema no permitido. Solo se permiten páginas web públicas."
                )
            }

            val host = uri.host ?: return ResultadoValidacionUrl.Invalida(
                "La dirección web no contiene un nombre de dominio válido."
            )

            if (esHostPrivadoOLocal(host)) {
                return ResultadoValidacionUrl.Invalida(
                    "No se permiten direcciones locales ni privadas de red."
                )
            }

            val hostLower = host.lowercase()
            if (!hostLower.contains(".") && !hostLower.contains(":")) {
                return ResultadoValidacionUrl.Invalida(
                    "El dominio no parece válido. Debe incluir un sufijo público (ej. .com, .org, .mx)."
                )
            }

            ResultadoValidacionUrl.Valida(uri.toASCIIString())
        } catch (e: Exception) {
            ResultadoValidacionUrl.Invalida(
                "El formato de la dirección web es inválido: ${e.message}"
            )
        }
    }
}
