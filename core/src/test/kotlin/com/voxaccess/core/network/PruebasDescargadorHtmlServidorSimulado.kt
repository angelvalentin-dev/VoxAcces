package com.voxaccess.core.network

import com.voxaccess.core.validator.ResultadoValidacionUrl
import com.voxaccess.core.validator.ValidadorUrl
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

// Pruebas unitarias del descargador HTML usando un servidor web simulado
class PruebasDescargadorHtmlServidorSimulado {

    // Servidor HTTP local simulado para cada caso de prueba
    private lateinit var servidor: MockWebServer

    // Inicia el servidor HTTP simulado antes de cada prueba
    @Before
    fun configurar() {
        servidor = MockWebServer()
        servidor.start()
    }

    // Detiene el servidor HTTP simulado al terminar cada prueba
    @After
    fun cerrar() {
        servidor.shutdown()
    }

    // Comprueba el bloqueo de redirecciones hacia direcciones privadas o locales
    @Test
    fun pruebaRedireccionesHaciaIpPrivadaOIpv6LocalSonBloqueadas() {
        val destinosBloqueados = listOf(
            301 to "http://127.0.0.1/interno",
            302 to "http://192.168.1.1/router",
            307 to "http://[::1]/loopback",
            308 to "http://[fe80::1]/linklocal",
            302 to "http://[fc00::1]/ula",
            301 to "file:///etc/passwd"
        )

        val descargador = DescargadorHtml(
            verificarRobots = false,
            validadorSaltoRedireccion = { url ->
                ValidadorUrl.validarUrlRedireccion(url, exigirHttps = false)
            }
        )

        for ((codigo, destino) in destinosBloqueados) {
            servidor.enqueue(
                MockResponse()
                    .setResponseCode(codigo)
                    .addHeader("Location", destino)
            )

            val resultado = descargador.descargar(servidor.url("/inicio").toString())
            assertTrue(
                "Se esperaba bloqueo para redirección $codigo hacia $destino",
                resultado is ResultadoDescarga.Error
            )
            val error = resultado as ResultadoDescarga.Error
            assertEquals(403, error.codigoHttp)
        }
    }

    // Comprueba que una redirección permitida entregue el HTML final
    @Test
    fun pruebaRedireccionValidaSigueSaltoYRetornaHtml() {
        servidor.enqueue(
            MockResponse()
                .setResponseCode(302)
                .addHeader("Location", "/destino")
        )
        servidor.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("<html><body><article><p>Contenido final tras redirección.</p></article></body></html>")
        )

        val descargador = DescargadorHtml(
            verificarRobots = false,
            validadorSaltoRedireccion = { url -> ResultadoValidacionUrl.Valida(url) }
        )

        val resultado = descargador.descargar(servidor.url("/origen").toString())
        assertTrue(resultado is ResultadoDescarga.Exito)
        val exito = resultado as ResultadoDescarga.Exito
        assertTrue(exito.urlFinal.endsWith("/destino"))
        assertTrue(exito.html.contains("Contenido final tras redirección"))
    }

    // Comprueba que robots.txt se reevalúe al cambiar de servidor en redirecciones
    @Test
    fun pruebaRobotsTxtSeReevaluaAlCambiarDeDominioEnRedireccion() {
        val servidorDestino = MockWebServer()
        servidorDestino.start()
        try {
            servidorDestino.dispatcher = object : Dispatcher() {
                // Responde con restricción robots.txt en el servidor de destino
                override fun dispatch(solicitud: RecordedRequest): MockResponse {
                    return when (solicitud.path) {
                        "/robots.txt" -> MockResponse()
                            .setResponseCode(200)
                            .setBody("User-agent: *\nDisallow: /restringido/\n")
                        else -> MockResponse()
                            .setResponseCode(200)
                            .setBody("<html><body>No debería descargarse</body></html>")
                    }
                }
            }

            // Simula un cambio de dominio redirigiendo entre dos servidores distintos
            val urlOrigen = "http://localhost:${servidor.port}/salto"
            val urlDestino = "http://127.0.0.1:${servidorDestino.port}/restringido/articulo"

            servidor.dispatcher = object : Dispatcher() {
                // Redirige la ruta de salto hacia el servidor restringido
                override fun dispatch(solicitud: RecordedRequest): MockResponse {
                    return when (solicitud.path) {
                        "/robots.txt" -> MockResponse().setResponseCode(404)
                        "/salto" -> MockResponse()
                            .setResponseCode(301)
                            .addHeader("Location", urlDestino)
                        else -> MockResponse().setResponseCode(404)
                    }
                }
            }

            val descargador = DescargadorHtml(
                verificarRobots = true,
                validadorSaltoRedireccion = { url -> ResultadoValidacionUrl.Valida(url) }
            )

            val resultado = descargador.descargar(urlOrigen)
            assertTrue("Debe bloquearse al cambiar de dominio con Disallow en robots.txt", resultado is ResultadoDescarga.Error)
            val error = resultado as ResultadoDescarga.Error
            assertEquals(403, error.codigoHttp)
            assertTrue(error.mensajeAccesible.contains("robots.txt", ignoreCase = true))
        } finally {
            servidorDestino.shutdown()
        }
    }

    // Comprueba que errores 404 y 5xx en robots.txt no impidan descargar
    @Test
    fun pruebaRobotsTxtCon404Y5xxPermiteDescargaSinFallo() {
        // Simula ausencia de archivo robots.txt con código 404
        servidor.dispatcher = object : Dispatcher() {
            // Responde 404 para robots.txt y 200 para el artículo
            override fun dispatch(solicitud: RecordedRequest): MockResponse {
                return when (solicitud.path) {
                    "/robots.txt" -> MockResponse().setResponseCode(404)
                    "/articulo" -> MockResponse().setResponseCode(200).setBody("<html><body>Hola 404</body></html>")
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }
        val descargador404 = DescargadorHtml(verificarRobots = true)
        val resultado404 = descargador404.descargar(servidor.url("/articulo").toString())
        assertTrue(resultado404 is ResultadoDescarga.Exito)

        // Simula error temporal del servidor en robots.txt con código 503
        servidor.dispatcher = object : Dispatcher() {
            // Responde 503 para robots.txt y 200 para el artículo
            override fun dispatch(solicitud: RecordedRequest): MockResponse {
                return when (solicitud.path) {
                    "/robots.txt" -> MockResponse().setResponseCode(503)
                    "/articulo" -> MockResponse().setResponseCode(200).setBody("<html><body>Hola 503</body></html>")
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }
        val descargador5xx = DescargadorHtml(verificarRobots = true)
        val resultado5xx = descargador5xx.descargar(servidor.url("/articulo").toString())
        assertTrue(resultado5xx is ResultadoDescarga.Exito)
    }

    // Comprueba el rechazo de documentos que superan el tope de bytes
    @Test
    fun pruebaLimiteDeTamanoHtmlBloqueaRespuestasMayoresAlTope() {
        val cuerpoGrande = "a".repeat(2048)
        servidor.enqueue(MockResponse().setResponseCode(200).setBody(cuerpoGrande))

        val descargador = DescargadorHtml(
            verificarRobots = false,
            maximoBytesHtml = 1024L
        )

        val resultado = descargador.descargar(servidor.url("/grande").toString())
        assertTrue(resultado is ResultadoDescarga.Error)
        val error = resultado as ResultadoDescarga.Error
        assertEquals(413, error.codigoHttp)
    }
}
