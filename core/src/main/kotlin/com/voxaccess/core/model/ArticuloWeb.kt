package com.voxaccess.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Enumera las capas o fuentes usadas al extraer un artículo
@Serializable
enum class FuenteExtraccion {
    JSON_LD,
    READABILITY,
    COMBINADA,
    @SerialName("FALLBACK")
    RESPALDO,
    TEXTO_DIRECTO
}

// Modela un artículo web extraído, segmentado y listo para lectura
@Serializable
data class ArticuloWeb(
    val id: String,
    val urlOriginal: String,
    val urlCanonica: String = urlOriginal,
    val titulo: String,
    val autor: String? = null,
    val fechaPublicacion: String? = null,
    val idioma: String = "es",
    val textoCompleto: String,
    val oraciones: List<Oracion> = emptyList(),
    val fuenteExtraccion: FuenteExtraccion = FuenteExtraccion.COMBINADA,
    val tiempoDescargaMs: Long = 0L,
    val totalPalabras: Int = 0,
    val tieneTablasAccesibles: Boolean = false,
    @SerialName("fechaGuardadoEpochMs")
    val fechaGuardadoMs: Long = System.currentTimeMillis()
)
