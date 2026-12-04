package com.voxaccess.app.ui.viewmodel

import android.app.Application
import android.content.Intent
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.voxaccess.app.VoxAccessApp
import com.voxaccess.app.audio.ControladorTTS
import com.voxaccess.app.audio.EstadoReproductor
import com.voxaccess.app.audio.InformacionVoz
import com.voxaccess.app.eyetracking.CalibracionOcular
import com.voxaccess.app.eyetracking.ConfiguracionSeguimientoOcular
import com.voxaccess.app.eyetracking.CoordinadorSeguimientoOcular
import com.voxaccess.app.preferences.PreferenciasApp
import com.voxaccess.app.service.ServicioLectura
import com.voxaccess.app.ui.components.VoxPantalla
import com.voxaccess.core.extractor.ExtraccionFallidaException
import com.voxaccess.core.model.ArticuloWeb
import com.voxaccess.core.repository.DescargaCanceladaException
import com.voxaccess.core.repository.EtapaCarga
import com.voxaccess.core.validator.ValidadorUrl
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class TipoErrorEntrada {
    NINGUNO,
    URL_INVALIDA,
    RED_O_SERVIDOR,
    BLOQUEO_O_JAVASCRIPT,
    CANCELADO
}

class MainViewModel(aplicacion: Application) : AndroidViewModel(aplicacion) {

    private val aplicacionVox = aplicacion as VoxAccessApp
    private val repositorio = aplicacionVox.repositorioArticulos
    private val preferencias = aplicacionVox.preferencias
    val gestorHaptico = aplicacionVox.gestorHaptico

    val controladorTTS: ControladorTTS = aplicacionVox.controladorTTS
    val coordinadorOcular: CoordinadorSeguimientoOcular = aplicacionVox.coordinadorOcular

    private var trabajoCarga: Job? = null

    private val _pantallaActual = MutableStateFlow(VoxPantalla.ENTRADA)
    val pantallaActual: StateFlow<VoxPantalla> = _pantallaActual.asStateFlow()

    private val _cargando = MutableStateFlow(false)
    val cargando: StateFlow<Boolean> = _cargando.asStateFlow()

    private val _etapaCarga = MutableStateFlow<EtapaCarga?>(null)
    val etapaCarga: StateFlow<EtapaCarga?> = _etapaCarga.asStateFlow()

    private val _mensajeEstado = MutableStateFlow("Listo para capturar artículo.")
    val mensajeEstado: StateFlow<String> = _mensajeEstado.asStateFlow()

    private val _tipoErrorEntrada = MutableStateFlow(TipoErrorEntrada.NINGUNO)
    val tipoErrorEntrada: StateFlow<TipoErrorEntrada> = _tipoErrorEntrada.asStateFlow()

    // Se conserva al ocurrir error para editarlo sin volver a pegarlo
    private val _textoEntrada = MutableStateFlow("")
    val textoEntrada: StateFlow<String> = _textoEntrada.asStateFlow()

    private val _ultimoEnlaceIntentado = MutableStateFlow("")
    val ultimoEnlaceIntentado: StateFlow<String> = _ultimoEnlaceIntentado.asStateFlow()

    // Dirección dictada por voz limpia, pendiente de confirmación antes de descargar
    private val _urlDictadaPendiente = MutableStateFlow<String?>(null)
    val urlDictadaPendiente: StateFlow<String?> = _urlDictadaPendiente.asStateFlow()

    private val _articuloActivo = MutableStateFlow<ArticuloWeb?>(null)
    val articuloActivo: StateFlow<ArticuloWeb?> = _articuloActivo.asStateFlow()

    private val _mostrarBienvenidaManual = MutableStateFlow(false)
    val mostrarBienvenidaManual: StateFlow<Boolean> = _mostrarBienvenidaManual.asStateFlow()

    private val _mostrarTutorialOcular = MutableStateFlow(false)
    val mostrarTutorialOcular: StateFlow<Boolean> = _mostrarTutorialOcular.asStateFlow()

    private val _mostrarCalibracionOcular = MutableStateFlow(false)
    val mostrarCalibracionOcular: StateFlow<Boolean> = _mostrarCalibracionOcular.asStateFlow()

    private val _pausadoAutomaticamentePorMirada = MutableStateFlow(false)
    val pausadoAutomaticamentePorMirada: StateFlow<Boolean> = _pausadoAutomaticamentePorMirada.asStateFlow()

    private val _mensajeAjustes = MutableStateFlow<String?>(null)
    val mensajeAjustes: StateFlow<String?> = _mensajeAjustes.asStateFlow()

    val estadoReproductor: StateFlow<EstadoReproductor> = controladorTTS.estado

    // Preferencias
    val velocidadInicial = preferencias.flujoVelocidadInicial
    val hapticoActivo = preferencias.flujoHapticoActivo
    val vozNaturalActiva = preferencias.flujoVozNaturalActiva
    val idVozSeleccionada = preferencias.flujoVozSeleccionada
    val vozSeleccionada = idVozSeleccionada
    val escalaTexto = preferencias.flujoEscalaTexto
    val altoContrasteActivo = preferencias.flujoAltoContraste
    val bienvenidaVista = preferencias.flujoBienvenidaVista
    val configuracionOcular = preferencias.flujoConfiguracionOcular
    val tutorialOcularVisto = preferencias.flujoTutorialOcularVisto

    val vocesDisponibles: StateFlow<List<InformacionVoz>> = controladorTTS.vocesInfoDisponibles

    val cargandoVoces: StateFlow<Boolean> = controladorTTS.ttsInicializadoFlujo
        .map { !it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val nombreVozMostrado: StateFlow<String> = combine(
        preferencias.flujoVozSeleccionada,
        controladorTTS.vocesInfoDisponibles,
        controladorTTS.ttsInicializadoFlujo
    ) { idVoz, _, inicializado ->
        if (!inicializado) {
            "Cargando voz del sistema…"
        } else {
            controladorTTS.resolverNombreAmigable(idVoz)
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = "Cargando voz del sistema…"
    )

    init {
        // Recuperar el último artículo guardado y su índice exacto de oración
        viewModelScope.launch {
            repositorio.obtenerArticuloActivo()?.let { guardado ->
                _articuloActivo.value = guardado
                if (controladorTTS.estado.value.totalOraciones == 0) {
                    val posicion = preferencias.flujoPosicionLectura.first()
                    val indiceRestaurado = if (posicion.articuloId == guardado.id) {
                        posicion.indiceOracion.coerceIn(0, (guardado.oraciones.size - 1).coerceAtLeast(0))
                    } else {
                        0
                    }
                    val velocidad = preferencias.flujoVelocidadInicial.first()
                    controladorTTS.cargarOraciones(
                        lista = guardado.oraciones,
                        idioma = guardado.idioma,
                        velocidadInicial = velocidad,
                        indiceInicial = indiceRestaurado
                    )
                }
            }
        }

        // Persistir automáticamente el índice de la oración al pausar o cambiar de posición
        viewModelScope.launch {
            controladorTTS.estado
                .map { Triple(_articuloActivo.value?.id, it.indiceOracionActual, it.pausado) }
                .distinctUntilChanged()
                .collect { (articuloId, indice, _) ->
                    if (!articuloId.isNullOrBlank() && controladorTTS.estado.value.totalOraciones > 0) {
                        preferencias.guardarPosicionLectura(articuloId, indice)
                    }
                }
        }

        viewModelScope.launch {
            hapticoActivo.collect { activo ->
                gestorHaptico.habilitado = activo
            }
        }

        viewModelScope.launch {
            velocidadInicial.collect { velocidad ->
                if (!controladorTTS.estado.value.reproduciendo) {
                    controladorTTS.cambiarVelocidad(velocidad)
                }
            }
        }

        viewModelScope.launch {
            combine(idVozSeleccionada, vozNaturalActiva) { voz, natural ->
                voz to natural
            }.collect { (voz, natural) ->
                controladorTTS.configurarVozPreferida(voz, natural)
            }
        }

        // Sincronizar configuración de seguimiento ocular con el coordinador
        viewModelScope.launch {
            configuracionOcular.collect { config ->
                coordinadorOcular.actualizarConfiguracion(config)
                if (!config.activo || !config.pausaAutomaticaMirada) {
                    _pausadoAutomaticamentePorMirada.value = false
                }
            }
        }

        // Pausa y reanudación automática al apartar o regresar la vista a la pantalla
        viewModelScope.launch {
            combine(
                configuracionOcular,
                coordinadorOcular.estadoMirada.map { it.mirandoPantalla }.distinctUntilChanged(),
                coordinadorOcular.calibracionEnCurso
            ) { config, mirandoPantalla, calibrando ->
                Triple(config, mirandoPantalla, calibrando)
            }.collect { (config, mirandoPantalla, calibrando) ->
                if (!config.activo || !config.pausaAutomaticaMirada || calibrando) return@collect
                if (!mirandoPantalla) {
                    if (controladorTTS.estado.value.reproduciendo) {
                        _pausadoAutomaticamentePorMirada.value = true
                        controladorTTS.pausar()
                    }
                } else {
                    if (_pausadoAutomaticamentePorMirada.value &&
                        !controladorTTS.estado.value.reproduciendo &&
                        controladorTTS.estado.value.totalOraciones > 0
                    ) {
                        _pausadoAutomaticamentePorMirada.value = false
                        controladorTTS.reproducir()
                    }
                }
            }
        }
    }

    fun navegarA(pantalla: VoxPantalla) {
        _pantallaActual.value = pantalla
    }

    fun actualizarTextoEntrada(nuevoTexto: String) {
        _textoEntrada.value = nuevoTexto
    }

    fun recibirTextoDictado(textoCrudo: String) {
        val limpia = ValidadorUrl.limpiarTextoDictado(textoCrudo)
        if (limpia.isBlank()) {
            _mensajeEstado.value = "No se reconoció una dirección web en el dictado."
            _tipoErrorEntrada.value = TipoErrorEntrada.URL_INVALIDA
            return
        }
        _textoEntrada.value = limpia
        _ultimoEnlaceIntentado.value = limpia
        _urlDictadaPendiente.value = limpia
        _tipoErrorEntrada.value = TipoErrorEntrada.NINGUNO
        _mensajeEstado.value = "Dirección dictada lista para confirmar o editar: $limpia"
    }

    fun confirmarCargaDictado() {
        val url = _urlDictadaPendiente.value ?: _textoEntrada.value
        _urlDictadaPendiente.value = null
        if (url.isNotBlank()) {
            procesarEnlace(url)
        }
    }

    fun descartarConfirmacionDictado() {
        _urlDictadaPendiente.value = null
    }

    fun cancelarCarga() {
        if (!_cargando.value) return
        repositorio.cancelarDescargaActual()
        trabajoCarga?.cancel()
        trabajoCarga = null
        _cargando.value = false
        _etapaCarga.value = null
        _tipoErrorEntrada.value = TipoErrorEntrada.CANCELADO
        _mensajeEstado.value = "Carga cancelada. Puedes editar el enlace o reintentar."
    }

    fun procesarEnlace(urlOTexto: String, reproducirDeInmediato: Boolean = true) {
        if (_cargando.value) return

        val entrada = urlOTexto.trim()
        _textoEntrada.value = entrada
        _ultimoEnlaceIntentado.value = entrada
        _urlDictadaPendiente.value = null
        _tipoErrorEntrada.value = TipoErrorEntrada.NINGUNO
        _cargando.value = true
        _etapaCarga.value = EtapaCarga.VALIDANDO
        _mensajeEstado.value = "Validando dirección web..."

        trabajoCarga = viewModelScope.launch {
            try {
                val resultado = repositorio.procesarYGuardar(entrada) { etapa ->
                    _etapaCarga.value = etapa
                    _mensajeEstado.value = when (etapa) {
                        EtapaCarga.VALIDANDO -> "Validando dirección web..."
                        EtapaCarga.DESCARGANDO -> "Descargando artículo..."
                        EtapaCarga.EXTRAYENDO -> "Extrayendo contenido principal..."
                    }
                }
                _cargando.value = false
                _etapaCarga.value = null

                resultado.onSuccess { articulo ->
                    _articuloActivo.value = articulo
                    _tipoErrorEntrada.value = TipoErrorEntrada.NINGUNO
                    _mensajeEstado.value = "Artículo listo: ${articulo.titulo}"
                    preferencias.guardarPosicionLectura(articulo.id, 0)

                    controladorTTS.cargarOraciones(
                        lista = articulo.oraciones,
                        idioma = articulo.idioma,
                        velocidadInicial = estadoReproductor.value.velocidad,
                        indiceInicial = 0
                    )

                    _pantallaActual.value = VoxPantalla.REPRODUCTOR

                    if (reproducirDeInmediato) {
                        controladorTTS.reproducir()
                    }
                }.onFailure { error ->
                    _tipoErrorEntrada.value = clasificarErrorEntrada(error)
                    _mensajeEstado.value = error.message ?: "Ocurrió un error al procesar el enlace."
                }
            } catch (_: CancellationException) {
                _cargando.value = false
                _etapaCarga.value = null
                _tipoErrorEntrada.value = TipoErrorEntrada.CANCELADO
                _mensajeEstado.value = "Carga cancelada. Puedes editar el enlace o reintentar."
            }
        }
    }

    fun procesarTextoDirecto(texto: String, tituloOpcional: String? = null, reproducirDeInmediato: Boolean = true) {
        if (_cargando.value) return

        _cargando.value = true
        _etapaCarga.value = EtapaCarga.EXTRAYENDO
        _tipoErrorEntrada.value = TipoErrorEntrada.NINGUNO
        _mensajeEstado.value = "Preparando texto pegado para lectura..."

        viewModelScope.launch {
            val resultado = repositorio.procesarTextoDirecto(texto, tituloOpcional)
            _cargando.value = false
            _etapaCarga.value = null

            resultado.onSuccess { articulo ->
                _articuloActivo.value = articulo
                _tipoErrorEntrada.value = TipoErrorEntrada.NINGUNO
                _mensajeEstado.value = "Texto listo: ${articulo.titulo}"
                preferencias.guardarPosicionLectura(articulo.id, 0)

                controladorTTS.cargarOraciones(
                    lista = articulo.oraciones,
                    idioma = articulo.idioma,
                    velocidadInicial = estadoReproductor.value.velocidad,
                    indiceInicial = 0
                )

                _pantallaActual.value = VoxPantalla.REPRODUCTOR
                if (reproducirDeInmediato) {
                    controladorTTS.reproducir()
                }
            }.onFailure { error ->
                _tipoErrorEntrada.value = TipoErrorEntrada.BLOQUEO_O_JAVASCRIPT
                _mensajeEstado.value = error.message ?: "No se pudo preparar el texto pegado."
            }
        }
    }

    private fun clasificarErrorEntrada(error: Throwable): TipoErrorEntrada {
        if (error is DescargaCanceladaException) return TipoErrorEntrada.CANCELADO
        if (error is IllegalArgumentException) return TipoErrorEntrada.URL_INVALIDA
        if (error is ExtraccionFallidaException) return TipoErrorEntrada.BLOQUEO_O_JAVASCRIPT

        val msg = error.message.orEmpty().lowercase()
        return when {
            msg.contains("robots.txt") ||
                msg.contains("restringe") ||
                msg.contains("anti-bot") ||
                msg.contains("javascript") ||
                msg.contains("suscripción") ||
                msg.contains("403") ||
                msg.contains("401") -> TipoErrorEntrada.BLOQUEO_O_JAVASCRIPT

            msg.contains("inválid") ||
                msg.contains("esquema") ||
                msg.contains("dominio") ||
                msg.contains("vacío") ||
                msg.contains("privadas") ||
                msg.contains("locales") -> TipoErrorEntrada.URL_INVALIDA

            else -> TipoErrorEntrada.RED_O_SERVIDOR
        }
    }

    fun procesarIntentCompartido(textoCompartido: String) {
        // Abrir y reproducir el enlace compartido de inmediato
        procesarEnlace(textoCompartido, reproducirDeInmediato = true)
    }

    fun alternarPausa() {
        // Una acción manual sobre pausa/reanudar anula cualquier pausa automática por mirada pendiente
        _pausadoAutomaticamentePorMirada.value = false
        controladorTTS.alternarPausaReanudar()
    }

    fun siguienteOracion() {
        controladorTTS.siguienteOracion()
    }

    fun anteriorOracion() {
        controladorTTS.anteriorOracion()
    }

    fun saltarAOracion(indice: Int) {
        controladorTTS.saltarAOracion(indice)
    }

    fun aumentarVelocidad() {
        controladorTTS.aumentarVelocidad()
    }

    fun disminuirVelocidad() {
        controladorTTS.disminuirVelocidad()
    }

    fun cambiarVelocidadInicial(nueva: Float) {
        val acotada = nueva.coerceIn(PreferenciasApp.VELOCIDAD_MINIMA, PreferenciasApp.VELOCIDAD_MAXIMA)
        viewModelScope.launch {
            preferencias.guardarVelocidad(acotada)
            controladorTTS.cambiarVelocidad(acotada)
        }
    }

    fun restablecerVelocidadPorDefecto() {
        cambiarVelocidadInicial(PreferenciasApp.VELOCIDAD_POR_DEFECTO)
    }

    fun cambiarHapticoActivo(activo: Boolean) {
        // Efecto inmediato antes de persistir en DataStore
        gestorHaptico.habilitado = activo
        viewModelScope.launch {
            preferencias.guardarHapticoActivo(activo)
        }
    }

    fun cambiarVozNaturalActiva(activa: Boolean) {
        viewModelScope.launch {
            preferencias.guardarVozNaturalActiva(activa)
        }
    }

    fun seleccionarVoz(idVoz: String) {
        viewModelScope.launch {
            preferencias.guardarVozSeleccionada(idVoz)
        }
    }

    fun probarVoz(idVoz: String) {
        controladorTTS.probarVoz(idVoz)
    }

    fun cambiarEscalaTexto(nuevaEscala: Float) {
        viewModelScope.launch {
            preferencias.guardarEscalaTexto(nuevaEscala)
        }
    }

    fun cambiarAltoContrasteActivo(activo: Boolean) {
        viewModelScope.launch {
            preferencias.guardarAltoContraste(activo)
        }
    }

    fun borrarArticulosGuardados() {
        viewModelScope.launch {
            val eliminados = repositorio.eliminarTodosLosArticulos()
            _articuloActivo.value = null
            controladorTTS.limpiarArticulo()
            ServicioLectura.instanciaActiva?.detenerServicioLimpiamente()
            preferencias.limpiarPosicionLectura()
            _mensajeAjustes.value = if (eliminados > 0) {
                "Se eliminaron $eliminados artículos guardados de este dispositivo."
            } else {
                "No había artículos guardados en el dispositivo."
            }
        }
    }

    fun limpiarMensajeAjustes() {
        _mensajeAjustes.value = null
    }

    fun marcarBienvenidaVista() {
        _mostrarBienvenidaManual.value = false
        viewModelScope.launch {
            preferencias.guardarBienvenidaVista(true)
        }
    }

    fun abrirBienvenida() {
        _mostrarBienvenidaManual.value = true
    }

    fun cambiarSeguimientoOcularActivo(activo: Boolean) {
        viewModelScope.launch {
            preferencias.guardarSeguimientoOcularActivo(activo)
            if (activo) {
                val yaVioTutorial = preferencias.flujoTutorialOcularVisto.first()
                if (!yaVioTutorial) {
                    _mostrarTutorialOcular.value = true
                }
            } else {
                _pausadoAutomaticamentePorMirada.value = false
                _mostrarCalibracionOcular.value = false
                coordinadorOcular.establecerCalibracionEnCurso(false)
            }
        }
    }

    fun cambiarTiempoFijacionOcular(ms: Int) {
        viewModelScope.launch {
            preferencias.guardarTiempoFijacionOcular(ms)
        }
    }

    fun cambiarPausaAutomaticaMirada(activa: Boolean) {
        viewModelScope.launch {
            preferencias.guardarPausaAutomaticaMirada(activa)
            if (!activa) {
                _pausadoAutomaticamentePorMirada.value = false
            }
        }
    }

    fun cambiarDobleConfirmacionOcular(activa: Boolean) {
        viewModelScope.launch {
            preferencias.guardarDobleConfirmacionOcular(activa)
        }
    }

    fun cambiarSensibilidadOcular(sensibilidad: Float) {
        viewModelScope.launch {
            preferencias.guardarSensibilidadOcular(sensibilidad)
        }
    }

    fun abrirTutorialOcular() {
        _mostrarTutorialOcular.value = true
    }

    fun cerrarTutorialOcular(iniciarCalibracion: Boolean = false) {
        _mostrarTutorialOcular.value = false
        viewModelScope.launch {
            preferencias.guardarTutorialOcularVisto(true)
        }
        if (iniciarCalibracion) {
            abrirCalibracionOcular()
        }
    }

    fun abrirCalibracionOcular() {
        coordinadorOcular.establecerCalibracionEnCurso(true)
        _mostrarCalibracionOcular.value = true
    }

    fun cerrarCalibracionOcular() {
        _mostrarCalibracionOcular.value = false
        coordinadorOcular.establecerCalibracionEnCurso(false)
    }

    fun guardarCalibracionOcular(calibracion: CalibracionOcular) {
        _mostrarCalibracionOcular.value = false
        coordinadorOcular.establecerCalibracionEnCurso(false)
        viewModelScope.launch {
            preferencias.guardarCalibracionOcular(calibracion)
            _mensajeAjustes.value = "Calibración ocular guardada correctamente."
        }
    }

    fun restablecerCalibracionOcular() {
        viewModelScope.launch {
            preferencias.restablecerCalibracionOcular()
            _mensajeAjustes.value = "Calibración ocular restablecida a valores predeterminados."
        }
    }

    fun abrirAjustesTTS() {
        val contexto = getApplication<Application>()
        val intencion = Intent("com.android.settings.TTS_SETTINGS").apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        try {
            contexto.startActivity(intencion)
        } catch (_: Exception) {
            try {
                contexto.startActivity(Intent(Settings.ACTION_SETTINGS).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                })
            } catch (_: Exception) {
            }
        }
    }
}
