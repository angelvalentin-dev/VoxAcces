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

class DescargadorHtmlMockWebServerTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun testRedirecciones301_302_307_308HaciaIpPrivadaOIpv6LocalSonBloqueadas() {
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
            server.enqueue(
                MockResponse()
                    .setResponseCode(codigo)
                    .addHeader("Location", destino)
            )

            val resultado = descargador.descargar(server.url("/inicio").toString())
            assertTrue(
                "Se esperaba bloqueo para redirección $codigo hacia $destino",
                resultado is ResultadoDescarga.Error
            )
            val error = resultado as ResultadoDescarga.Error
            assertEquals(403, error.codigoHttp)
        }
    }

    @Test
    fun testRedireccionValidaSigueSaltoYRetornaHtml() {
        server.enqueue(
            MockResponse()
                .setResponseCode(302)
                .addHeader("Location", "/destino")
        )
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("<html><body><article><p>Contenido final tras redirección.</p></article></body></html>")
        )

        val descargador = DescargadorHtml(
            verificarRobots = false,
            validadorSaltoRedireccion = { url -> ResultadoValidacionUrl.Valida(url) }
        )

        val resultado = descargador.descargar(server.url("/origen").toString())
        assertTrue(resultado is ResultadoDescarga.Exito)
        val exito = resultado as ResultadoDescarga.Exito
        assertTrue(exito.urlFinal.endsWith("/destino"))
        assertTrue(exito.html.contains("Contenido final tras redirección"))
    }

    @Test
    fun testRobotsTxtSeReevaluaAlCambiarDeDominioEnRedireccion() {
        val serverDestino = MockWebServer()
        serverDestino.start()
        try {
            serverDestino.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    return when (request.path) {
                        "/robots.txt" -> MockResponse()
                            .setResponseCode(200)
                            .setBody("User-agent: *\nDisallow: /restringido/\n")
                        else -> MockResponse()
                            .setResponseCode(200)
                            .setBody("<html><body>No debería descargarse</body></html>")
                    }
                }
            }

            // En el servidor origen, robots.txt devuelve 404 (permitir todo) y /salto redirige a serverDestino (otro host/puerto)
            // Para simular cambio de dominio (host distinto), usamos "localhost" vs "127.0.0.1"
            val urlOrigen = "http://localhost:${server.port}/salto"
            val urlDestino = "http://127.0.0.1:${serverDestino.port}/restringido/articulo"

            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    return when (request.path) {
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
            serverDestino.shutdown()
        }
    }

    @Test
    fun testRobotsTxtCon404Y5xxPermiteDescargaSinFallo() {
        // Caso 404
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                return when (request.path) {
                    "/robots.txt" -> MockResponse().setResponseCode(404)
                    "/articulo" -> MockResponse().setResponseCode(200).setBody("<html><body>Hola 404</body></html>")
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }
        val descargador404 = DescargadorHtml(verificarRobots = true)
        val res404 = descargador404.descargar(server.url("/articulo").toString())
        assertTrue(res404 is ResultadoDescarga.Exito)

        // Caso 503
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                return when (request.path) {
                    "/robots.txt" -> MockResponse().setResponseCode(503)
                    "/articulo" -> MockResponse().setResponseCode(200).setBody("<html><body>Hola 503</body></html>")
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }
        val descargador5xx = DescargadorHtml(verificarRobots = true)
        val res5xx = descargador5xx.descargar(server.url("/articulo").toString())
        assertTrue(res5xx is ResultadoDescarga.Exito)
    }

    @Test
    fun testLimiteDeTamanoHtmlBloqueaRespuestasMayoresAlTope() {
        val cuerpoGrande = "a".repeat(2048)
        server.enqueue(MockResponse().setResponseCode(200).setBody(cuerpoGrande))

        val descargador = DescargadorHtml(
            verificarRobots = false,
            maxBytesHtml = 1024L
        )

        val resultado = descargador.descargar(server.url("/grande").toString())
        assertTrue(resultado is ResultadoDescarga.Error)
        val error = resultado as ResultadoDescarga.Error
        assertEquals(413, error.codigoHttp)
    }
}
