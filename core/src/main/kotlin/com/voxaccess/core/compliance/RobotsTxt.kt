package com.voxaccess.core.compliance

import java.net.URI

/**
 * Evalúa el cumplimiento del protocolo de exclusión de robots (RFC 9309).
 */
class RobotsTxt(private val reglasPorAgente: Map<String, List<ReglaRuta>>) {

    data class ReglaRuta(val esPermitido: Boolean, val prefijoRuta: String)

    /**
     * Indica si una ruta está permitida para VoxAccess o para agentes generales (*).
     */
    fun esRutaPermitida(ruta: String, agente: String = "VoxAccess"): Boolean {
        val rutaLimpia = if (ruta.startsWith("/")) ruta else "/$ruta"

        // Reglas específicas para VoxAccess
        reglasPorAgente[agente.lowercase()]?.let { reglas ->
            val resultado = evaluarReglas(reglas, rutaLimpia)
            if (resultado != null) return resultado
        }

        // Reglas comodín para cualquier agente
        reglasPorAgente["*"]?.let { reglas ->
            val resultado = evaluarReglas(reglas, rutaLimpia)
            if (resultado != null) return resultado
        }

        // Sin reglas aplicables, se permite por defecto
        return true
    }

    private fun evaluarReglas(reglas: List<ReglaRuta>, ruta: String): Boolean? {
        // Recorrido directo sin crear listas temporales: gana la regla coincidente más larga
        var mejorRegla: ReglaRuta? = null
        var mejorLongitud = -1

        for (regla in reglas) {
            val prefijo = regla.prefijoRuta
            if (prefijo.isEmpty()) continue

            val coincide = if (prefijo.endsWith("$")) {
                ruta.length == prefijo.length - 1 && ruta.regionMatches(0, prefijo, 0, prefijo.length - 1)
            } else {
                ruta.startsWith(prefijo)
            }

            if (coincide) {
                val longitud = prefijo.length
                if (longitud > mejorLongitud || (longitud == mejorLongitud && regla.esPermitido)) {
                    mejorLongitud = longitud
                    mejorRegla = regla
                }
            }
        }

        return mejorRegla?.esPermitido
    }

    companion object {
        val PERMITIR_TODO = RobotsTxt(emptyMap())

        /**
         * Lee el contenido de un archivo robots.txt sin crear listas intermedias innecesarias.
         */
        fun parsear(contenido: String): RobotsTxt {
            val mapa = mutableMapOf<String, MutableList<ReglaRuta>>()
            val agentesActuales = mutableListOf<String>()
            var huboReglaEnGrupo = false

            for (linea in contenido.lineSequence()) {
                val lineaSinComentarios = linea.substringBefore('#').trim()
                if (lineaSinComentarios.isEmpty()) continue

                val indiceSeparador = lineaSinComentarios.indexOf(':')
                if (indiceSeparador <= 0) continue

                val directiva = lineaSinComentarios.substring(0, indiceSeparador).trim().lowercase()
                val valor = lineaSinComentarios.substring(indiceSeparador + 1).trim()

                when (directiva) {
                    "user-agent" -> {
                        if (huboReglaEnGrupo) {
                            agentesActuales.clear()
                            huboReglaEnGrupo = false
                        }
                        if (valor.isNotEmpty()) {
                            agentesActuales.add(valor.lowercase())
                        }
                    }
                    "disallow" -> {
                        huboReglaEnGrupo = true
                        if (valor.isNotEmpty()) {
                            for (agente in agentesActuales) {
                                mapa.getOrPut(agente) { mutableListOf() }
                                    .add(ReglaRuta(esPermitido = false, prefijoRuta = valor))
                            }
                        }
                    }
                    "allow" -> {
                        huboReglaEnGrupo = true
                        if (valor.isNotEmpty()) {
                            for (agente in agentesActuales) {
                                mapa.getOrPut(agente) { mutableListOf() }
                                    .add(ReglaRuta(esPermitido = true, prefijoRuta = valor))
                            }
                        }
                    }
                }
            }

            return RobotsTxt(mapa)
        }

        fun obtenerUrlRobots(urlArticulo: String): String {
            val uri = URI(urlArticulo)
            val puertoStr = if (uri.port != -1 && uri.port != 80 && uri.port != 443) ":${uri.port}" else ""
            return "${uri.scheme}://${uri.host}$puertoStr/robots.txt"
        }
    }
}
