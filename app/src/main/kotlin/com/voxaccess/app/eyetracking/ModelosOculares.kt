package com.voxaccess.app.eyetracking

import kotlin.math.roundToInt

/**
 * Límites y valores predeterminados del seguimiento ocular según el diseño ergonómico de VoxAccess
 * (fijación de 600 ms a 800 ms, prevención del Toque de Midas y procesamiento 100% local).
 */
object ConstantesOculares {
    const val TIEMPO_FIJACION_MINIMO_MS = 600
    const val TIEMPO_FIJACION_MAXIMO_MS = 800
    const val TIEMPO_FIJACION_DEFECTO_MS = 700
    const val PASO_TIEMPO_FIJACION_MS = 50

    const val SENSIBILIDAD_MINIMA = 0.6f
    const val SENSIBILIDAD_MAXIMA = 1.6f
    const val SENSIBILIDAD_DEFECTO = 1.0f
    const val PASO_SENSIBILIDAD = 0.2f

    // Parpadeo largo intencional para doble confirmación (evita confundirse con parpadeo reflejo < 300 ms)
    const val DURACION_PARPADEO_LARGO_MS = 500L
    const val INICIO_PROGRESO_PARPADEO_MS = 160L
    const val REFRACTARIO_PARPADEO_MS = 950L

    // Umbrales de detección de atención (pausa automática al apartar la vista)
    const val RETRASO_PAUSA_SIN_MIRADA_MS = 900L
    const val RETRASO_REANUDACION_MIRADA_MS = 350L

    // Tiempo máximo de espera antes de cancelar una doble confirmación pendiente
    const val TIEMPO_LIMITE_DOBLE_CONFIRMACION_MS = 12_000L

    fun normalizarTiempoFijacion(ms: Int): Int {
        val acotado = ms.coerceIn(TIEMPO_FIJACION_MINIMO_MS, TIEMPO_FIJACION_MAXIMO_MS)
        val pasos = ((acotado - TIEMPO_FIJACION_MINIMO_MS).toFloat() / PASO_TIEMPO_FIJACION_MS).roundToInt()
        return (TIEMPO_FIJACION_MINIMO_MS + pasos * PASO_TIEMPO_FIJACION_MS)
            .coerceIn(TIEMPO_FIJACION_MINIMO_MS, TIEMPO_FIJACION_MAXIMO_MS)
    }

    fun normalizarSensibilidad(valor: Float): Float {
        val acotada = valor.coerceIn(SENSIBILIDAD_MINIMA, SENSIBILIDAD_MAXIMA)
        val pasos = ((acotada - SENSIBILIDAD_MINIMA) / PASO_SENSIBILIDAD).roundToInt()
        return (SENSIBILIDAD_MINIMA + pasos * PASO_SENSIBILIDAD)
            .coerceIn(SENSIBILIDAD_MINIMA, SENSIBILIDAD_MAXIMA)
    }
}

enum class EstadoMotorOcular {
    INACTIVO,
    INICIANDO,
    ROSTRO_DETECTADO,
    SIN_ROSTRO,
    SIN_PERMISO,
    ERROR
}

enum class FuenteConfirmacion {
    PARPADEO_LARGO,
    COMANDO_VOZ,
    PULSADOR_EXTERNO,
    TOQUE_MANUAL
}

/**
 * Calibración lineal de 5 puntos (centro y 4 esquinas) que mapea el vector crudo de mirada
 * a coordenadas normalizadas [0, 1] × [0, 1] adaptadas a la postura y cámara del usuario.
 */
data class CalibracionOcular(
    val minX: Float = -0.34f,
    val maxX: Float = 0.34f,
    val minY: Float = -0.28f,
    val maxY: Float = 0.28f,
    val centroX: Float = 0.0f,
    val centroY: Float = 0.0f,
    val calibrado: Boolean = false
) {
    fun mapearX(rawX: Float, sensibilidad: Float): Float {
        val semiRango = ((maxX - minX) * 0.5f).coerceAtLeast(0.08f)
        val relativo = ((rawX - centroX) / semiRango) * sensibilidad
        return (0.5f + relativo * 0.5f).coerceIn(0f, 1f)
    }

    fun mapearY(rawY: Float, sensibilidad: Float): Float {
        val semiRango = ((maxY - minY) * 0.5f).coerceAtLeast(0.08f)
        val relativo = ((rawY - centroY) / semiRango) * sensibilidad
        return (0.5f + relativo * 0.5f).coerceIn(0f, 1f)
    }

    companion object {
        val POR_DEFECTO = CalibracionOcular()

        /**
         * Calcula una calibración estable a partir de 5 puntos muestreados:
         * centro, arriba-izquierda, arriba-derecha, abajo-derecha, abajo-izquierda.
         */
        fun desdeMuestrasCincoPuntos(
            centro: Pair<Float, Float>,
            arribaIzq: Pair<Float, Float>,
            arribaDer: Pair<Float, Float>,
            abajoDer: Pair<Float, Float>,
            abajoIzq: Pair<Float, Float>
        ): CalibracionOcular {
            val promIzq = (arribaIzq.first + abajoIzq.first) * 0.5f
            val promDer = (arribaDer.first + abajoDer.first) * 0.5f
            val promArriba = (arribaIzq.second + arribaDer.second) * 0.5f
            val promAbajo = (abajoIzq.second + abajoDer.second) * 0.5f

            val minX = minOf(promIzq, promDer)
            val maxX = maxOf(promIzq, promDer)
            val minY = minOf(promArriba, promAbajo)
            val maxY = maxOf(promArriba, promAbajo)

            // Evitar rangos degenerados si el usuario no movió la vista durante la calibración
            val rangoXValido = (maxX - minX) >= 0.06f
            val rangoYValido = (maxY - minY) >= 0.05f

            val cX = centro.first
            val cY = centro.second
            val minXFinal = if (rangoXValido) minX else cX - 0.30f
            val maxXFinal = if (rangoXValido) maxX else cX + 0.30f
            val minYFinal = if (rangoYValido) minY else cY - 0.25f
            val maxYFinal = if (rangoYValido) maxY else cY + 0.25f

            return CalibracionOcular(
                minX = minXFinal,
                maxX = maxXFinal,
                minY = minYFinal,
                maxY = maxYFinal,
                centroX = cX,
                centroY = cY,
                calibrado = true
            )
        }
    }
}

data class ConfiguracionSeguimientoOcular(
    val activo: Boolean = false,
    val tiempoFijacionMs: Int = ConstantesOculares.TIEMPO_FIJACION_DEFECTO_MS,
    val pausaAutomaticaMirada: Boolean = true,
    val dobleConfirmacionDelicada: Boolean = true,
    val sensibilidad: Float = ConstantesOculares.SENSIBILIDAD_DEFECTO,
    val calibracion: CalibracionOcular = CalibracionOcular.POR_DEFECTO
)

/**
 * Muestra facial agnóstica de plataforma extraída de MediaPipe Face Landmarker.
 * Permite probar matemáticamente toda la estimación sin dependencias de Android.
 */
data class MuestraFacial(
    val marcaTiempoMs: Long,
    val rostroDetectado: Boolean,
    val irisX: Float = 0f,          // [-1..1] izquierda a derecha dentro de las órbitas
    val irisY: Float = 0f,          // [-1..1] arriba a abajo dentro de las órbitas
    val blendMiradaX: Float = 0f,   // [-1..1] eyeLookOut/In combinado
    val blendMiradaY: Float = 0f,   // [-1..1] eyeLookUp/Down combinado
    val giroCabezaX: Float = 0f,    // [-1..1] yaw aproximado (positivo = mirar derecha)
    val giroCabezaY: Float = 0f,    // [-1..1] pitch aproximado (positivo = mirar abajo)
    val cierreOjoIzquierdo: Float = 0f, // [0..1]
    val cierreOjoDerecho: Float = 0f    // [0..1]
)

data class EstadoMirada(
    val xNormalizada: Float = 0.5f,
    val yNormalizada: Float = 0.5f,
    val rawX: Float = 0f,
    val rawY: Float = 0f,
    val rostroDetectado: Boolean = false,
    val mirandoPantalla: Boolean = false,
    val ojosCerrados: Boolean = false,
    val progresoParpadeoLargo: Float = 0f,
    val parpadeoLargoReciente: Boolean = false
)

/**
 * Rectángulo en coordenadas absolutas de pantalla (píxeles).
 */
data class RectanguloPantalla(
    val izquierda: Float,
    val arriba: Float,
    val derecha: Float,
    val abajo: Float
) {
    val ancho: Float get() = (derecha - izquierda).coerceAtLeast(0f)
    val alto: Float get() = (abajo - arriba).coerceAtLeast(0f)
    val centroX: Float get() = (izquierda + derecha) * 0.5f
    val centroY: Float get() = (arriba + abajo) * 0.5f
    val esValido: Boolean get() = ancho > 1f && alto > 1f

    fun contiene(x: Float, y: Float, margenPx: Float = 0f): Boolean {
        if (!esValido) return false
        return x >= izquierda - margenPx &&
            x <= derecha + margenPx &&
            y >= arriba - margenPx &&
            y <= abajo + margenPx
    }

    fun distanciaAlBorde(x: Float, y: Float): Float {
        val dx = when {
            x < izquierda -> izquierda - x
            x > derecha -> x - derecha
            else -> 0f
        }
        val dy = when {
            y < arriba -> arriba - y
            y > abajo -> y - abajo
            else -> 0f
        }
        return kotlin.math.hypot(dx, dy)
    }
}

/**
 * Elemento interactivo registrado en la capa de seguimiento ocular.
 * Las capas (capa = 0 pantalla principal, 1 modales/hojas, 2 diálogos/tutorial, 3 confirmación)
 * impiden activar controles ocultos detrás de un modal abierto.
 */
data class BlancoOcular(
    val id: String,
    val etiqueta: String,
    val rectangulo: RectanguloPantalla,
    val capa: Int = 0,
    val habilitado: Boolean = true,
    val requiereDobleConfirmacion: Boolean = false,
    val descripcionConfirmacion: String = "",
    val esZonaContinua: Boolean = false,
    val tiempoFijacionPersonalizadoMs: Int? = null,
    val accion: () -> Unit
)

data class ConfirmacionPendienteOcular(
    val idBlanco: String,
    val etiqueta: String,
    val descripcion: String,
    val creadaEnMs: Long,
    val tiempoRestanteMs: Long,
    val progresoParpadeo: Float = 0f,
    val accion: () -> Unit
)

data class EstadoFijacionOcular(
    val idBlancoEnfocado: String? = null,
    val etiquetaEnfocada: String? = null,
    val progresoFijacion: Float = 0f,
    val ultimoBlancoActivadoId: String? = null,
    val confirmacionPendiente: ConfirmacionPendienteOcular? = null
)
