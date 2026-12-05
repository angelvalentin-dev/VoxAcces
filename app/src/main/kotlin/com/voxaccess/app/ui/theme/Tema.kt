// Tema visual accesible con soporte de alto contraste y escala tipográfica
package com.voxaccess.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

// Límites y paso de escalado tipográfico permitido en la interfaz
const val ESCALA_TEXTO_MINIMA = 1.0f
const val ESCALA_TEXTO_MAXIMA = 2.0f
const val PASO_ESCALA_TEXTO = 0.25f
const val ESCALA_BARRA_MAXIMA = 1.3f

// Proveedores locales para paleta de colores y factores de escala
val LocalPaletaVox = staticCompositionLocalOf { PaletaEstandar }
val LocalEscalaTexto = staticCompositionLocalOf { ESCALA_TEXTO_MINIMA }
val LocalEscalaBarra = staticCompositionLocalOf { ESCALA_TEXTO_MINIMA }

// Proporciona acceso directo a colores y escalas del tema vigente
object TemaVox {
    // Devuelve la paleta activa en la composición actual
    val colores: PaletaColoresVox
        @Composable
        @ReadOnlyComposable
        get() = LocalPaletaVox.current

    // Devuelve la escala tipográfica general configurada por el usuario
    val escalaTexto: Float
        @Composable
        @ReadOnlyComposable
        get() = LocalEscalaTexto.current

    // Devuelve la escala acotada para barras de encabezado y navegación
    val escalaBarra: Float
        @Composable
        @ReadOnlyComposable
        get() = LocalEscalaBarra.current
}

// Acota y redondea la escala tipográfica a pasos de veinticinco por ciento
fun normalizarEscalaTexto(escala: Float): Float {
    val acotada = escala.coerceIn(ESCALA_TEXTO_MINIMA, ESCALA_TEXTO_MAXIMA)
    val pasos = ((acotada - ESCALA_TEXTO_MINIMA) / PASO_ESCALA_TEXTO).roundToInt()
    return (ESCALA_TEXTO_MINIMA + pasos * PASO_ESCALA_TEXTO)
        .coerceIn(ESCALA_TEXTO_MINIMA, ESCALA_TEXTO_MAXIMA)
}

// Limita la escala tipográfica en barras para evitar recortes visuales
fun calcularEscalaBarra(escalaTexto: Float): Float {
    return normalizarEscalaTexto(escalaTexto).coerceAtMost(ESCALA_BARRA_MAXIMA)
}

// Convierte el factor de escala en una cadena de porcentaje legible
fun formatearPorcentajeTexto(escalaTexto: Float): String {
    val porcentaje = (normalizarEscalaTexto(escalaTexto) * 100f).roundToInt()
    return "$porcentaje%"
}

// Multiplica un tamaño tipográfico en sp por el factor indicado
fun TextUnit.escalar(factor: Float): TextUnit {
    return (this.value * factor).sp
}

// Aplica el tema Material y los valores locales accesibles de VoxAccess
@Composable
fun TemaVoxAccess(
    altoContraste: Boolean = false,
    escalaTexto: Float = ESCALA_TEXTO_MINIMA,
    contenido: @Composable () -> Unit
) {
    val paleta = obtenerPaletaColores(altoContraste)
    val escalaNormalizada = normalizarEscalaTexto(escalaTexto)
    val escalaBarra = calcularEscalaBarra(escalaNormalizada)

    val esquemaColores = darkColorScheme(
        primary = paleta.primario,
        onPrimary = paleta.textoSobreAcento,
        secondary = paleta.secundario,
        onSecondary = paleta.textoSobreAcento,
        background = paleta.fondo,
        onBackground = paleta.textoPrincipal,
        surface = paleta.superficie,
        onSurface = paleta.textoPrincipal,
        surfaceVariant = paleta.varianteSuperficie,
        onSurfaceVariant = paleta.textoSecundario
    )

    CompositionLocalProvider(
        LocalPaletaVox provides paleta,
        LocalEscalaTexto provides escalaNormalizada,
        LocalEscalaBarra provides escalaBarra
    ) {
        MaterialTheme(
            colorScheme = esquemaColores,
            content = contenido
        )
    }
}
