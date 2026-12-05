package com.voxaccess.core.compliance

import org.junit.Assert.*
import org.junit.Test

// Pruebas unitarias para el análisis y evaluación de reglas robots.txt
class PruebasRobotsTxt {

    // Verifica permisos, prohibiciones y excepciones específicas en robots.txt
    @Test
    fun pruebaReglasPermitirYProhibir_CP05() {
        val contenidoRobots = """
            User-agent: *
            Disallow: /privado/
            Disallow: /admin/
            Allow: /privado/publico.html
            
            User-agent: VoxAccess
            Disallow: /no-voxaccess/
        """.trimIndent()

        val robots = RobotsTxt.analizar(contenidoRobots)

        // Verifica que una ruta sin restricciones esté permitida
        assertTrue(robots.esRutaPermitida("/articulos/noticia-1"))

        // Verifica que una ruta bajo sección prohibida sea rechazada
        assertFalse(robots.esRutaPermitida("/privado/secreto.html"))

        // Verifica que prevalezca una excepción más específica permitida
        assertTrue(robots.esRutaPermitida("/privado/publico.html"))

        // Verifica que se respete la restricción específica para VoxAccess
        assertFalse(robots.esRutaPermitida("/no-voxaccess/articulo", agente = "VoxAccess"))
    }
}
