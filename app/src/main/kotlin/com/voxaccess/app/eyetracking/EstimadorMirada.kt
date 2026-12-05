package com.voxaccess.app.eyetracking

import kotlin.math.abs
import kotlin.math.hypot

// Estima la dirección de mirada, atención visual y parpadeo largo intencional
class EstimadorMirada {

    // Coordenadas suavizadas acumuladas del vector de mirada sin normalizar
    private var brutoSuavizadoX: Float = 0f
    private var brutoSuavizadoY: Float = 0f
    private var inicializado: Boolean = false

    // Estado interno de histéresis para atención visual sobre la pantalla
    private var mirandoPantallaActual: Boolean = false
    private var inicioCambioAtencionMs: Long? = null
    private var objetivoAtencion: Boolean = false

    // Estado interno para medir parpadeo largo y período refractario
    private var inicioOjosCerradosMs: Long? = null
    private var parpadeoLargoYaDisparado: Boolean = false
    private var ultimoParpadeoDisparadoMs: Long = Long.MIN_VALUE / 2

    // Restablece los filtros y temporizadores del estimador a valores iniciales
    fun reiniciar() {
        brutoSuavizadoX = 0f
        brutoSuavizadoY = 0f
        inicializado = false
        mirandoPantallaActual = false
        inicioCambioAtencionMs = null
        objetivoAtencion = false
        inicioOjosCerradosMs = null
        parpadeoLargoYaDisparado = false
        ultimoParpadeoDisparadoMs = Long.MIN_VALUE / 2
    }

    // Procesa una muestra facial y calcula la mirada normalizada y atención
    fun procesar(
        muestra: MuestraFacial,
        calibracion: CalibracionOcular,
        sensibilidad: Float
    ): EstadoMirada {
        val ahora = muestra.marcaTiempoMs

        // Gestiona la ausencia de rostro actualizando el temporizador de atención
        if (!muestra.rostroDetectado) {
            inicioOjosCerradosMs = null
            parpadeoLargoYaDisparado = false
            val mirando = actualizarAtencion(candidatoMirando = false, ahoraMs = ahora)
            val x = calibracion.mapearX(brutoSuavizadoX, sensibilidad)
            val y = calibracion.mapearY(brutoSuavizadoY, sensibilidad)
            return EstadoMirada(
                xNormalizada = x,
                yNormalizada = y,
                miradaBrutaX = brutoSuavizadoX,
                miradaBrutaY = brutoSuavizadoY,
                rostroDetectado = false,
                mirandoPantalla = mirando,
                ojosCerrados = false,
                progresoParpadeoLargo = 0f,
                parpadeoLargoReciente = false
            )
        }

        // Detecta cierre simultáneo de ambos ojos para filtrar guiños accidentales
        val cierrePromedio = (muestra.cierreOjoIzquierdo + muestra.cierreOjoDerecho) * 0.5f
        val ambosCerrados = cierrePromedio >= UMBRAL_PARPADEO &&
            muestra.cierreOjoIzquierdo >= UMBRAL_PARPADEO_MIN_OJO &&
            muestra.cierreOjoDerecho >= UMBRAL_PARPADEO_MIN_OJO

        var progresoParpadeo = 0f
        var parpadeoLargoDisparado = false

        // Calcula progreso y disparo único del parpadeo largo intencional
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

        // Combina iris, gestos oculares y orientación de cabeza con pesos fijos
        val brutoObjetivoX = (
            muestra.irisX * PESO_IRIS_X +
                muestra.gestoMiradaX * PESO_GESTO_X +
                muestra.giroCabezaX * PESO_CABEZA_X
            ).coerceIn(-1f, 1f)

        val brutoObjetivoY = (
            muestra.irisY * PESO_IRIS_Y +
                muestra.gestoMiradaY * PESO_GESTO_Y +
                muestra.giroCabezaY * PESO_CABEZA_Y
            ).coerceIn(-1f, 1f)

        // Aplica suavizado adaptativo congelando el puntero durante un parpadeo
        if (!inicializado) {
            brutoSuavizadoX = brutoObjetivoX
            brutoSuavizadoY = brutoObjetivoY
            inicializado = true
        } else if (!ambosCerrados) {
            val desplazamiento = hypot(brutoObjetivoX - brutoSuavizadoX, brutoObjetivoY - brutoSuavizadoY)
            // Filtra temblores mínimos para estabilizar la fijación sobre controles
            if (desplazamiento > ZONA_MUERTA_BRUTA) {
                val factorSuavizado = calcularFactorSuavizadoAdaptativo(desplazamiento)
                brutoSuavizadoX += (brutoObjetivoX - brutoSuavizadoX) * factorSuavizado
                brutoSuavizadoY += (brutoObjetivoY - brutoSuavizadoY) * factorSuavizado
            }
        }

        // Evalúa si el usuario mantiene la atención orientada hacia la pantalla
        val duracionOjosCerrados = inicioOjosCerradosMs?.let { ahora - it } ?: 0L
        val cabezaDentroDeCono = abs(muestra.giroCabezaX) <= CONO_ATENCION_HORIZONTAL &&
            abs(muestra.giroCabezaY) <= CONO_ATENCION_VERTICAL
        val ojosCerradosProlongados = duracionOjosCerrados >= UMBRAL_OJOS_CERRADOS_SIN_ATENCION_MS
        val candidatoMirando = cabezaDentroDeCono && !ojosCerradosProlongados
        val mirandoPantalla = actualizarAtencion(candidatoMirando = candidatoMirando, ahoraMs = ahora)

        val xNormalizada = calibracion.mapearX(brutoSuavizadoX, sensibilidad)
        val yNormalizada = calibracion.mapearY(brutoSuavizadoY, sensibilidad)

        return EstadoMirada(
            xNormalizada = xNormalizada,
            yNormalizada = yNormalizada,
            miradaBrutaX = brutoSuavizadoX,
            miradaBrutaY = brutoSuavizadoY,
            rostroDetectado = true,
            mirandoPantalla = mirandoPantalla,
            ojosCerrados = ambosCerrados,
            progresoParpadeoLargo = progresoParpadeo,
            parpadeoLargoReciente = parpadeoLargoDisparado
        )
    }

    // Aplica histéresis temporal antes de cambiar el estado de atención visual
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

    // Ajusta el factor de suavizado según la velocidad del cambio ocular
    private fun calcularFactorSuavizadoAdaptativo(desplazamiento: Float): Float {
        val normalizado = ((desplazamiento - ZONA_MUERTA_BRUTA) / 0.16f).coerceIn(0f, 1f)
        return FACTOR_SUAVIZADO_MINIMO + (FACTOR_SUAVIZADO_MAXIMO - FACTOR_SUAVIZADO_MINIMO) * normalizado
    }

    companion object {
        // Pesos de fusión horizontal entre iris, gestos oculares y cabeza
        private const val PESO_IRIS_X = 0.35f
        private const val PESO_GESTO_X = 0.25f
        private const val PESO_CABEZA_X = 0.40f

        // Pesos de fusión vertical entre iris, gestos oculares y cabeza
        private const val PESO_IRIS_Y = 0.30f
        private const val PESO_GESTO_Y = 0.25f
        private const val PESO_CABEZA_Y = 0.45f

        // Parámetros de zona muerta y suavizado exponencial adaptativo
        private const val ZONA_MUERTA_BRUTA = 0.004f
        private const val FACTOR_SUAVIZADO_MINIMO = 0.14f
        private const val FACTOR_SUAVIZADO_MAXIMO = 0.52f

        // Umbrales de cierre ocular para parpadeo y ausencia de atención
        private const val UMBRAL_PARPADEO = 0.56f
        private const val UMBRAL_PARPADEO_MIN_OJO = 0.45f
        private const val UMBRAL_OJOS_CERRADOS_SIN_ATENCION_MS = 1_500L

        // Límites de giro horizontal y vertical para considerar atención activa
        private const val CONO_ATENCION_HORIZONTAL = 0.62f
        private const val CONO_ATENCION_VERTICAL = 0.58f
    }
}
