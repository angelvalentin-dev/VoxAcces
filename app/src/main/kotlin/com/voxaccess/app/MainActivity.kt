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
import com.voxaccess.app.ui.components.VoxBottomBar
import com.voxaccess.app.ui.components.VoxPantalla
import com.voxaccess.app.ui.eyetracking.BarraEstadoOcular
import com.voxaccess.app.ui.eyetracking.CalibracionOcularDialog
import com.voxaccess.app.ui.eyetracking.CapaCursorOcular
import com.voxaccess.app.ui.eyetracking.ContextoOcularUI
import com.voxaccess.app.ui.eyetracking.DialogoConfirmacionOcular
import com.voxaccess.app.ui.eyetracking.LocalContextoOcular
import com.voxaccess.app.ui.eyetracking.TutorialOcularDialog
import com.voxaccess.app.ui.screens.AjustesScreen
import com.voxaccess.app.ui.screens.BienvenidaDialog
import com.voxaccess.app.ui.screens.EntradaScreen
import com.voxaccess.app.ui.screens.ReproductorScreen
import com.voxaccess.app.ui.theme.ESCALA_TEXTO_MINIMA
import com.voxaccess.app.ui.theme.TemaVox
import com.voxaccess.app.ui.theme.VoxAccessTheme
import com.voxaccess.app.ui.viewmodel.MainViewModel
import java.util.Locale

class MainActivity : ComponentActivity() {

    private val modeloVista: MainViewModel by viewModels()

    override fun onCreate(estadoInstanciaGuardado: Bundle?) {
        super.onCreate(estadoInstanciaGuardado)

        // Procesar un enlace compartido al abrir la app
        procesarIntencion(intent)

        setContent {
            val escalaTexto by modeloVista.escalaTexto.collectAsState(initial = ESCALA_TEXTO_MINIMA)
            val altoContrasteActivo by modeloVista.altoContrasteActivo.collectAsState(initial = false)

            VoxAccessTheme(
                altoContraste = altoContrasteActivo,
                escalaTexto = escalaTexto
            ) {
                val colores = TemaVox.colores
                val densidad = LocalDensity.current
                val cicloVida = this@MainActivity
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

                // Estados del seguimiento ocular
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

                // Sincronizar dimensiones de pantalla y tolerancia angular (14 dp absorbidos por blancos grandes)
                LaunchedEffect(densidad) {
                    val metricas = Resources.getSystem().displayMetrics
                    val margenPx = with(densidad) { 14.dp.toPx() }
                    coordinadorOcular.actualizarDimensionesPantalla(
                        anchoPx = metricas.widthPixels.toFloat(),
                        altoPx = metricas.heightPixels.toFloat(),
                        margenPx = margenPx
                    )
                }

                // Permiso de cámara frontal para el seguimiento ocular local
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

                // Vincular inicio y liberación limpia de la cámara al ciclo de vida de la actividad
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

                LaunchedEffect(colores.fondo) {
                    val colorBarra = colores.fondo.toArgb()
                    @Suppress("DEPRECATION")
                    window.statusBarColor = colorBarra
                    @Suppress("DEPRECATION")
                    window.navigationBarColor = colorBarra
                }

                var permisoNotificacionSolicitado by rememberSaveable { mutableStateOf(false) }

                // Permiso de notificaciones para Android 13+
                val lanzadorPermisoNotificacion = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { _ -> }

                fun asegurarPermisoNotificacion() {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !permisoNotificacionSolicitado) {
                        val concedido = ContextCompat.checkSelfPermission(
                            this@MainActivity,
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

                // Solicitar permiso de notificación al iniciar la primera reproducción
                LaunchedEffect(estadoReproductor.reproduciendo) {
                    if (estadoReproductor.reproduciendo) {
                        asegurarPermisoNotificacion()
                    }
                }

                // Lanzador del dictado por voz: limpia espacios y pide confirmación antes de descargar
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

                // Lanzador de comando de voz para doble confirmación ocular (anti-Toque de Midas)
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
                        BienvenidaDialog(
                            alFinalizarOOmitir = { modeloVista.marcarBienvenidaVista() },
                            alVibrarToque = { modeloVista.gestorHaptico.vibrarToqueLigero() }
                        )
                    }

                    if (mostrarTutorialOcular) {
                        TutorialOcularDialog(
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
                        CalibracionOcularDialog(
                            estadoMirada = estadoMirada,
                            alRegistrarPunto = { coordinadorOcular.reproducirSonidoCalibracion() },
                            alCompletarCalibracion = { calibracion ->
                                modeloVista.guardarCalibracionOcular(calibracion)
                            },
                            alCancelar = { modeloVista.cerrarCalibracionOcular() }
                        )
                    }

                    // Superposición de doble confirmación (anti-Toque de Midas)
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
                                VoxBottomBar(
                                    pantallaActual = pantallaActual,
                                    alSeleccionarPantalla = { nuevaPantalla ->
                                        modeloVista.gestorHaptico.vibrarToqueLigero()
                                        if (nuevaPantalla != VoxPantalla.AJUSTES) {
                                            modeloVista.limpiarMensajeAjustes()
                                        }
                                        modeloVista.navegarA(nuevaPantalla)
                                    }
                                )
                            }
                        ) { rellenoInterno ->
                            when (pantallaActual) {
                                VoxPantalla.ENTRADA -> {
                                    EntradaScreen(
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
                                                // El dispositivo no tiene dictado por voz
                                            }
                                        },
                                        alConfirmarDictado = {
                                            asegurarPermisoNotificacion()
                                            modeloVista.confirmarCargaDictado()
                                        },
                                        alDescartarDictado = { modeloVista.descartarConfirmacionDictado() },
                                        alAbrirArticuloGuardado = {
                                            modeloVista.navegarA(VoxPantalla.REPRODUCTOR)
                                        },
                                        alVibrarToque = { modeloVista.gestorHaptico.vibrarToqueLigero() },
                                        modificador = Modifier
                                            .fillMaxSize()
                                            .padding(rellenoInterno)
                                    )
                                }

                                VoxPantalla.REPRODUCTOR -> {
                                    ReproductorScreen(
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

                                VoxPantalla.AJUSTES -> {
                                    AjustesScreen(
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
                                        alCambiarTiempoFijacionOcular = { ms ->
                                            modeloVista.cambiarTiempoFijacionOcular(ms)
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

                        // Cursor ocular persistente sobre la pantalla principal
                        CapaCursorOcular()
                    }
                }
            }
        }
    }

    /**
     * Compatibilidad con pulsadores externos e Interruptores por Cámara:
     * permite confirmar acciones delicadas o activar el botón bajo la mirada con un pulsador físico.
     */
    override fun dispatchKeyEvent(evento: KeyEvent): Boolean {
        if (evento.action == KeyEvent.ACTION_DOWN) {
            val esPulsadorConfirmacion = when (evento.keyCode) {
                KeyEvent.KEYCODE_SPACE,
                KeyEvent.KEYCODE_ENTER,
                KeyEvent.KEYCODE_DPAD_CENTER,
                KeyEvent.KEYCODE_HEADSETHOOK,
                KeyEvent.KEYCODE_BUTTON_A -> true
                KeyEvent.KEYCODE_VOLUME_UP -> {
                    // Volumen + actúa como pulsador cuando hay una doble confirmación pendiente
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

    override fun onNewIntent(intencion: Intent) {
        super.onNewIntent(intencion)
        setIntent(intencion)
        procesarIntencion(intencion)
    }

    private fun procesarIntencion(intencion: Intent?) {
        if (intencion == null) return
        if (intencion.action == Intent.ACTION_SEND && intencion.type == "text/plain") {
            val textoCompartido = intencion.getStringExtra(Intent.EXTRA_TEXT)
            if (!textoCompartido.isNullOrBlank()) {
                modeloVista.procesarIntentCompartido(textoCompartido)
            }
        }
    }
}
