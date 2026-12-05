package com.voxaccess.app.eyetracking

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.lifecycle.LifecycleOwner
import com.voxaccess.app.util.GestorHaptico
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

// Orquesta cámara local, estimación de mirada, fijación y retroalimentación multisensorial
class CoordinadorSeguimientoOcular(
    contexto: Context,
    private val gestorHaptico: GestorHaptico
) {

    // Componentes internos para hilo principal, cálculo ocular y avisos sonoros
    private val manejadorPrincipal = Handler(Looper.getMainLooper())
    private val estimador = EstimadorMirada()
    private val sonido = GestorSonidoOcular()

    // Flujo observable con el estado operativo del motor de cámara
    private val _estadoMotor = MutableStateFlow(EstadoMotorOcular.INACTIVO)
    val estadoMotor: StateFlow<EstadoMotorOcular> = _estadoMotor.asStateFlow()

    // Flujo observable con el último error reportado por el motor
    private val _errorMotor = MutableStateFlow<String?>(null)
    val errorMotor: StateFlow<String?> = _errorMotor.asStateFlow()

    // Flujo observable con la posición actual de mirada y atención
    private val _estadoMirada = MutableStateFlow(EstadoMirada())
    val estadoMirada: StateFlow<EstadoMirada> = _estadoMirada.asStateFlow()

    // Flujo observable con el progreso de fijación sobre controles activos
    private val _estadoFijacion = MutableStateFlow(EstadoFijacionOcular())
    val estadoFijacion: StateFlow<EstadoFijacionOcular> = _estadoFijacion.asStateFlow()

    // Flujo observable que indica si el cursor ocular está en pausa
    private val _pausadoTemporalmente = MutableStateFlow(false)
    val pausadoTemporalmente: StateFlow<Boolean> = _pausadoTemporalmente.asStateFlow()

    // Flujo observable que indica si está abierto el asistente de calibración
    private val _calibracionEnCurso = MutableStateFlow(false)
    val calibracionEnCurso: StateFlow<Boolean> = _calibracionEnCurso.asStateFlow()

    // Contador incremental de parpadeos largos detectados para prácticas interactivas
    private val _contadorParpadeoLargo = MutableStateFlow(0)
    val contadorParpadeoLargo: StateFlow<Int> = _contadorParpadeoLargo.asStateFlow()

    // Configuración vigente y dimensiones físicas actuales de la pantalla
    @Volatile
    private var configuracionActual = ConfiguracionSeguimientoOcular()

    @Volatile
    private var anchoPantallaPx = 1080f

    @Volatile
    private var altoPantallaPx = 2400f

    @Volatile
    private var margenToleranciaPx = 36f

    // Controlador de blancos oculares conectado a retroalimentación háptica y sonora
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

    // Motor de cámara frontal que alimenta muestras faciales al estimador
    private val motorCamara = MotorCamaraOcular(
        contexto = contexto.applicationContext,
        alRecibirMuestra = { muestra -> procesarMuestra(muestra) },
        alCambiarEstadoMotor = { estado, mensajeError ->
            _estadoMotor.value = estado
            _errorMotor.value = mensajeError
        }
    )

    // Verifica si la aplicación cuenta con permiso de cámara frontal
    fun tienePermisoCamara(): Boolean = motorCamara.tienePermisoCamara()

    // Aplica en tiempo real una nueva configuración de seguimiento ocular
    fun actualizarConfiguracion(configuracion: ConfiguracionSeguimientoOcular) {
        configuracionActual = configuracion
    }

    // Actualiza las dimensiones de pantalla y el margen de tolerancia
    fun actualizarDimensionesPantalla(anchoPx: Float, altoPx: Float, margenPx: Float) {
        if (anchoPx > 10f && altoPx > 10f) {
            anchoPantallaPx = anchoPx
            altoPantallaPx = altoPx
            margenToleranciaPx = margenPx.coerceIn(12f, 72f)
        }
    }

    // Reinicia el estimador y arranca la cámara vinculada al ciclo de vida
    fun iniciar(propietarioCicloVida: LifecycleOwner) {
        estimador.reiniciar()
        _pausadoTemporalmente.value = false
        motorCamara.iniciar(propietarioCicloVida)
    }

    // Detiene la cámara y limpia el estado de mirada y fijación
    fun detener() {
        motorCamara.detener()
        estimador.reiniciar()
        controladorFijacion.cancelarConfirmacionPendiente()
        _estadoMirada.value = EstadoMirada()
        _estadoFijacion.value = EstadoFijacionOcular()
    }

    // Marca si la calibración está activa suspendiendo selecciones sobre controles
    fun establecerCalibracionEnCurso(enCurso: Boolean) {
        _calibracionEnCurso.value = enCurso
        if (enCurso) {
            controladorFijacion.cancelarConfirmacionPendiente()
            _estadoFijacion.value = EstadoFijacionOcular()
        }
    }

    // Alterna la pausa temporal del puntero ocular sin apagar la cámara
    fun alternarPausaTemporal() {
        val nuevo = !_pausadoTemporalmente.value
        _pausadoTemporalmente.value = nuevo
        if (nuevo) {
            controladorFijacion.cancelarConfirmacionPendiente()
            _estadoFijacion.value = EstadoFijacionOcular()
        }
    }

    // Emite vibración y tono al completar un punto de calibración
    fun reproducirSonidoCalibracion() {
        gestorHaptico.vibrarCambioOracion()
        sonido.reproducirPuntoCalibracion()
    }

    // Confirma la acción delicada pendiente mediante la fuente recibida
    fun confirmarAccionPendiente(fuente: FuenteConfirmacion): Boolean {
        val ejecutado = controladorFijacion.confirmarPendiente(fuente)
        if (ejecutado) {
            _estadoFijacion.value = _estadoFijacion.value.copy(confirmacionPendiente = null)
        }
        return ejecutado
    }

    // Cancela la acción delicada pendiente y limpia el estado observable
    fun cancelarConfirmacionPendiente(): Boolean {
        val cancelado = controladorFijacion.cancelarConfirmacionPendiente()
        if (cancelado) {
            _estadoFijacion.value = _estadoFijacion.value.copy(confirmacionPendiente = null)
        }
        return cancelado
    }

    // Procesa pulsaciones externas para reanudar cursor, confirmar o activar controles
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

    // Evalúa una frase dictada para confirmar o cancelar acciones delicadas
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

    // Transforma cada muestra facial en estado de mirada y avance de fijación
    private fun procesarMuestra(muestra: MuestraFacial) {
        val configuracion = configuracionActual
        val mirada = estimador.procesar(
            muestra = muestra,
            calibracion = configuracion.calibracion,
            sensibilidad = configuracion.sensibilidad
        )
        _estadoMirada.value = mirada

        if (mirada.parpadeoLargoReciente) {
            _contadorParpadeoLargo.value = _contadorParpadeoLargo.value + 1
            // Reanuda el cursor sin manos si estaba pausado temporalmente
            if (configuracion.activo && !_calibracionEnCurso.value && _pausadoTemporalmente.value) {
                _pausadoTemporalmente.value = false
                gestorHaptico.vibrarToqueLigero()
                sonido.reproducirSeleccion()
                return
            }
        }

        if (!configuracion.activo || _calibracionEnCurso.value) return

        // Deshabilita la fijación mientras el cursor está en pausa temporal
        val miradaActivaParaFijacion = mirada.rostroDetectado && !mirada.ojosCerrados && !_pausadoTemporalmente.value

        val xPx = mirada.xNormalizada * anchoPantallaPx
        val yPx = mirada.yNormalizada * altoPantallaPx
        val ahora = System.currentTimeMillis()

        // Evalúa blancos y dispara acciones de interfaz en el hilo principal
        manejadorPrincipal.post {
            val estadoFijacionActual = controladorFijacion.actualizar(
                xPantallaPx = xPx,
                yPantallaPx = yPx,
                miradaValida = miradaActivaParaFijacion,
                progresoParpadeoLargo = mirada.progresoParpadeoLargo,
                parpadeoLargoDetectado = mirada.parpadeoLargoReciente,
                configuracion = configuracion,
                margenToleranciaPx = margenToleranciaPx,
                ahoraMs = ahora
            )
            _estadoFijacion.value = estadoFijacionActual
        }
    }

    // Detiene el seguimiento ocular y libera el generador de tonos
    fun liberar() {
        detener()
        sonido.liberar()
    }
}
