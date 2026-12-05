package com.voxaccess.core.model

import kotlinx.serialization.Serializable

// Representa una oración segmentada lista para síntesis de voz
@Serializable
data class Oracion(
    val indice: Int,
    val textoPlano: String,
    val marcadoSSML: String,
    val duracionEstimadaMs: Long = 0L,
    val esEncabezado: Boolean = false,
    val esElementoTabla: Boolean = false
)
