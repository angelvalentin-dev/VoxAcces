package com.voxaccess.app.eyetracking

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.lifecycle.LifecycleOwner
import com.voxaccess.app.util.GestorHaptico
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Orquestador principal del seguimiento ocular en VoxAccess.
 * Conecta MediaPipe Face Landmarker (cámara frontal local) con el estimador de mirada,
 * la selección por fijación (600–800 ms), la doble confirmación anti-Toque de Midas,
 * el feedback háptico/sonoro y la compatibilidad con pulsadores externos.
 */
class CoordinadorSeguimientoOcular(
    contexto: Context,
    private val gestorHaptico: GestorHaptico
) {

    private val manejadorPrincipal = Handler(Looper.getMainLooper())
    private val estimador = EstimadorMirada()
    private val sonido = GestorSonidoOcular()

    private val _estadoMotor = MutableStateFlow(EstadoMotorOcular.INACTIVO)
    val estadoMotor: StateFlow<EstadoMotorOcular> = _estadoMotor.asStateFlow()

    private val _errorMotor = MutableStateFlow<String?>(null)
    val errorMotor: StateFlow<String?> = _errorMotor.asStateFlow()

    private val _estadoMirada = MutableStateFlow(EstadoMirada())
    val estadoMirada: StateFlow<EstadoMirada> = _estadoMirada.asStateFlow()

    private val _estadoFijacion = MutableStateFlow(EstadoFijacionOcular())
    val estadoFijacion: StateFlow<EstadoFijacionOcular> = _estadoFijacion.asStateFlow()

    private val _pausadoTemporalmente = MutableStateFlow(false)
    val pausadoTemporalmente: StateFlow<Boolean> = _pausadoTemporalmente.asStateFlow()

    private val _calibracionEnCurso = MutableStateFlow(false)
    val calibracionEnCurso: StateFlow<Boolean> = _calibracionEnCurso.asStateFlow()

    private val _contadorParpadeoLargo = MutableStateFlow(0)
    val contadorParpadeoLargo: StateFlow<Int> = _contadorParpadeoLargo.asStateFlow()

    @Volatile
    private var configuracionActual = ConfiguracionSeguimientoOcular()

    @Volatile
    private var anchoPantallaPx = 1080f

    @Volatile
    private var altoPantallaPx = 2400f

    @Volatile
    private var margenToleranciaPx = 36f

    val controladorFijacion: ControladorFijacionOcular = ControladorFijacionOcular(
        alCompletarSeleccion = { blanco ->
            if (blanco.esZonaContinua) {
                gestorHaptico.vibrarCambioOracion()
            } else {
                gestorHaptico.vibrarToqueLigero()
                sonido.reproducirSeleccion()
            }
        },
        alSolicitarDobleConfirmacion = {
            gestorHaptico.vibrarConfirmacionFuerte()
            sonido.reproducirAvisoDobleConfirmacion()
        },
        alConfirmarAccionDelicada = { _, _ ->
            gestorHaptico.vibrarConfirmacionFuerte()
            sonido.reproducirConfirmacionAceptada()
        },
        alCancelarAccionDelicada = {
            gestorHaptico.vibrarToqueLigero()
            sonido.reproducirConfirmacionCancelada()
        }
    )

    private val motorCamara = MotorCamaraOcular(
        contexto = contexto.applicationContext,
        alRecibirMuestra = { muestra -> procesarMuestra(muestra) },
        alCambiarEstadoMotor = { estado, mensajeError ->
            _estadoMotor.value = estado
            _errorMotor.value = mensajeError
        }
    )

    fun tienePermisoCamara(): Boolean = motorCamara.tienePermisoCamara()

    fun actualizarConfiguracion(configuracion: ConfiguracionSeguimientoOcular) {
        configuracionActual = configuracion
    }

    fun actualizarDimensionesPantalla(anchoPx: Float, altoPx: Float, margenPx: Float) {
        if (anchoPx > 10f && altoPx > 10f) {
            anchoPantallaPx = anchoPx
            altoPantallaPx = altoPx
            margenToleranciaPx = margenPx.coerceIn(12f, 72f)
        }
    }

    fun iniciar(propietarioCicloVida: LifecycleOwner) {
        estimador.reiniciar()
        _pausadoTemporalmente.value = false
        motorCamara.iniciar(propietarioCicloVida)
    }

    fun detener() {
        motorCamara.detener()
        estimador.reiniciar()
        controladorFijacion.cancelarConfirmacionPendiente()
        _estadoMirada.value = EstadoMirada()
        _estadoFijacion.value = EstadoFijacionOcular()
    }

    fun establecerCalibracionEnCurso(enCurso: Boolean) {
        _calibracionEnCurso.value = enCurso
        if (enCurso) {
            controladorFijacion.cancelarConfirmacionPendiente()
            _estadoFijacion.value = EstadoFijacionOcular()
        }
    }

    fun alternarPausaTemporal() {
        val nuevo = !_pausadoTemporalmente.value
        _pausadoTemporalmente.value = nuevo
        if (nuevo) {
            controladorFijacion.cancelarConfirmacionPendiente()
            _estadoFijacion.value = EstadoFijacionOcular()
        }
    }

    fun reproducirSonidoCalibracion() {
        gestorHaptico.vibrarCambioOracion()
        sonido.reproducirPuntoCalibracion()
    }

    fun confirmarAccionPendiente(fuente: FuenteConfirmacion): Boolean {
        val ejecutado = controladorFijacion.confirmarPendiente(fuente)
        if (ejecutado) {
            _estadoFijacion.value = _estadoFijacion.value.copy(confirmacionPendiente = null)
        }
        return ejecutado
    }

    fun cancelarConfirmacionPendiente(): Boolean {
        val cancelado = controladorFijacion.cancelarConfirmacionPendiente()
        if (cancelado) {
            _estadoFijacion.value = _estadoFijacion.value.copy(confirmacionPendiente = null)
        }
        return cancelado
    }

    fun manejarPulsadorExterno(): Boolean {
        if (!configuracionActual.activo || _calibracionEnCurso.value) return false
        if (_pausadoTemporalmente.value) {
            _pausadoTemporalmente.value = false
            gestorHaptico.vibrarToqueLigero()
            sonido.reproducirSeleccion()
            return true
        }
        val resultado = controladorFijacion.activarPorPulsadorExterno()
        if (resultado) {
            _estadoFijacion.value = _estadoFijacion.value.copy(
                progresoFijacion = 0f,
                confirmacionPendiente = controladorFijacion.obtenerConfirmacionPendiente()
            )
        }
        return resultado
    }

    /**
     * Evalúa una frase dictada por voz durante una doble confirmación.
     * Devuelve true si la frase confirmó o canceló la acción pendiente.
     */
    fun procesarComandoVozConfirmacion(frase: String): Boolean {
        if (controladorFijacion.obtenerConfirmacionPendiente() == null) return false
        val normalizada = frase.trim().lowercase()
        val palabrasConfirmar = listOf("confirmar", "confirmo", "sí", "si", "aceptar", "acepto", "adelante", "ok", "cargar", "borrar")
        val palabrasCancelar = listOf("cancelar", "cancelo", "no", "detener", "atrás", "atras", "salir")

        return when {
            palabrasCancelar.any { normalizada == it || normalizada.contains(it) } -> {
                cancelarConfirmacionPendiente()
            }
            palabrasConfirmar.any { normalizada == it || normalizada.contains(it) } -> {
                confirmarAccionPendiente(FuenteConfirmacion.COMANDO_VOZ)
            }
            else -> false
        }
    }

    private fun procesarMuestra(muestra: MuestraFacial) {
        val config = configuracionActual
        val mirada = estimador.procesar(
            muestra = muestra,
            calibracion = config.calibracion,
            sensibilidad = config.sensibilidad
        )
        _estadoMirada.value = mirada

        if (mirada.parpadeoLargoReciente) {
            _contadorParpadeoLargo.value = _contadorParpadeoLargo.value + 1
            // Permitir reanudar sin manos si el cursor estaba en pausa temporal
            if (config.activo && !_calibracionEnCurso.value && _pausadoTemporalmente.value) {
                _pausadoTemporalmente.value = false
                gestorHaptico.vibrarToqueLigero()
                sonido.reproducirSeleccion()
                return
            }
        }

        if (!config.activo || _calibracionEnCurso.value) return

        // Si el cursor está pausado temporalmente, solo permitir fijación sobre el botón de reanudar cursor
        val miradaActivaParaFijacion = mirada.rostroDetectado && !mirada.ojosCerrados && !_pausadoTemporalmente.value

        val xPx = mirada.xNormalizada * anchoPantallaPx
        val yPx = mirada.yNormalizada * altoPantallaPx
        val ahora = System.currentTimeMillis()

        // Ejecutar evaluación y acciones Compose siempre en el hilo principal
        manejadorPrincipal.post {
            val estadoFij = controladorFijacion.actualizar(
                xPantallaPx = xPx,
                yPantallaPx = yPx,
                miradaValida = miradaActivaParaFijacion,
                progresoParpadeoLargo = mirada.progresoParpadeoLargo,
                parpadeoLargoDetectado = mirada.parpadeoLargoReciente,
                configuracion = config,
                margenToleranciaPx = margenToleranciaPx,
                ahoraMs = ahora
            )
            _estadoFijacion.value = estadoFij
        }
    }

    fun liberar() {
        detener()
        sonido.liberar()
    }
}
