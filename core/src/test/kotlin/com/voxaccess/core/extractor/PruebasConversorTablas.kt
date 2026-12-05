package com.voxaccess.core.extractor

import org.jsoup.Jsoup
import org.junit.Assert.*
import org.junit.Test

// Pruebas unitarias para la conversión accesible de tablas HTML
class PruebasConversorTablas {

    // Instancia bajo prueba del conversor de tablas accesibles
    private val conversor = ConversorTablasAccesibles()

    // Comprueba la transformación lineal de una tabla con título y encabezados
    @Test
    fun pruebaConversionTablaSecuencial_CP08() {
        val html = """
            <html>
            <body>
                <table>
                    <caption>Población de municipios</caption>
                    <thead>
                        <tr><th>Municipio</th><th>Población</th><th>Altitud</th></tr>
                    </thead>
                    <tbody>
                        <tr><td>Pénjamo</td><td>43,249</td><td>1,700 m</td></tr>
                        <tr><td>Irapuato</td><td>592,953</td><td>1,724 m</td></tr>
                    </tbody>
                </table>
            </body>
            </html>
        """.trimIndent()

        val documento = Jsoup.parse(html)
        val convertidas = conversor.convertirTablasEnDocumento(documento)

        assertEquals(1, convertidas)
        val parrafo = documento.selectFirst("p.vox-tabla-accesible")
        assertNotNull(parrafo)

        val texto = parrafo!!.text()
        assertTrue(texto.contains("Tabla: Población de municipios (2 filas, 3 columnas)"))
        assertTrue(texto.contains("Fila 1: Municipio: Pénjamo; Población: 43,249; Altitud: 1,700 m"))
        assertTrue(texto.contains("Fila 2: Municipio: Irapuato; Población: 592,953; Altitud: 1,724 m"))
    }

    // Comprueba la expansión correcta de celdas combinadas en filas y columnas
    @Test
    fun pruebaTablaConCeldasCombinadas() {
        val html = """
            <html>
            <body>
                <table>
                    <caption>Horario de sesiones</caption>
                    <tr><th>Día</th><th>Mañana</th><th>Tarde</th></tr>
                    <tr><td rowspan="2">Lunes</td><td>Matemáticas</td><td>Física</td></tr>
                    <tr><td colspan="2">Taller accesible</td></tr>
                </table>
            </body>
            </html>
        """.trimIndent()

        val documento = Jsoup.parse(html)
        val convertidas = conversor.convertirTablasEnDocumento(documento)

        assertEquals(1, convertidas)
        val texto = documento.selectFirst("p.vox-tabla-accesible")!!.text()
        assertTrue(texto.contains("2 filas, 3 columnas"))
        assertTrue(texto.contains("Fila 1: Día: Lunes; Mañana: Matemáticas; Tarde: Física"))
        assertTrue(texto.contains("Fila 2: Día: Lunes; Mañana: Taller accesible; Tarde: Taller accesible"))
    }

    // Verifica que las tablas marcadas solo para maquetación sean ignoradas
    @Test
    fun pruebaTablaDeMaquetacionSeIgnora() {
        val html = """
            <html>
            <body>
                <table role="presentation">
                    <tr><td>Col 1</td><td>Col 2</td></tr>
                    <tr><td>Col 3</td><td>Col 4</td></tr>
                </table>
            </body>
            </html>
        """.trimIndent()

        val documento = Jsoup.parse(html)
        val convertidas = conversor.convertirTablasEnDocumento(documento)

        assertEquals(0, convertidas)
        assertNull(documento.selectFirst("p.vox-tabla-accesible"))
    }
}
