package com.voxaccess.app.eyetracking

import kotlin.math.roundToInt

// Define los límites y valores ergonómicos del seguimiento ocular local
object ConstantesOculares {
    // Rango y pasos permitidos para el tiempo de fijación ocular
    const val TIEMPO_FIJACION_MINIMO_MS = 600
    const val TIEMPO_FIJACION_MAXIMO_MS = 800
    const val TIEMPO_FIJACION_DEFECTO_MS = 700
    const val PASO_TIEMPO_FIJACION_MS = 50

    // Rango y pasos permitidos para la sensibilidad del puntero ocular
    const val SENSIBILIDAD_MINIMA = 0.6f
    const val SENSIBILIDAD_MAXIMA = 1.6f
    const val SENSIBILIDAD_DEFECTO = 1.0f
    const val PASO_SENSIBILIDAD = 0.2f

    // Tiempos que distinguen el parpadeo largo intencional del parpadeo reflejo
    const val DURACION_PARPADEO_LARGO_MS = 500L
    const val INICIO_PROGRESO_PARPADEO_MS = 160L
    const val REFRACTARIO_PARPADEO_MS = 950L

    // Umbrales de espera para pausar y reanudar lectura según atención visual
    const val RETRASO_PAUSA_SIN_MIRADA_MS = 900L
    const val RETRASO_REANUDACION_MIRADA_MS = 350L

    // Tiempo máximo de espera antes de cancelar una doble confirmación
    const val TIEMPO_LIMITE_DOBLE_CONFIRMACION_MS = 12_000L

    // Ajusta el tiempo de fijación al rango y pasos válidos
    fun normalizarTiempoFijacion(milisegundos: Int): Int {
        val acotado = milisegundos.coerceIn(TIEMPO_FIJACION_MINIMO_MS, TIEMPO_FIJACION_MAXIMO_MS)
        val pasos = ((acotado - TIEMPO_FIJACION_MINIMO_MS).toFloat() / PASO_TIEMPO_FIJACION_MS).roundToInt()
        return (TIEMPO_FIJACION_MINIMO_MS + pasos * PASO_TIEMPO_FIJACION_MS)
            .coerceIn(TIEMPO_FIJACION_MINIMO_MS, TIEMPO_FIJACION_MAXIMO_MS)
    }

    // Ajusta la sensibilidad ocular al rango y pasos válidos
    fun normalizarSensibilidad(valor: Float): Float {
        val acotada = valor.coerceIn(SENSIBILIDAD_MINIMA, SENSIBILIDAD_MAXIMA)
        val pasos = ((acotada - SENSIBILIDAD_MINIMA) / PASO_SENSIBILIDAD).roundToInt()
        return (SENSIBILIDAD_MINIMA + pasos * PASO_SENSIBILIDAD)
            .coerceIn(SENSIBILIDAD_MINIMA, SENSIBILIDAD_MAXIMA)
    }
}

// Enumera los estados operativos del motor de cámara ocular
enum class EstadoMotorOcular {
    INACTIVO,
    INICIANDO,
    ROSTRO_DETECTADO,
    SIN_ROSTRO,
    SIN_PERMISO,
    ERROR
}

// Enumera los medios válidos para confirmar una acción delicada
enum class FuenteConfirmacion {
    PARPADEO_LARGO,
    COMANDO_VOZ,
    PULSADOR_EXTERNO,
    TOQUE_MANUAL
}

// Mapea valores brutos de mirada a coordenadas normalizadas de pantalla
data class CalibracionOcular(
    val minimoX: Float = -0.34f,
    val maximoX: Float = 0.34f,
    val minimoY: Float = -0.28f,
    val maximoY: Float = 0.28f,
    val centroX: Float = 0.0f,
    val centroY: Float = 0.0f,
    val calibrado: Boolean = false
) {
    // Convierte la componente horizontal bruta a coordenada normalizada
    fun mapearX(valorBrutoX: Float, sensibilidad: Float): Float {
        val semiRango = ((maximoX - minimoX) * 0.5f).coerceAtLeast(0.08f)
        val relativo = ((valorBrutoX - centroX) / semiRango) * sensibilidad
        return (0.5f + relativo * 0.5f).coerceIn(0f, 1f)
    }

    // Convierte la componente vertical bruta a coordenada normalizada
    fun mapearY(valorBrutoY: Float, sensibilidad: Float): Float {
        val semiRango = ((maximoY - minimoY) * 0.5f).coerceAtLeast(0.08f)
        val relativo = ((valorBrutoY - centroY) / semiRango) * sensibilidad
        return (0.5f + relativo * 0.5f).coerceIn(0f, 1f)
    }

    companion object {
        // Calibración inicial usada cuando el usuario aún no ha calibrado
        val POR_DEFECTO = CalibracionOcular()

        // Calcula los límites de calibración a partir de cinco puntos muestreados
        fun desdeMuestrasCincoPuntos(
            centro: Pair<Float, Float>,
            arribaIzq: Pair<Float, Float>,
            arribaDer: Pair<Float, Float>,
            abajoDer: Pair<Float, Float>,
            abajoIzq: Pair<Float, Float>
        ): CalibracionOcular {
            val promedioIzquierda = (arribaIzq.first + abajoIzq.first) * 0.5f
            val promedioDerecha = (arribaDer.first + abajoDer.first) * 0.5f
            val promedioArriba = (arribaIzq.second + arribaDer.second) * 0.5f
            val promedioAbajo = (abajoIzq.second + abajoDer.second) * 0.5f

            val minimoCalculadoX = minOf(promedioIzquierda, promedioDerecha)
            val maximoCalculadoX = maxOf(promedioIzquierda, promedioDerecha)
            val minimoCalculadoY = minOf(promedioArriba, promedioAbajo)
            val maximoCalculadoY = maxOf(promedioArriba, promedioAbajo)

            // Evita rangos degenerados cuando no hubo movimiento visual suficiente
            val rangoXValido = (maximoCalculadoX - minimoCalculadoX) >= 0.06f
            val rangoYValido = (maximoCalculadoY - minimoCalculadoY) >= 0.05f

            val centroXFinal = centro.first
            val centroYFinal = centro.second
            val minimoXFinal = if (rangoXValido) minimoCalculadoX else centroXFinal - 0.30f
            val maximoXFinal = if (rangoXValido) maximoCalculadoX else centroXFinal + 0.30f
            val minimoYFinal = if (rangoYValido) minimoCalculadoY else centroYFinal - 0.25f
            val maximoYFinal = if (rangoYValido) maximoCalculadoY else centroYFinal + 0.25f

            return CalibracionOcular(
                minimoX = minimoXFinal,
                maximoX = maximoXFinal,
                minimoY = minimoYFinal,
                maximoY = maximoYFinal,
                centroX = centroXFinal,
                centroY = centroYFinal,
                calibrado = true
            )
        }
    }
}

// Agrupa todas las preferencias configurables del seguimiento ocular
data class ConfiguracionSeguimientoOcular(
    val activo: Boolean = false,
    val tiempoFijacionMs: Int = ConstantesOculares.TIEMPO_FIJACION_DEFECTO_MS,
    val pausaAutomaticaMirada: Boolean = true,
    val dobleConfirmacionDelicada: Boolean = true,
    val sensibilidad: Float = ConstantesOculares.SENSIBILIDAD_DEFECTO,
    val calibracion: CalibracionOcular = CalibracionOcular.POR_DEFECTO
)

// Transporta los datos faciales extraídos de la cámara para estimar mirada
data class MuestraFacial(
    val marcaTiempoMs: Long,
    val rostroDetectado: Boolean,
    val irisX: Float = 0f,
    val irisY: Float = 0f,
    val gestoMiradaX: Float = 0f,
    val gestoMiradaY: Float = 0f,
    val giroCabezaX: Float = 0f,
    val giroCabezaY: Float = 0f,
    val cierreOjoIzquierdo: Float = 0f,
    val cierreOjoDerecho: Float = 0f
)

// Representa la posición estimada de la mirada y señales oculares actuales
data class EstadoMirada(
    val xNormalizada: Float = 0.5f,
    val yNormalizada: Float = 0.5f,
    val miradaBrutaX: Float = 0f,
    val miradaBrutaY: Float = 0f,
    val rostroDetectado: Boolean = false,
    val mirandoPantalla: Boolean = false,
    val ojosCerrados: Boolean = false,
    val progresoParpadeoLargo: Float = 0f,
    val parpadeoLargoReciente: Boolean = false
)

// Define un rectángulo en coordenadas absolutas de píxeles en pantalla
data class RectanguloPantalla(
    val izquierda: Float,
    val arriba: Float,
    val derecha: Float,
    val abajo: Float
) {
    // Ancho positivo del rectángulo en píxeles
    val ancho: Float get() = (derecha - izquierda).coerceAtLeast(0f)

    // Alto positivo del rectángulo en píxeles
    val alto: Float get() = (abajo - arriba).coerceAtLeast(0f)

    // Coordenada horizontal central del rectángulo
    val centroX: Float get() = (izquierda + derecha) * 0.5f

    // Coordenada vertical central del rectángulo
    val centroY: Float get() = (arriba + abajo) * 0.5f

    // Indica si el rectángulo tiene área visible válida
    val esValido: Boolean get() = ancho > 1f && alto > 1f

    // Evalúa si un punto cae dentro del rectángulo con margen opcional
    fun contiene(x: Float, y: Float, margenPx: Float = 0f): Boolean {
        if (!esValido) return false
        return x >= izquierda - margenPx &&
            x <= derecha + margenPx &&
            y >= arriba - margenPx &&
            y <= abajo + margenPx
    }

    // Calcula la distancia euclidiana mínima desde un punto hasta el borde
    fun distanciaAlBorde(x: Float, y: Float): Float {
        val diferenciaX = when {
            x < izquierda -> izquierda - x
            x > derecha -> x - derecha
            else -> 0f
        }
        val diferenciaY = when {
            y < arriba -> arriba - y
            y > abajo -> y - abajo
            else -> 0f
        }
        return kotlin.math.hypot(diferenciaX, diferenciaY)
    }
}

// Modela un control interactivo seleccionable por fijación ocular y capa visual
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

// Modela una acción delicada en espera de segunda señal de confirmación
data class ConfirmacionPendienteOcular(
    val idBlanco: String,
    val etiqueta: String,
    val descripcion: String,
    val creadaEnMs: Long,
    val tiempoRestanteMs: Long,
    val progresoParpadeo: Float = 0f,
    val accion: () -> Unit
)

// Resume el progreso actual de enfoque, fijación y confirmación ocular
data class EstadoFijacionOcular(
    val idBlancoEnfocado: String? = null,
    val etiquetaEnfocada: String? = null,
    val progresoFijacion: Float = 0f,
    val ultimoBlancoActivadoId: String? = null,
    val confirmacionPendiente: ConfirmacionPendienteOcular? = null
)
