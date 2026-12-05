package com.voxaccess.core.validator

import org.junit.Assert.*
import org.junit.Test

// Pruebas unitarias para la validación y limpieza de direcciones web
class PruebasValidadorUrl {

    // Comprueba la promoción automática de direcciones HTTP a HTTPS
    @Test
    fun pruebaNormalizacionHttpAHttps_CP03() {
        val resultado = ValidadorUrl.validarUrlDirecta("http://es.wikipedia.org/wiki/P%C3%A9njamo")
        assertTrue(resultado is ResultadoValidacionUrl.Valida)
        val valida = resultado as ResultadoValidacionUrl.Valida
        assertEquals("https://es.wikipedia.org/wiki/P%C3%A9njamo", valida.urlNormalizada)
    }

    // Comprueba el rechazo de esquemas peligrosos, redes privadas y texto vacío
    @Test
    fun pruebaRechazoEsquemaInvalidoOIpPrivada_CP04() {
        // Verifica el bloqueo de una dirección IP privada
        val resultadoIp = ValidadorUrl.validarUrlDirecta("http://192.168.1.1/articulo")
        assertTrue(resultadoIp is ResultadoValidacionUrl.Invalida)

        // Verifica el bloqueo del esquema javascript
        val resultadoJs = ValidadorUrl.validarUrlDirecta("javascript:alert(1)")
        assertTrue(resultadoJs is ResultadoValidacionUrl.Invalida)

        // Verifica el bloqueo del esquema de archivo local
        val resultadoArchivo = ValidadorUrl.validarUrlDirecta("file:///etc/passwd")
        assertTrue(resultadoArchivo is ResultadoValidacionUrl.Invalida)

        // Verifica el rechazo de texto sin dirección web
        val resultadoTexto = ValidadorUrl.extraerYValidar("solo texto sin enlace")
        assertTrue(resultadoTexto is ResultadoValidacionUrl.Invalida)
    }

    // Comprueba el bloqueo de rangos privados y locales IPv4 e IPv6
    @Test
    fun pruebaBloqueoRangosLocalesIpv6YEnlaceLocal() {
        val enlacesBloqueados = listOf(
            "https://[::1]/admin",
            "https://[fe80::1]/local",
            "https://[fc00::1]/privada",
            "https://[fd12:3456:789a::1]/privada",
            "https://[::ffff:127.0.0.1]/mapeada",
            "https://[::ffff:192.168.0.10]/mapeada",
            "https://169.254.169.254/latest/meta-data/",
            "https://100.64.0.1/cgnat",
            "https://servidor.local/intranet"
        )

        for (url in enlacesBloqueados) {
            val resultado = ValidadorUrl.validarUrlDirecta(url)
            assertTrue("Debió bloquearse: $url", resultado is ResultadoValidacionUrl.Invalida)
        }
    }

    // Comprueba la limpieza de expresiones dictadas por voz
    @Test
    fun pruebaLimpiezaTextoDictadoPorVoz() {
        assertEquals(
            "es.wikipedia.org/wiki/accesibilidad",
            ValidadorUrl.limpiarTextoDictado("   es punto wikipedia punto org barra wiki barra accesibilidad  ")
        )
        assertEquals(
            "https://www.bbc.com/mundo",
            ValidadorUrl.limpiarTextoDictado("  https : / / www . bbc . com / mundo  ")
        )
    }

    // Comprueba la extracción de una dirección dentro de texto compartido
    @Test
    fun pruebaExtraccionDesdeTextoCompartido_CP02() {
        val textoCompartido = "Mira este artículo de la BBC: https://www.bbc.com/mundo/noticias-12345 ¡muy interesante!"
        val resultado = ValidadorUrl.extraerYValidar(textoCompartido)
        assertTrue(resultado is ResultadoValidacionUrl.Valida)
        val valida = resultado as ResultadoValidacionUrl.Valida
        assertEquals("https://www.bbc.com/mundo/noticias-12345", valida.urlNormalizada)
    }
}
