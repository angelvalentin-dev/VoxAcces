package com.voxaccess.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.ContextCompat
import com.voxaccess.app.ui.components.VoxBottomBar
import com.voxaccess.app.ui.components.VoxPantalla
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

                if (!bienvenidaVista || mostrarBienvenidaManual) {
                    BienvenidaDialog(
                        alFinalizarOOmitir = { modeloVista.marcarBienvenidaVista() },
                        alVibrarToque = { modeloVista.gestorHaptico.vibrarToqueLigero() }
                    )
                }

                Scaffold(
                    containerColor = colores.fondo,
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
            }
        }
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
