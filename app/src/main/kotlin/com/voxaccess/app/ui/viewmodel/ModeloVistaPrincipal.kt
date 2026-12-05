package com.voxaccess.app.ui.viewmodel

import android.app.Application
import android.content.Intent
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.voxaccess.app.AplicacionVoxAccess
import com.voxaccess.app.audio.ControladorTTS
import com.voxaccess.app.audio.EstadoReproductor
import com.voxaccess.app.audio.InformacionVoz
import com.voxaccess.app.eyetracking.CalibracionOcular
import com.voxaccess.app.eyetracking.CoordinadorSeguimientoOcular
import com.voxaccess.app.preferences.PreferenciasAplicacion
import com.voxaccess.app.service.ServicioLectura
import com.voxaccess.app.ui.components.PantallaVox
import com.voxaccess.core.extractor.ExcepcionExtraccionFallida
import com.voxaccess.core.model.ArticuloWeb
import com.voxaccess.core.repository.EtapaCarga
import com.voxaccess.core.repository.ExcepcionDescargaCancelada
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

// Clasifica los tipos de error mostrados en la pantalla de entrada
enum class TipoErrorEntrada {
    NINGUNO,
    URL_INVALIDA,
    RED_O_SERVIDOR,
    BLOQUEO_O_JAVASCRIPT,
    CANCELADO
}

// Gestiona el estado de interfaz, carga de artículos, lectura y ajustes
class ModeloVistaPrincipal(aplicacion: Application) : AndroidViewModel(aplicacion) {

    // Dependencias compartidas obtenidas de la instancia global de la aplicación
    private val aplicacionVox = aplicacion as AplicacionVoxAccess
    private val repositorio = aplicacionVox.repositorioArticulos
    private val preferencias = aplicacionVox.preferencias
    val gestorHaptico = aplicacionVox.gestorHaptico

    // Controladores activos de voz y seguimiento ocular expuestos a la vista
    val controladorTTS: ControladorTTS = aplicacionVox.controladorTTS
    val coordinadorOcular: CoordinadorSeguimientoOcular = aplicacionVox.coordinadorOcular

    // Corrutina activa de descarga y extracción para permitir cancelación
    private var trabajoCarga: Job? = null

    // Pestaña seleccionada actualmente en la barra de navegación
    private val _pantallaActual = MutableStateFlow(PantallaVox.ENTRADA)
    val pantallaActual: StateFlow<PantallaVox> = _pantallaActual.asStateFlow()

    // Indicador de carga activa durante validación, descarga o extracción
    private val _cargando = MutableStateFlow(false)
    val cargando: StateFlow<Boolean> = _cargando.asStateFlow()

    // Etapa precisa del procesamiento de un enlace web
    private val _etapaCarga = MutableStateFlow<EtapaCarga?>(null)
    val etapaCarga: StateFlow<EtapaCarga?> = _etapaCarga.asStateFlow()

    // Mensaje de estado anunciado por el lector de pantalla
    private val _mensajeEstado = MutableStateFlow("Listo para capturar artículo.")
    val mensajeEstado: StateFlow<String> = _mensajeEstado.asStateFlow()

    // Categoría del último error ocurrido al capturar un enlace
    private val _tipoErrorEntrada = MutableStateFlow(TipoErrorEntrada.NINGUNO)
    val tipoErrorEntrada: StateFlow<TipoErrorEntrada> = _tipoErrorEntrada.asStateFlow()

    // Texto de entrada conservado para edición o reintento tras un error
    private val _textoEntrada = MutableStateFlow("")
    val textoEntrada: StateFlow<String> = _textoEntrada.asStateFlow()

    // Último enlace intentado por el usuario
    private val _ultimoEnlaceIntentado = MutableStateFlow("")
    val ultimoEnlaceIntentado: StateFlow<String> = _ultimoEnlaceIntentado.asStateFlow()

    // Dirección dictada por voz en espera de confirmación antes de cargar
    private val _urlDictadaPendiente = MutableStateFlow<String?>(null)
    val urlDictadaPendiente: StateFlow<String?> = _urlDictadaPendiente.asStateFlow()

    // Artículo actualmente cargado para reproducción
    private val _articuloActivo = MutableStateFlow<ArticuloWeb?>(null)
    val articuloActivo: StateFlow<ArticuloWeb?> = _articuloActivo.asStateFlow()

    // Banderas para abrir diálogos de bienvenida, tutorial y calibración
    private val _mostrarBienvenidaManual = MutableStateFlow(false)
    val mostrarBienvenidaManual: StateFlow<Boolean> = _mostrarBienvenidaManual.asStateFlow()

    private val _mostrarTutorialOcular = MutableStateFlow(false)
    val mostrarTutorialOcular: StateFlow<Boolean> = _mostrarTutorialOcular.asStateFlow()

    private val _mostrarCalibracionOcular = MutableStateFlow(false)
    val mostrarCalibracionOcular: StateFlow<Boolean> = _mostrarCalibracionOcular.asStateFlow()

    // Indica si el audio fue pausado automáticamente al apartar la vista
    private val _pausadoAutomaticamentePorMirada = MutableStateFlow(false)
    val pausadoAutomaticamentePorMirada: StateFlow<Boolean> = _pausadoAutomaticamentePorMirada.asStateFlow()

    // Mensaje informativo temporal mostrado dentro de la pantalla de ajustes
    private val _mensajeAjustes = MutableStateFlow<String?>(null)
    val mensajeAjustes: StateFlow<String?> = _mensajeAjustes.asStateFlow()

    // Estado observable del reproductor de texto a voz
    val estadoReproductor: StateFlow<EstadoReproductor> = controladorTTS.estado

    // Flujos de preferencias persistidas expuestos hacia la interfaz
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

    // Catálogo de voces instaladas disponibles para selección
    val vocesDisponibles: StateFlow<List<InformacionVoz>> = controladorTTS.vocesInfoDisponibles

    // Indica si el motor de voz continúa cargando las voces disponibles
    val cargandoVoces: StateFlow<Boolean> = controladorTTS.ttsInicializadoFlujo
        .map { !it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    // Nombre amigable mostrado actualmente para la voz configurada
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
        // Restaura el último artículo guardado y su índice de oración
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

        // Guarda automáticamente el índice de oración al avanzar o pausar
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

        // Sincroniza el interruptor háptico con el gestor de vibración
        viewModelScope.launch {
            hapticoActivo.collect { activo ->
                gestorHaptico.habilitado = activo
            }
        }

        // Aplica la velocidad inicial guardada cuando el reproductor está detenido
        viewModelScope.launch {
            velocidadInicial.collect { velocidad ->
                if (!controladorTTS.estado.value.reproduciendo) {
                    controladorTTS.cambiarVelocidad(velocidad)
                }
            }
        }

        // Aplica la voz elegida y la preferencia de voz natural al motor
        viewModelScope.launch {
            combine(idVozSeleccionada, vozNaturalActiva) { voz, natural ->
                voz to natural
            }.collect { (voz, natural) ->
                controladorTTS.configurarVozPreferida(voz, natural)
            }
        }

        // Sincroniza los parámetros del seguimiento ocular con el coordinador
        viewModelScope.launch {
            configuracionOcular.collect { configuracion ->
                coordinadorOcular.actualizarConfiguracion(configuracion)
                if (!configuracion.activo || !configuracion.pausaAutomaticaMirada) {
                    _pausadoAutomaticamentePorMirada.value = false
                }
            }
        }

        // Pausa y reanuda la lectura según la atención visual en pantalla
        viewModelScope.launch {
            combine(
                configuracionOcular,
                coordinadorOcular.estadoMirada.map { it.mirandoPantalla }.distinctUntilChanged(),
                coordinadorOcular.calibracionEnCurso
            ) { configuracion, mirandoPantalla, calibrando ->
                Triple(configuracion, mirandoPantalla, calibrando)
            }.collect { (configuracion, mirandoPantalla, calibrando) ->
                if (!configuracion.activo || !configuracion.pausaAutomaticaMirada || calibrando) return@collect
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

    // Cambia la pestaña visible en la navegación principal
    fun navegarA(pantalla: PantallaVox) {
        _pantallaActual.value = pantalla
    }

    // Actualiza el texto escrito por el usuario en el campo de enlace
    fun actualizarTextoEntrada(nuevoTexto: String) {
        _textoEntrada.value = nuevoTexto
    }

    // Limpia un enlace dictado por voz y solicita confirmación antes de cargar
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

    // Inicia la descarga usando la dirección dictada confirmada
    fun confirmarCargaDictado() {
        val url = _urlDictadaPendiente.value ?: _textoEntrada.value
        _urlDictadaPendiente.value = null
        if (url.isNotBlank()) {
            procesarEnlace(url)
        }
    }

    // Descarta el aviso de confirmación de dictado pendiente
    fun descartarConfirmacionDictado() {
        _urlDictadaPendiente.value = null
    }

    // Cancela la descarga en curso y restaura la pantalla de entrada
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

    // Valida, descarga y extrae un enlace web preparándolo para lectura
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

                    _pantallaActual.value = PantallaVox.REPRODUCTOR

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

    // Prepara un artículo reproducible directamente a partir de texto pegado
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

                _pantallaActual.value = PantallaVox.REPRODUCTOR
                if (reproducirDeInmediato) {
                    controladorTTS.reproducir()
                }
            }.onFailure { error ->
                _tipoErrorEntrada.value = TipoErrorEntrada.BLOQUEO_O_JAVASCRIPT
                _mensajeEstado.value = error.message ?: "No se pudo preparar el texto pegado."
            }
        }
    }

    // Clasifica una excepción de carga para mostrar acciones sugeridas acordes
    private fun clasificarErrorEntrada(error: Throwable): TipoErrorEntrada {
        if (error is ExcepcionDescargaCancelada) return TipoErrorEntrada.CANCELADO
        if (error is IllegalArgumentException) return TipoErrorEntrada.URL_INVALIDA
        if (error is ExcepcionExtraccionFallida) return TipoErrorEntrada.BLOQUEO_O_JAVASCRIPT

        val mensaje = error.message.orEmpty().lowercase()
        return when {
            mensaje.contains("robots.txt") ||
                mensaje.contains("restringe") ||
                mensaje.contains("anti-bot") ||
                mensaje.contains("javascript") ||
                mensaje.contains("suscripción") ||
                mensaje.contains("403") ||
                mensaje.contains("401") -> TipoErrorEntrada.BLOQUEO_O_JAVASCRIPT

            mensaje.contains("inválid") ||
                mensaje.contains("esquema") ||
                mensaje.contains("dominio") ||
                mensaje.contains("vacío") ||
                mensaje.contains("privadas") ||
                mensaje.contains("locales") -> TipoErrorEntrada.URL_INVALIDA

            else -> TipoErrorEntrada.RED_O_SERVIDOR
        }
    }

    // Procesa y reproduce de inmediato un enlace compartido desde otra aplicación
    fun procesarEnlaceCompartido(textoCompartido: String) {
        procesarEnlace(textoCompartido, reproducirDeInmediato = true)
    }

    // Alterna reproducción anulando cualquier pausa automática por mirada pendiente
    fun alternarPausa() {
        _pausadoAutomaticamentePorMirada.value = false
        controladorTTS.alternarPausaReanudar()
    }

    // Avanza la lectura a la siguiente oración del artículo
    fun siguienteOracion() {
        controladorTTS.siguienteOracion()
    }

    // Retrocede la lectura a la oración anterior del artículo
    fun anteriorOracion() {
        controladorTTS.anteriorOracion()
    }

    // Salta directamente a la oración correspondiente al índice recibido
    fun saltarAOracion(indice: Int) {
        controladorTTS.saltarAOracion(indice)
    }

    // Aumenta la velocidad de lectura activa del reproductor
    fun aumentarVelocidad() {
        controladorTTS.aumentarVelocidad()
    }

    // Reduce la velocidad de lectura activa del reproductor
    fun disminuirVelocidad() {
        controladorTTS.disminuirVelocidad()
    }

    // Persiste la velocidad inicial preferida y la aplica al reproductor
    fun cambiarVelocidadInicial(nueva: Float) {
        val acotada = nueva.coerceIn(PreferenciasAplicacion.VELOCIDAD_MINIMA, PreferenciasAplicacion.VELOCIDAD_MAXIMA)
        viewModelScope.launch {
            preferencias.guardarVelocidad(acotada)
            controladorTTS.cambiarVelocidad(acotada)
        }
    }

    // Restablece la velocidad inicial al valor recomendado por defecto
    fun restablecerVelocidadPorDefecto() {
        cambiarVelocidadInicial(PreferenciasAplicacion.VELOCIDAD_POR_DEFECTO)
    }

    // Activa o desactiva la vibración háptica con efecto inmediato
    fun cambiarHapticoActivo(activo: Boolean) {
        gestorHaptico.habilitado = activo
        viewModelScope.launch {
            preferencias.guardarHapticoActivo(activo)
        }
    }

    // Guarda la preferencia para priorizar voces naturales de alta calidad
    fun cambiarVozNaturalActiva(activa: Boolean) {
        viewModelScope.launch {
            preferencias.guardarVozNaturalActiva(activa)
        }
    }

    // Persiste la voz elegida por el usuario en las preferencias
    fun seleccionarVoz(idVoz: String) {
        viewModelScope.launch {
            preferencias.guardarVozSeleccionada(idVoz)
        }
    }

    // Reproduce una muestra corta de la voz indicada
    fun probarVoz(idVoz: String) {
        controladorTTS.probarVoz(idVoz)
    }

    // Guarda el nuevo factor de escala tipográfica en preferencias
    fun cambiarEscalaTexto(nuevaEscala: Float) {
        viewModelScope.launch {
            preferencias.guardarEscalaTexto(nuevaEscala)
        }
    }

    // Activa o desactiva el tema de colores de alto contraste
    fun cambiarAltoContrasteActivo(activo: Boolean) {
        viewModelScope.launch {
            preferencias.guardarAltoContraste(activo)
        }
    }

    // Elimina artículos locales, detiene la lectura y limpia la posición guardada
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

    // Borra el mensaje temporal mostrado en la pantalla de ajustes
    fun limpiarMensajeAjustes() {
        _mensajeAjustes.value = null
    }

    // Cierra la guía de bienvenida y persiste que ya fue vista
    fun marcarBienvenidaVista() {
        _mostrarBienvenidaManual.value = false
        viewModelScope.launch {
            preferencias.guardarBienvenidaVista(true)
        }
    }

    // Reabre manualmente el diálogo de bienvenida desde ajustes
    fun abrirBienvenida() {
        _mostrarBienvenidaManual.value = true
    }

    // Activa o desactiva el seguimiento ocular y abre el tutorial inicial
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

    // Guarda el tiempo de fijación ocular en milisegundos
    fun cambiarTiempoFijacionOcular(milisegundos: Int) {
        viewModelScope.launch {
            preferencias.guardarTiempoFijacionOcular(milisegundos)
        }
    }

    // Activa o desactiva la pausa automática al apartar la vista
    fun cambiarPausaAutomaticaMirada(activa: Boolean) {
        viewModelScope.launch {
            preferencias.guardarPausaAutomaticaMirada(activa)
            if (!activa) {
                _pausadoAutomaticamentePorMirada.value = false
            }
        }
    }

    // Activa o desactiva la doble confirmación ocular en acciones delicadas
    fun cambiarDobleConfirmacionOcular(activa: Boolean) {
        viewModelScope.launch {
            preferencias.guardarDobleConfirmacionOcular(activa)
        }
    }

    // Guarda la sensibilidad configurada para el puntero ocular
    fun cambiarSensibilidadOcular(sensibilidad: Float) {
        viewModelScope.launch {
            preferencias.guardarSensibilidadOcular(sensibilidad)
        }
    }

    // Abre el diálogo interactivo de tutorial ocular
    fun abrirTutorialOcular() {
        _mostrarTutorialOcular.value = true
    }

    // Cierra el tutorial ocular y opcionalmente inicia la calibración
    fun cerrarTutorialOcular(iniciarCalibracion: Boolean = false) {
        _mostrarTutorialOcular.value = false
        viewModelScope.launch {
            preferencias.guardarTutorialOcularVisto(true)
        }
        if (iniciarCalibracion) {
            abrirCalibracionOcular()
        }
    }

    // Inicia el modo de calibración ocular suspendiendo selecciones activas
    fun abrirCalibracionOcular() {
        coordinadorOcular.establecerCalibracionEnCurso(true)
        _mostrarCalibracionOcular.value = true
    }

    // Cancela y cierra el diálogo de calibración ocular
    fun cerrarCalibracionOcular() {
        _mostrarCalibracionOcular.value = false
        coordinadorOcular.establecerCalibracionEnCurso(false)
    }

    // Persiste la calibración ocular completada y notifica en ajustes
    fun guardarCalibracionOcular(calibracion: CalibracionOcular) {
        _mostrarCalibracionOcular.value = false
        coordinadorOcular.establecerCalibracionEnCurso(false)
        viewModelScope.launch {
            preferencias.guardarCalibracionOcular(calibracion)
            _mensajeAjustes.value = "Calibración ocular guardada correctamente."
        }
    }

    // Restablece la calibración ocular a los parámetros predeterminados
    fun restablecerCalibracionOcular() {
        viewModelScope.launch {
            preferencias.restablecerCalibracionOcular()
            _mensajeAjustes.value = "Calibración ocular restablecida a valores predeterminados."
        }
    }

    // Abre la pantalla de configuración de texto a voz de Android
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
