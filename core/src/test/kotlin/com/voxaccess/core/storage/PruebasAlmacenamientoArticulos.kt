package com.voxaccess.core.storage

import com.voxaccess.core.model.ArticuloWeb
import com.voxaccess.core.model.FuenteExtraccion
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

// Pruebas unitarias para la persistencia local de artículos en disco
class PruebasAlmacenamientoArticulos {

    // Carpeta temporal aislada para cada ejecución de prueba
    @get:Rule
    val carpetaTemporal = TemporaryFolder()

    // Verifica guardado, recuperación tras reinicio y eliminación individual
    @Test
    fun pruebaGuardadoYRecuperacionArticulo() {
        val almacenamiento = AlmacenamientoArticulos(carpetaTemporal.root)

        val articulo = ArticuloWeb(
            id = "test-123",
            urlOriginal = "https://example.com/noticia",
            titulo = "Noticia de prueba",
            textoCompleto = "Contenido de prueba para el almacenamiento persistente.",
            fuenteExtraccion = FuenteExtraccion.JSON_LD
        )

        almacenamiento.guardar(articulo, "<html><body>HTML Original</body></html>")

        // Crea una nueva instancia para verificar la recuperación persistente
        val almacenamientoReiniciado = AlmacenamientoArticulos(carpetaTemporal.root)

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

    // Verifica la eliminación completa de todos los artículos almacenados
    @Test
    fun pruebaEliminarTodosLosArticulosGuardados() {
        val almacenamiento = AlmacenamientoArticulos(carpetaTemporal.root)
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
