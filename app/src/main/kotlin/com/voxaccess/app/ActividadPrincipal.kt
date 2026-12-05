package com.voxaccess.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Resources
import android.os.Build
import android.os.Bundle
import android.speech.RecognizerIntent
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.voxaccess.app.eyetracking.ConfiguracionSeguimientoOcular
import com.voxaccess.app.ui.components.BarraInferiorVox
import com.voxaccess.app.ui.components.PantallaVox
import com.voxaccess.app.ui.eyetracking.BarraEstadoOcular
import com.voxaccess.app.ui.eyetracking.CapaCursorOcular
import com.voxaccess.app.ui.eyetracking.ContextoOcularUI
import com.voxaccess.app.ui.eyetracking.DialogoCalibracionOcular
import com.voxaccess.app.ui.eyetracking.DialogoConfirmacionOcular
import com.voxaccess.app.ui.eyetracking.DialogoTutorialOcular
import com.voxaccess.app.ui.eyetracking.LocalContextoOcular
import com.voxaccess.app.ui.screens.DialogoBienvenida
import com.voxaccess.app.ui.screens.PantallaAjustes
import com.voxaccess.app.ui.screens.PantallaEntrada
import com.voxaccess.app.ui.screens.PantallaReproductor
import com.voxaccess.app.ui.theme.ESCALA_TEXTO_MINIMA
import com.voxaccess.app.ui.theme.TemaVox
import com.voxaccess.app.ui.theme.TemaVoxAccess
import com.voxaccess.app.ui.viewmodel.ModeloVistaPrincipal
import java.util.Locale

// Actividad principal que aloja la interfaz Compose y los permisos del sistema
class ActividadPrincipal : ComponentActivity() {

    // Modelo de vista que conserva el estado de las pantallas
    private val modeloVista: ModeloVistaPrincipal by viewModels()

    // Inicializa la interfaz Compose, permisos y flujos de seguimiento ocular
    override fun onCreate(estadoInstanciaGuardado: Bundle?) {
        super.onCreate(estadoInstanciaGuardado)

        // Procesa un enlace compartido cuando se abre desde otra aplicación
        procesarIntencion(intent)

        setContent {
            val escalaTexto by modeloVista.escalaTexto.collectAsState(initial = ESCALA_TEXTO_MINIMA)
            val altoContrasteActivo by modeloVista.altoContrasteActivo.collectAsState(initial = false)

            TemaVoxAccess(
                altoContraste = altoContrasteActivo,
                escalaTexto = escalaTexto
            ) {
                val colores = TemaVox.colores
                val densidad = LocalDensity.current
                val cicloVida = this@ActividadPrincipal
                val coordinadorOcular = modeloVista.coordinadorOcular

                val pantallaActual by modeloVista.pantallaActual.collectAsState()
                val cargando by modeloVista.cargando.collectAsState()
                val etapaCarga by modeloVista.etapaCarga.collectAsState()
                val mensajeEstado by modeloVista.mensajeEstado.collectAsState()
                val tipoErrorEntrada by modeloVista.tipoErrorEntrada.collectAsState()
                val textoEntrada by modeloVista.textoEntrada.collectAsState()
                val urlDictadaPendiente by modeloVista.urlDictadaPendiente.collectAsState()
                val articuloActivo by modeloVista.articuloActivo.collectAsState()
                val estadoReproductor by modeloVista.estadoReproductor.collectAsState()
                val mensajeAjustes by modeloVista.mensajeAjustes.collectAsState()

                val velocidadInicial by modeloVista.velocidadInicial.collectAsState(initial = 1.5f)
                val hapticoActivo by modeloVista.hapticoActivo.collectAsState(initial = true)
                val vozNaturalActiva by modeloVista.vozNaturalActiva.collectAsState(initial = true)
                val vozSeleccionada by modeloVista.idVozSeleccionada.collectAsState(initial = "")
                val nombreVozMostrado by modeloVista.nombreVozMostrado.collectAsState()
                val vocesDisponibles by modeloVista.vocesDisponibles.collectAsState()
                val cargandoVoces by modeloVista.cargandoVoces.collectAsState()
                val bienvenidaVista by modeloVista.bienvenidaVista.collectAsState(initial = true)
                val mostrarBienvenidaManual by modeloVista.mostrarBienvenidaManual.collectAsState()

                // Estados reactivos del seguimiento ocular y sus diálogos
                val configuracionOcular by modeloVista.configuracionOcular.collectAsState(
                    initial = ConfiguracionSeguimientoOcular()
                )
                val mostrarTutorialOcular by modeloVista.mostrarTutorialOcular.collectAsState()
                val mostrarCalibracionOcular by modeloVista.mostrarCalibracionOcular.collectAsState()
                val pausadoPorMirada by modeloVista.pausadoAutomaticamentePorMirada.collectAsState()

                val estadoMotorOcular by coordinadorOcular.estadoMotor.collectAsState()
                val errorMotorOcular by coordinadorOcular.errorMotor.collectAsState()
                val estadoMirada by coordinadorOcular.estadoMirada.collectAsState()
                val estadoFijacion by coordinadorOcular.estadoFijacion.collectAsState()
                val cursorOcularPausado by coordinadorOcular.pausadoTemporalmente.collectAsState()
                val calibrandoOcular by coordinadorOcular.calibracionEnCurso.collectAsState()
                val contadorParpadeoLargo by coordinadorOcular.contadorParpadeoLargo.collectAsState()

                var permisoCamaraConcedido by remember {
                    mutableStateOf(coordinadorOcular.tienePermisoCamara())
                }

                // Sincroniza dimensiones físicas de pantalla y margen de tolerancia ocular
                LaunchedEffect(densidad) {
                    val metricas = Resources.getSystem().displayMetrics
                    val margenPx = with(densidad) { 14.dp.toPx() }
                    coordinadorOcular.actualizarDimensionesPantalla(
                        anchoPx = metricas.widthPixels.toFloat(),
                        altoPx = metricas.heightPixels.toFloat(),
                        margenPx = margenPx
                    )
                }

                // Solicita permiso de cámara frontal para activar el seguimiento ocular
                val lanzadorPermisoCamara = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { concedido ->
                    permisoCamaraConcedido = concedido
                    if (concedido) {
                        modeloVista.cambiarSeguimientoOcularActivo(true)
                        coordinadorOcular.iniciar(cicloVida)
                    } else {
                        modeloVista.cambiarSeguimientoOcularActivo(false)
                    }
                }

                // Activa el seguimiento ocular solicitando cámara si aún falta permiso
                fun solicitarOActivarSeguimientoOcular(activar: Boolean) {
                    if (!activar) {
                        modeloVista.cambiarSeguimientoOcularActivo(false)
                        coordinadorOcular.detener()
                        return
                    }
                    if (coordinadorOcular.tienePermisoCamara()) {
                        permisoCamaraConcedido = true
                        modeloVista.cambiarSeguimientoOcularActivo(true)
                        coordinadorOcular.iniciar(cicloVida)
                    } else {
                        try {
                            lanzadorPermisoCamara.launch(Manifest.permission.CAMERA)
                        } catch (_: Exception) {
                            modeloVista.cambiarSeguimientoOcularActivo(false)
                        }
                    }
                }

                // Enlaza el encendido y apagado de la cámara al ciclo de vida
                DisposableEffect(cicloVida, configuracionOcular.activo, permisoCamaraConcedido) {
                    val observador = LifecycleEventObserver { _, evento ->
                        when (evento) {
                            Lifecycle.Event.ON_RESUME -> {
                                val tienePermiso = coordinadorOcular.tienePermisoCamara()
                                permisoCamaraConcedido = tienePermiso
                                if (configuracionOcular.activo && tienePermiso) {
                                    coordinadorOcular.iniciar(cicloVida)
                                }
                            }
                            Lifecycle.Event.ON_PAUSE -> {
                                coordinadorOcular.detener()
                            }
                            else -> Unit
                        }
                    }
                    cicloVida.lifecycle.addObserver(observador)

                    if (configuracionOcular.activo) {
                        if (coordinadorOcular.tienePermisoCamara()) {
                            coordinadorOcular.iniciar(cicloVida)
                        }
                    } else {
                        coordinadorOcular.detener()
                    }

                    onDispose {
                        cicloVida.lifecycle.removeObserver(observador)
                    }
                }

                // Alinea los colores de las barras del sistema con el tema activo
                LaunchedEffect(colores.fondo) {
                    val colorBarra = colores.fondo.toArgb()
                    @Suppress("DEPRECATION")
                    window.statusBarColor = colorBarra
                    @Suppress("DEPRECATION")
                    window.navigationBarColor = colorBarra
                }

                var permisoNotificacionSolicitado by rememberSaveable { mutableStateOf(false) }

                // Lanzador de permiso de notificaciones para Android 13 o superior
                val lanzadorPermisoNotificacion = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { _ -> }

                // Solicita una sola vez permiso de notificaciones si aún no existe
                fun asegurarPermisoNotificacion() {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !permisoNotificacionSolicitado) {
                        val concedido = ContextCompat.checkSelfPermission(
                            this@ActividadPrincipal,
                            Manifest.permission.POST_NOTIFICATIONS
                        ) == PackageManager.PERMISSION_GRANTED
                        if (!concedido) {
                            permisoNotificacionSolicitado = true
                            try {
                                lanzadorPermisoNotificacion.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } catch (_: Exception) {
                            }
                        }
                    }
                }

                // Verifica el permiso de notificación al comenzar la reproducción
                LaunchedEffect(estadoReproductor.reproduciendo) {
                    if (estadoReproductor.reproduciendo) {
                        asegurarPermisoNotificacion()
                    }
                }

                // Recibe la transcripción del dictado de voz para confirmarla
                val lanzadorDictado = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.StartActivityForResult()
                ) { resultado ->
                    if (resultado.resultCode == Activity.RESULT_OK) {
                        val coincidencias = resultado.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                        val textoDictado = coincidencias?.firstOrNull()
                        if (!textoDictado.isNullOrBlank()) {
                            modeloVista.recibirTextoDictado(textoDictado)
                        }
                    }
                }

                // Recibe comandos de voz para resolver una doble confirmación ocular
                val lanzadorConfirmacionVoz = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.StartActivityForResult()
                ) { resultado ->
                    if (resultado.resultCode == Activity.RESULT_OK) {
                        val coincidencias = resultado.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                        val frase = coincidencias?.firstOrNull()
                        if (!frase.isNullOrBlank()) {
                            coordinadorOcular.procesarComandoVozConfirmacion(frase)
                        }
                    }
                }

                val contextoOcularUI = remember(
                    coordinadorOcular,
                    configuracionOcular.activo,
                    estadoMotorOcular,
                    estadoMirada,
                    estadoFijacion,
                    cursorOcularPausado,
                    calibrandoOcular
                ) {
                    ContextoOcularUI(
                        coordinador = coordinadorOcular,
                        activo = configuracionOcular.activo,
                        estadoMotor = estadoMotorOcular,
                        estadoMirada = estadoMirada,
                        estadoFijacion = estadoFijacion,
                        pausadoTemporalmente = cursorOcularPausado,
                        calibrando = calibrandoOcular
                    )
                }

                CompositionLocalProvider(LocalContextoOcular provides contextoOcularUI) {
                    if (!bienvenidaVista || mostrarBienvenidaManual) {
                        DialogoBienvenida(
                            alFinalizarOOmitir = { modeloVista.marcarBienvenidaVista() },
                            alVibrarToque = { modeloVista.gestorHaptico.vibrarToqueLigero() }
                        )
                    }

                    if (mostrarTutorialOcular) {
                        DialogoTutorialOcular(
                            tiempoFijacionMs = configuracionOcular.tiempoFijacionMs,
                            contadorParpadeoLargo = contadorParpadeoLargo,
                            alFinalizar = { modeloVista.cerrarTutorialOcular(iniciarCalibracion = false) },
                            alIniciarCalibracion = {
                                if (!configuracionOcular.activo) {
                                    solicitarOActivarSeguimientoOcular(true)
                                }
                                modeloVista.cerrarTutorialOcular(iniciarCalibracion = true)
                            },
                            alVibrarToque = { modeloVista.gestorHaptico.vibrarToqueLigero() }
                        )
                    }

                    if (mostrarCalibracionOcular && configuracionOcular.activo) {
                        DialogoCalibracionOcular(
                            estadoMirada = estadoMirada,
                            alRegistrarPunto = { coordinadorOcular.reproducirSonidoCalibracion() },
                            alCompletarCalibracion = { calibracion ->
                                modeloVista.guardarCalibracionOcular(calibracion)
                            },
                            alCancelar = { modeloVista.cerrarCalibracionOcular() }
                        )
                    }

                    // Muestra el diálogo de doble confirmación cuando existe una acción pendiente
                    estadoFijacion.confirmacionPendiente?.let { confirmacion ->
                        DialogoConfirmacionOcular(
                            confirmacion = confirmacion,
                            alConfirmarManual = { fuente ->
                                coordinadorOcular.confirmarAccionPendiente(fuente)
                            },
                            alIniciarConfirmacionVoz = {
                                val intencionVoz = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                    putExtra(
                                        RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                                        RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                                    )
                                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale("es", "MX"))
                                    putExtra(
                                        RecognizerIntent.EXTRA_PROMPT,
                                        "Di «Confirmar» o «Sí» para continuar, o «Cancelar»"
                                    )
                                }
                                try {
                                    lanzadorConfirmacionVoz.launch(intencionVoz)
                                } catch (_: Exception) {
                                }
                            },
                            alCancelar = { coordinadorOcular.cancelarConfirmacionPendiente() }
                        )
                    }

                    Box(modifier = Modifier.fillMaxSize()) {
                        Scaffold(
                            containerColor = colores.fondo,
                            topBar = {
                                BarraEstadoOcular(
                                    pausadoPorMirada = pausadoPorMirada,
                                    mensajeError = errorMotorOcular,
                                    alAlternarPausaCursor = {
                                        modeloVista.gestorHaptico.vibrarToqueLigero()
                                        coordinadorOcular.alternarPausaTemporal()
                                    },
                                    alAbrirTutorial = {
                                        modeloVista.gestorHaptico.vibrarToqueLigero()
                                        modeloVista.abrirTutorialOcular()
                                    },
                                    alAbrirCalibracion = {
                                        modeloVista.gestorHaptico.vibrarToqueLigero()
                                        modeloVista.abrirCalibracionOcular()
                                    },
                                    alSolicitarPermisoCamara = {
                                        solicitarOActivarSeguimientoOcular(true)
                                    }
                                )
                            },
                            bottomBar = {
                                BarraInferiorVox(
                                    pantallaActual = pantallaActual,
                                    alSeleccionarPantalla = { nuevaPantalla ->
                                        modeloVista.gestorHaptico.vibrarToqueLigero()
                                        if (nuevaPantalla != PantallaVox.AJUSTES) {
                                            modeloVista.limpiarMensajeAjustes()
                                        }
                                        modeloVista.navegarA(nuevaPantalla)
                                    }
                                )
                            }
                        ) { rellenoInterno ->
                            when (pantallaActual) {
                                PantallaVox.ENTRADA -> {
                                    PantallaEntrada(
                                        cargando = cargando,
                                        etapaCarga = etapaCarga,
                                        mensajeEstado = mensajeEstado,
                                        tipoErrorEntrada = tipoErrorEntrada,
                                        textoEntrada = textoEntrada,
                                        urlDictadaPendiente = urlDictadaPendiente,
                                        hayArticuloGuardado = articuloActivo != null,
                                        alCambiarTextoEntrada = { modeloVista.actualizarTextoEntrada(it) },
                                        alProcesarUrl = { url ->
                                            asegurarPermisoNotificacion()
                                            modeloVista.procesarEnlace(url)
                                        },
                                        alProcesarTextoDirecto = { texto ->
                                            asegurarPermisoNotificacion()
                                            modeloVista.procesarTextoDirecto(texto)
                                        },
                                        alCancelarCarga = { modeloVista.cancelarCarga() },
                                        alIniciarDictado = {
                                            val intencionDictado = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                                putExtra(
                                                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                                                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                                                )
                                                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale("es", "MX"))
                                                putExtra(
                                                    RecognizerIntent.EXTRA_PROMPT,
                                                    "Dicta la dirección web que deseas leer"
                                                )
                                            }
                                            try {
                                                lanzadorDictado.launch(intencionDictado)
                                            } catch (_: Exception) {
                                                // Omite la acción si el dispositivo carece de dictado
                                            }
                                        },
                                        alConfirmarDictado = {
                                            asegurarPermisoNotificacion()
                                            modeloVista.confirmarCargaDictado()
                                        },
                                        alDescartarDictado = { modeloVista.descartarConfirmacionDictado() },
                                        alAbrirArticuloGuardado = {
                                            modeloVista.navegarA(PantallaVox.REPRODUCTOR)
                                        },
                                        alVibrarToque = { modeloVista.gestorHaptico.vibrarToqueLigero() },
                                        modificador = Modifier
                                            .fillMaxSize()
                                            .padding(rellenoInterno)
                                    )
                                }

                                PantallaVox.REPRODUCTOR -> {
                                    PantallaReproductor(
                                        estado = estadoReproductor,
                                        tituloArticulo = articuloActivo?.titulo ?: "",
                                        oraciones = articuloActivo?.oraciones ?: emptyList(),
                                        pausadoPorMirada = pausadoPorMirada,
                                        alAlternarPausa = {
                                            asegurarPermisoNotificacion()
                                            modeloVista.alternarPausa()
                                        },
                                        alSiguienteOracion = { modeloVista.siguienteOracion() },
                                        alAnteriorOracion = { modeloVista.anteriorOracion() },
                                        alSaltarAOracion = { indice ->
                                            asegurarPermisoNotificacion()
                                            modeloVista.saltarAOracion(indice)
                                        },
                                        alAumentarVelocidad = { modeloVista.aumentarVelocidad() },
                                        alDisminuirVelocidad = { modeloVista.disminuirVelocidad() },
                                        alVibrarToque = { modeloVista.gestorHaptico.vibrarCambioOracion() },
                                        modificador = Modifier
                                            .fillMaxSize()
                                            .padding(rellenoInterno)
                                    )
                                }

                                PantallaVox.AJUSTES -> {
                                    PantallaAjustes(
                                        velocidadInicial = velocidadInicial,
                                        hapticoActivo = hapticoActivo,
                                        vozNaturalActiva = vozNaturalActiva,
                                        escalaTexto = escalaTexto,
                                        altoContrasteActivo = altoContrasteActivo,
                                        configuracionOcular = configuracionOcular,
                                        nombreVozSeleccionada = nombreVozMostrado,
                                        idVozSeleccionada = vozSeleccionada,
                                        vocesDisponibles = vocesDisponibles,
                                        cargandoVoces = cargandoVoces,
                                        mensajeAjustes = mensajeAjustes,
                                        alCambiarVelocidadInicial = { nuevaVelocidad ->
                                            modeloVista.cambiarVelocidadInicial(nuevaVelocidad)
                                        },
                                        alRestablecerVelocidad = {
                                            modeloVista.restablecerVelocidadPorDefecto()
                                        },
                                        alCambiarHapticoActivo = { activo ->
                                            modeloVista.cambiarHapticoActivo(activo)
                                        },
                                        alCambiarVozNaturalActiva = { activa ->
                                            modeloVista.cambiarVozNaturalActiva(activa)
                                        },
                                        alCambiarEscalaTexto = { nuevaEscala ->
                                            modeloVista.cambiarEscalaTexto(nuevaEscala)
                                        },
                                        alCambiarAltoContrasteActivo = { activo ->
                                            modeloVista.cambiarAltoContrasteActivo(activo)
                                        },
                                        alCambiarSeguimientoOcularActivo = { activar ->
                                            solicitarOActivarSeguimientoOcular(activar)
                                        },
                                        alCambiarTiempoFijacionOcular = { milisegundos ->
                                            modeloVista.cambiarTiempoFijacionOcular(milisegundos)
                                        },
                                        alCambiarPausaAutomaticaMirada = { activa ->
                                            modeloVista.cambiarPausaAutomaticaMirada(activa)
                                        },
                                        alCambiarDobleConfirmacionOcular = { activa ->
                                            modeloVista.cambiarDobleConfirmacionOcular(activa)
                                        },
                                        alCambiarSensibilidadOcular = { sensibilidad ->
                                            modeloVista.cambiarSensibilidadOcular(sensibilidad)
                                        },
                                        alAbrirCalibracionOcular = {
                                            modeloVista.abrirCalibracionOcular()
                                        },
                                        alRestablecerCalibracionOcular = {
                                            modeloVista.restablecerCalibracionOcular()
                                        },
                                        alAbrirTutorialOcular = {
                                            modeloVista.abrirTutorialOcular()
                                        },
                                        alSeleccionarVoz = { voz ->
                                            modeloVista.seleccionarVoz(voz)
                                        },
                                        alProbarVoz = { idVoz ->
                                            modeloVista.probarVoz(idVoz)
                                        },
                                        alBorrarArticulosGuardados = {
                                            modeloVista.borrarArticulosGuardados()
                                        },
                                        alAbrirBienvenida = {
                                            modeloVista.abrirBienvenida()
                                        },
                                        alAbrirAjustesTTS = {
                                            modeloVista.abrirAjustesTTS()
                                        },
                                        alVibrarToque = { modeloVista.gestorHaptico.vibrarToqueLigero() },
                                        modificador = Modifier
                                            .fillMaxSize()
                                            .padding(rellenoInterno)
                                    )
                                }
                            }
                        }

                        // Superpone el puntero ocular sobre toda la pantalla principal
                        CapaCursorOcular()
                    }
                }
            }
        }
    }

    // Intercepta teclas y pulsadores externos para confirmar o activar controles
    override fun dispatchKeyEvent(evento: KeyEvent): Boolean {
        if (evento.action == KeyEvent.ACTION_DOWN) {
            val esPulsadorConfirmacion = when (evento.keyCode) {
                KeyEvent.KEYCODE_SPACE,
                KeyEvent.KEYCODE_ENTER,
                KeyEvent.KEYCODE_DPAD_CENTER,
                KeyEvent.KEYCODE_HEADSETHOOK,
                KeyEvent.KEYCODE_BUTTON_A -> true
                KeyEvent.KEYCODE_VOLUME_UP -> {
                    // Permite confirmar con volumen arriba solo si hay confirmación pendiente
                    modeloVista.coordinadorOcular.controladorFijacion.obtenerConfirmacionPendiente() != null
                }
                else -> false
            }
            if (esPulsadorConfirmacion && modeloVista.coordinadorOcular.manejarPulsadorExterno()) {
                return true
            }
            if (evento.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN &&
                modeloVista.coordinadorOcular.cancelarConfirmacionPendiente()
            ) {
                return true
            }
        }
        return super.dispatchKeyEvent(evento)
    }

    // Recibe enlaces compartidos cuando la actividad ya se encontraba abierta
    override fun onNewIntent(intencion: Intent) {
        super.onNewIntent(intencion)
        setIntent(intencion)
        procesarIntencion(intencion)
    }

    // Extrae el texto compartido por otra aplicación y solicita su lectura
    private fun procesarIntencion(intencion: Intent?) {
        if (intencion == null) return
        if (intencion.action == Intent.ACTION_SEND && intencion.type == "text/plain") {
            val textoCompartido = intencion.getStringExtra(Intent.EXTRA_TEXT)
            if (!textoCompartido.isNullOrBlank()) {
                modeloVista.procesarEnlaceCompartido(textoCompartido)
            }
        }
    }
}
