package com.voxaccess.core.storage

import com.voxaccess.core.model.ArticuloWeb
import com.voxaccess.core.model.FuenteExtraccion
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AlmacenamientoArticulosTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun testGuardadoYRecuperacionArticulo() {
        val almacenamiento = AlmacenamientoArticulos(tempFolder.root)

        val articulo = ArticuloWeb(
            id = "test-123",
            urlOriginal = "https://example.com/noticia",
            titulo = "Noticia de prueba",
            textoCompleto = "Contenido de prueba para el almacenamiento persistente.",
            fuenteExtraccion = FuenteExtraccion.JSON_LD
        )

        almacenamiento.guardar(articulo, "<html><body>HTML Original</body></html>")

        // Simular cierre forzado y recuperación en nueva instancia sin conexión
        val almacenamientoReiniciado = AlmacenamientoArticulos(tempFolder.root)

        val recuperado = almacenamientoReiniciado.obtenerPorId("test-123")
        assertNotNull(recuperado)
        assertEquals("Noticia de prueba", recuperado!!.titulo)
        assertEquals(articulo.urlOriginal, recuperado.urlOriginal)

        val ultimo = almacenamientoReiniciado.obtenerUltimo()
        assertNotNull(ultimo)
        assertEquals("test-123", ultimo!!.id)

        val html = almacenamientoReiniciado.obtenerHtmlOriginal("test-123")
        assertEquals("<html><body>HTML Original</body></html>", html)

        val lista = almacenamientoReiniciado.listarTodos()
        assertEquals(1, lista.size)

        almacenamientoReiniciado.eliminar("test-123")
        assertNull(almacenamientoReiniciado.obtenerPorId("test-123"))
        assertNull(almacenamientoReiniciado.obtenerUltimo())
    }

    @Test
    fun testEliminarTodosLosArticulosGuardados() {
        val almacenamiento = AlmacenamientoArticulos(tempFolder.root)
        almacenamiento.guardar(
            ArticuloWeb(id = "a1", urlOriginal = "https://a.com", titulo = "A", textoCompleto = "Texto A"),
            "<html>A</html>"
        )
        almacenamiento.guardar(
            ArticuloWeb(id = "a2", urlOriginal = "https://b.com", titulo = "B", textoCompleto = "Texto B"),
            "<html>B</html>"
        )

        assertEquals(2, almacenamiento.listarTodos().size)
        val eliminados = almacenamiento.eliminarTodos()
        assertEquals(2, eliminados)
        assertTrue(almacenamiento.listarTodos().isEmpty())
        assertNull(almacenamiento.obtenerUltimo())
    }
}
