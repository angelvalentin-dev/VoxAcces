package com.voxaccess.app.audio

// Representa de forma accesible una voz instalada en el motor de síntesis
data class InformacionVoz(
    val id: String,
    val nombreAmigable: String,
    val idiomaPais: String,
    val esNatural: Boolean,
    val esPredeterminada: Boolean,
    val requiereRed: Boolean = false
)
