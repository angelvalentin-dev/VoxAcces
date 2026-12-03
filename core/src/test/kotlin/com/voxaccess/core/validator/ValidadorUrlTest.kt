package com.voxaccess.core.validator

import org.junit.Assert.*
import org.junit.Test

class ValidadorUrlTest {

    @Test
    fun testNormalizacionHttpAHttps_CP03() {
        val resultado = ValidadorUrl.validarUrlDirecta("http://es.wikipedia.org/wiki/P%C3%A9njamo")
        assertTrue(resultado is ResultadoValidacionUrl.Valida)
        val valida = resultado as ResultadoValidacionUrl.Valida
        assertEquals("https://es.wikipedia.org/wiki/P%C3%A9njamo", valida.urlNormalizada)
    }

    @Test
    fun testRechazoEsquemaInvalidoOIpPrivada_CP04() {
        // IP privada
        val resIp = ValidadorUrl.validarUrlDirecta("http://192.168.1.1/articulo")
        assertTrue(resIp is ResultadoValidacionUrl.Invalida)

        // Esquema javascript
        val resJs = ValidadorUrl.validarUrlDirecta("javascript:alert(1)")
        assertTrue(resJs is ResultadoValidacionUrl.Invalida)

        // Esquema file
        val resFile = ValidadorUrl.validarUrlDirecta("file:///etc/passwd")
        assertTrue(resFile is ResultadoValidacionUrl.Invalida)

        // Texto sin enlace
        val resTexto = ValidadorUrl.extraerYValidar("solo texto sin enlace")
        assertTrue(resTexto is ResultadoValidacionUrl.Invalida)
    }

    @Test
    fun testBloqueoRangosLocalesIpv6YLinkLocal() {
        val urlsBloqueadas = listOf(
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

        for (url in urlsBloqueadas) {
            val res = ValidadorUrl.validarUrlDirecta(url)
            assertTrue("Debió bloquearse: $url", res is ResultadoValidacionUrl.Invalida)
        }
    }

    @Test
    fun testLimpiezaTextoDictadoPorVoz() {
        assertEquals(
            "es.wikipedia.org/wiki/accesibilidad",
            ValidadorUrl.limpiarTextoDictado("   es punto wikipedia punto org barra wiki barra accesibilidad  ")
        )
        assertEquals(
            "https://www.bbc.com/mundo",
            ValidadorUrl.limpiarTextoDictado("  https : / / www . bbc . com / mundo  ")
        )
    }

    @Test
    fun testExtraccionDesdeTextoCompartido_CP02() {
        val textoCompartido = "Mira este artículo de la BBC: https://www.bbc.com/mundo/noticias-12345 ¡muy interesante!"
        val resultado = ValidadorUrl.extraerYValidar(textoCompartido)
        assertTrue(resultado is ResultadoValidacionUrl.Valida)
        val valida = resultado as ResultadoValidacionUrl.Valida
        assertEquals("https://www.bbc.com/mundo/noticias-12345", valida.urlNormalizada)
    }
}
