package com.voxaccess.app.eyetracking

import kotlin.math.abs
import kotlin.math.hypot

/**
 * Estimador matemático de mirada, atención visual y parpadeo largo intencional.
 * Combina posición del iris, blendshapes de mirada y orientación de cabeza con filtrado
 * adaptativo (tipo One-Euro) para eliminar el temblor de las cámaras móviles manteniendo
 * transiciones ágiles entre controles grandes (margen de error de 0.5° a 1°).
 */
class EstimadorMirada {

    private var rawSuavizadoX: Float = 0f
    private var rawSuavizadoY: Float = 0f
    private var inicializado: Boolean = false

    // Estado de atención (mirando pantalla vs vista apartada)
    private var mirandoPantallaActual: Boolean = false
    private var inicioCambioAtencionMs: Long? = null
    private var objetivoAtencion: Boolean = false

    // Estado de parpadeo largo intencional
    private var inicioOjosCerradosMs: Long? = null
    private var parpadeoLargoYaDisparado: Boolean = false
    private var ultimoParpadeoDisparadoMs: Long = Long.MIN_VALUE / 2

    fun reiniciar() {
        rawSuavizadoX = 0f
        rawSuavizadoY = 0f
        inicializado = false
        mirandoPantallaActual = false
        inicioCambioAtencionMs = null
        objetivoAtencion = false
        inicioOjosCerradosMs = null
        parpadeoLargoYaDisparado = false
        ultimoParpadeoDisparadoMs = Long.MIN_VALUE / 2
    }

    fun procesar(
        muestra: MuestraFacial,
        calibracion: CalibracionOcular,
        sensibilidad: Float
    ): EstadoMirada {
        val ahora = muestra.marcaTiempoMs

        if (!muestra.rostroDetectado) {
            inicioOjosCerradosMs = null
            parpadeoLargoYaDisparado = false
            val mirando = actualizarAtencion(candidatoMirando = false, ahoraMs = ahora)
            val x = calibracion.mapearX(rawSuavizadoX, sensibilidad)
            val y = calibracion.mapearY(rawSuavizadoY, sensibilidad)
            return EstadoMirada(
                xNormalizada = x,
                yNormalizada = y,
                rawX = rawSuavizadoX,
                rawY = rawSuavizadoY,
                rostroDetectado = false,
                mirandoPantalla = mirando,
                ojosCerrados = false,
                progresoParpadeoLargo = 0f,
                parpadeoLargoReciente = false
            )
        }

        // Detección de cierre ocular (ambos ojos para evitar falsos positivos con guiños accidentales)
        val cierrePromedio = (muestra.cierreOjoIzquierdo + muestra.cierreOjoDerecho) * 0.5f
        val ambosCerrados = cierrePromedio >= UMBRAL_PARPADEO &&
            muestra.cierreOjoIzquierdo >= UMBRAL_PARPADEO_MIN_OJO &&
            muestra.cierreOjoDerecho >= UMBRAL_PARPADEO_MIN_OJO

        var progresoParpadeo = 0f
        var parpadeoLargoDisparado = false

        if (ambosCerrados) {
            val inicio = inicioOjosCerradosMs ?: ahora.also { inicioOjosCerradosMs = it }
            val duracion = (ahora - inicio).coerceAtLeast(0L)
            if (duracion >= ConstantesOculares.INICIO_PROGRESO_PARPADEO_MS) {
                val rango = (ConstantesOculares.DURACION_PARPADEO_LARGO_MS - ConstantesOculares.INICIO_PROGRESO_PARPADEO_MS)
                    .coerceAtLeast(1L)
                progresoParpadeo = ((duracion - ConstantesOculares.INICIO_PROGRESO_PARPADEO_MS).toFloat() / rango)
                    .coerceIn(0f, 1f)
            }
            if (duracion >= ConstantesOculares.DURACION_PARPADEO_LARGO_MS &&
                !parpadeoLargoYaDisparado &&
                (ahora - ultimoParpadeoDisparadoMs) >= ConstantesOculares.REFRACTARIO_PARPADEO_MS
            ) {
                parpadeoLargoYaDisparado = true
                ultimoParpadeoDisparadoMs = ahora
                parpadeoLargoDisparado = true
            }
        } else {
            inicioOjosCerradosMs = null
            parpadeoLargoYaDisparado = false
        }

        // Fusión ponderada de iris + blendshapes de mirada + postura de cabeza
        // Congelamos la posición del puntero mientras los ojos están cerrados (evita saltos durante el parpadeo)
        val rawObjetivoX = (
            muestra.irisX * PESO_IRIS_X +
                muestra.blendMiradaX * PESO_BLEND_X +
                muestra.giroCabezaX * PESO_CABEZA_X
            ).coerceIn(-1f, 1f)

        val rawObjetivoY = (
            muestra.irisY * PESO_IRIS_Y +
                muestra.blendMiradaY * PESO_BLEND_Y +
                muestra.giroCabezaY * PESO_CABEZA_Y
            ).coerceIn(-1f, 1f)

        if (!inicializado) {
            rawSuavizadoX = rawObjetivoX
            rawSuavizadoY = rawObjetivoY
            inicializado = true
        } else if (!ambosCerrados) {
            val delta = hypot(rawObjetivoX - rawSuavizadoX, rawObjetivoY - rawSuavizadoY)
            // Zona muerta muy fina para evitar micro-temblor al fijar un botón
            if (delta > ZONA_MUERTA_RAW) {
                val alpha = calcularFactorSuavizadoAdaptativo(delta)
                rawSuavizadoX += (rawObjetivoX - rawSuavizadoX) * alpha
                rawSuavizadoY += (rawObjetivoY - rawSuavizadoY) * alpha
            }
        }

        // Determinar si la persona sigue mirando hacia el teléfono
        val duracionOjosCerrados = inicioOjosCerradosMs?.let { ahora - it } ?: 0L
        val cabezaDentroDeCono = abs(muestra.giroCabezaX) <= CONO_ATENCION_YAW &&
            abs(muestra.giroCabezaY) <= CONO_ATENCION_PITCH
        val ojosCerradosProlongados = duracionOjosCerrados >= UMBRAL_OJOS_CERRADOS_SIN_ATENCION_MS
        val candidatoMirando = cabezaDentroDeCono && !ojosCerradosProlongados
        val mirandoPantalla = actualizarAtencion(candidatoMirando = candidatoMirando, ahoraMs = ahora)

        val xNorm = calibracion.mapearX(rawSuavizadoX, sensibilidad)
        val yNorm = calibracion.mapearY(rawSuavizadoY, sensibilidad)

        return EstadoMirada(
            xNormalizada = xNorm,
            yNormalizada = yNorm,
            rawX = rawSuavizadoX,
            rawY = rawSuavizadoY,
            rostroDetectado = true,
            mirandoPantalla = mirandoPantalla,
            ojosCerrados = ambosCerrados,
            progresoParpadeoLargo = progresoParpadeo,
            parpadeoLargoReciente = parpadeoLargoDisparado
        )
    }

    private fun actualizarAtencion(candidatoMirando: Boolean, ahoraMs: Long): Boolean {
        if (candidatoMirando == mirandoPantallaActual) {
            inicioCambioAtencionMs = null
            return mirandoPantallaActual
        }

        if (inicioCambioAtencionMs == null || objetivoAtencion != candidatoMirando) {
            inicioCambioAtencionMs = ahoraMs
            objetivoAtencion = candidatoMirando
            return mirandoPantallaActual
        }

        val transcurrido = ahoraMs - (inicioCambioAtencionMs ?: ahoraMs)
        val retrasoRequerido = if (candidatoMirando) {
            ConstantesOculares.RETRASO_REANUDACION_MIRADA_MS
        } else {
            ConstantesOculares.RETRASO_PAUSA_SIN_MIRADA_MS
        }

        if (transcurrido >= retrasoRequerido) {
            mirandoPantallaActual = candidatoMirando
            inicioCambioAtencionMs = null
        }

        return mirandoPantallaActual
    }

    private fun calcularFactorSuavizadoAdaptativo(delta: Float): Float {
        // Movimientos diminutos -> suavizado alto (alpha bajo = puntero estable)
        // Movimientos rápidos (sacadas) -> respuesta ágil (alpha más alto)
        val normalizado = ((delta - ZONA_MUERTA_RAW) / 0.16f).coerceIn(0f, 1f)
        return ALPHA_MINIMO + (ALPHA_MAXIMO - ALPHA_MINIMO) * normalizado
    }

    companion object {
        private const val PESO_IRIS_X = 0.35f
        private const val PESO_BLEND_X = 0.25f
        private const val PESO_CABEZA_X = 0.40f

        private const val PESO_IRIS_Y = 0.30f
        private const val PESO_BLEND_Y = 0.25f
        private const val PESO_CABEZA_Y = 0.45f

        private const val ZONA_MUERTA_RAW = 0.004f
        private const val ALPHA_MINIMO = 0.14f
        private const val ALPHA_MAXIMO = 0.52f

        private const val UMBRAL_PARPADEO = 0.56f
        private const val UMBRAL_PARPADEO_MIN_OJO = 0.45f
        private const val UMBRAL_OJOS_CERRADOS_SIN_ATENCION_MS = 1_500L

        private const val CONO_ATENCION_YAW = 0.62f
        private const val CONO_ATENCION_PITCH = 0.58f
    }
}
