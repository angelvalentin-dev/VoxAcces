// Paletas de colores estándar y de alto contraste accesible
package com.voxaccess.app.ui.theme

import androidx.compose.ui.graphics.Color

// Colores de superficie del tema oscuro estándar
val FondoOscuro = Color(0xFF0B0F19)
val SuperficieOscura = Color(0xFF131C2E)
val VarianteSuperficieOscura = Color(0xFF1E293B)

// Colores de acento del tema oscuro estándar
val NaranjaVox = Color(0xFFF59E0B)
val NaranjaVoxResaltado = Color(0xFFD97706)
val VerdeVox = Color(0xFF10B981)
val VerdeVoxOscuro = Color(0xFF059669)

// Colores tipográficos del tema oscuro estándar
val TextoBlanco = Color(0xFFFFFFFF)
val TextoGris = Color(0xFF94A3B8)
val TextoOscuroSobreNaranja = Color(0xFF0F172A)

// Colores del modo de alto contraste extremo
val FondoAltoContraste = Color(0xFF000000)
val AmarilloAltoContraste = Color(0xFFFFD000)
val AmarilloAltoContrasteResaltado = Color(0xFFE5B800)
val VerdeAltoContraste = Color(0xFF00E676)
val TextoGrisAltoContraste = Color(0xFFE2E8F0)
val TextoNegroAltoContraste = Color(0xFF000000)
val BordeAltoContraste = Color(0xFFFFFFFF)
val DivisorAltoContraste = Color(0xFF808080)

// Agrupa los colores semánticos utilizados en toda la interfaz
data class PaletaColoresVox(
    val fondo: Color,
    val superficie: Color,
    val varianteSuperficie: Color,
    val primario: Color,
    val primarioResaltado: Color,
    val secundario: Color,
    val textoPrincipal: Color,
    val textoSecundario: Color,
    val textoSobreAcento: Color,
    val bordeSuperficie: Color,
    val divisor: Color,
    val esAltoContraste: Boolean
)

// Paleta oscura predeterminada de VoxAccess
val PaletaEstandar = PaletaColoresVox(
    fondo = FondoOscuro,
    superficie = SuperficieOscura,
    varianteSuperficie = VarianteSuperficieOscura,
    primario = NaranjaVox,
    primarioResaltado = NaranjaVoxResaltado,
    secundario = VerdeVox,
    textoPrincipal = TextoBlanco,
    textoSecundario = TextoGris,
    textoSobreAcento = TextoOscuroSobreNaranja,
    bordeSuperficie = Color.Transparent,
    divisor = VarianteSuperficieOscura,
    esAltoContraste = false
)

// Paleta de contraste máximo sobre fondo negro puro
val PaletaAltoContraste = PaletaColoresVox(
    fondo = FondoAltoContraste,
    superficie = FondoAltoContraste,
    varianteSuperficie = FondoAltoContraste,
    primario = AmarilloAltoContraste,
    primarioResaltado = AmarilloAltoContrasteResaltado,
    secundario = VerdeAltoContraste,
    textoPrincipal = TextoBlanco,
    textoSecundario = TextoGrisAltoContraste,
    textoSobreAcento = TextoNegroAltoContraste,
    bordeSuperficie = BordeAltoContraste,
    divisor = DivisorAltoContraste,
    esAltoContraste = true
)

// Devuelve la paleta visual correspondiente al modo de contraste activo
fun obtenerPaletaColores(altoContraste: Boolean): PaletaColoresVox {
    return if (altoContraste) PaletaAltoContraste else PaletaEstandar
}
