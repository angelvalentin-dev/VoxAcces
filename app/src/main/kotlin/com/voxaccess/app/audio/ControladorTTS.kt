package com.voxaccess.app.audio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.voxaccess.core.model.Oracion
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

// Modela el estado observable del reproductor de texto a voz
data class EstadoReproductor(
    val reproduciendo: Boolean = false,
    val pausado: Boolean = false,
    val indiceOracionActual: Int = 0,
    val totalOraciones: Int = 0,
    val oracionActualTexto: String = "",
    val velocidad: Float = 1.5f,
    val idiomaActual: String = "es",
    val vozActualNombre: String = "Predeterminada"
)

// Controla la síntesis de voz, el foco de audio y la cola de oraciones
class ControladorTTS(
    private val contexto: Context,
    private val alCambiarEstado: ((EstadoReproductor) -> Unit)? = null
) : TextToSpeech.OnInitListener {

    companion object {
        // Identificador y frases cortas usados para probar una voz
        private const val ID_MUESTRA_VOZ = "voxaccess_muestra_voz"
        private const val TEXTO_MUESTRA_ES = "Hola, esta es una muestra de voz para leer tus artículos en VoxAccess."
        private const val TEXTO_MUESTRA_EN = "Hello, this is a voice sample for reading your articles in VoxAccess."
    }

    // Referencia al motor de síntesis y banderas de inicialización
    private var motorTts: TextToSpeech? = null
    private var ttsInicializado = false
    private var reproduccionPendienteAlIniciar = false

    // Servicio de audio del sistema y solicitud activa de foco
    private val gestorAudio = contexto.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var solicitudFocoAudio: AudioFocusRequest? = null

    // Estado interno de reproducción, idioma y preferencias de voz
    private var oraciones: List<Oracion> = emptyList()
    private var indiceActual = 0
    private var velocidadActual = 1.5f
    private var idiomaActual = "es"
    private var usarVozNatural = true
    private var nombreVozPreferida: String? = null

    // Índice en memoria para resolver nombres amigables en tiempo constante
    @Volatile
    private var mapaVocesPorId: Map<String, InformacionVoz> = emptyMap()

    // Información de la voz predeterminada detectada en el motor
    @Volatile
    private var vozPredeterminadaInfo: InformacionVoz? = null

    // Flujo observable con el estado actual del reproductor
    private val _estado = MutableStateFlow(EstadoReproductor())
    val estado: StateFlow<EstadoReproductor> = _estado.asStateFlow()

    // Flujo observable que indica si el motor TTS terminó de iniciar
    private val _ttsInicializado = MutableStateFlow(false)
    val ttsInicializadoFlujo: StateFlow<Boolean> = _ttsInicializado.asStateFlow()

    // Flujo con las voces nativas disponibles para el idioma del sistema
    private val _vocesDisponibles = MutableStateFlow<List<Voice>>(emptyList())
    val vocesDisponibles: StateFlow<List<Voice>> = _vocesDisponibles.asStateFlow()

    // Flujo con los metadatos legibles de las voces disponibles
    private val _vocesInfoDisponibles = MutableStateFlow<List<InformacionVoz>>(emptyList())
    val vocesInfoDisponibles: StateFlow<List<InformacionVoz>> = _vocesInfoDisponibles.asStateFlow()

    // Receptor que pausa la lectura al desconectar auriculares
    private val receptorAuriculares = object : BroadcastReceiver() {
        // Pausa la reproducción cuando cambia la salida de audio
        override fun onReceive(contextoReceptor: Context?, intencion: Intent?) {
            if (intencion?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                pausar()
            }
        }
    }

    init {
        // Inicializa el motor TTS y registra el receptor de desconexión de audio
        motorTts = TextToSpeech(contexto.applicationContext, this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            contexto.registerReceiver(
                receptorAuriculares,
                IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
                Context.RECEIVER_NOT_EXPORTED
            )
        } else {
            contexto.registerReceiver(
                receptorAuriculares,
                IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
            )
        }
    }

    // Configura los oyentes y voces al concluir la inicialización del motor
    override fun onInit(estadoInicializacion: Int) {
        if (estadoInicializacion == TextToSpeech.SUCCESS) {
            ttsInicializado = true
            _ttsInicializado.value = true

            motorTts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                // Marca el estado como reproduciendo al comenzar una oración
                override fun onStart(identificadorLocucion: String?) {
                    if (identificadorLocucion == ID_MUESTRA_VOZ) return
                    actualizarEstado(reproduciendo = true, pausado = false)
                }

                // Avanza automáticamente a la siguiente oración al concluir la actual
                override fun onDone(identificadorLocucion: String?) {
                    if (identificadorLocucion == ID_MUESTRA_VOZ) {
                        configurarIdiomaYVoz(idiomaActual)
                        liberarFocoAudio()
                        return
                    }

                    // Ignora avisos atrasados de locuciones ya reemplazadas
                    if (identificadorLocucion != "oracion_$indiceActual") return

                    if (_estado.value.reproduciendo && !_estado.value.pausado) {
                        if (indiceActual + 1 < oraciones.size) {
                            indiceActual++
                            reproducirOracionEnIndice(indiceActual)
                        } else {
                            actualizarEstado(reproduciendo = false, pausado = false)
                            liberarFocoAudio()
                        }
                    }
                }

                // Restaura estado y foco de audio ante fallos de locución
                @Deprecated("Deprecated in Java")
                override fun onError(identificadorLocucion: String?) {
                    if (identificadorLocucion == ID_MUESTRA_VOZ) {
                        configurarIdiomaYVoz(idiomaActual)
                        liberarFocoAudio()
                        return
                    }
                    actualizarEstado(reproduciendo = false, pausado = false)
                    liberarFocoAudio()
                }
            })

            actualizarVocesDisponibles()
            configurarIdiomaYVoz(idiomaActual)

            if (reproduccionPendienteAlIniciar && oraciones.isNotEmpty()) {
                reproduccionPendienteAlIniciar = false
                reproducir()
            }
        }
    }

    // Obtiene la configuración regional principal del dispositivo
    fun obtenerIdiomaSistema(): Locale {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            contexto.resources.configuration.locales.get(0) ?: Locale.getDefault()
        } else {
            @Suppress("DEPRECATION")
            contexto.resources.configuration.locale ?: Locale.getDefault()
        }
    }

    // Consulta y clasifica las voces instaladas compatibles con el idioma del sistema
    fun actualizarVocesDisponibles() {
        if (!ttsInicializado) return
        try {
            val idiomaSistema = obtenerIdiomaSistema()
            val todasLasVoces = motorTts?.voices?.filter { voz ->
                voz.locale.language.equals(idiomaSistema.language, ignoreCase = true)
            } ?: emptyList()

            // Ordena primero voces locales y después voces dependientes de red
            val vocesOrdenadas = todasLasVoces.sortedWith(
                compareBy<Voice> { it.isNetworkConnectionRequired }
                    .thenBy { it.locale.country }
                    .thenBy { it.name }
            )
            _vocesDisponibles.value = vocesOrdenadas

            val vozPredeterminadaSistema = motorTts?.defaultVoice

            val resultado = mutableListOf<InformacionVoz>()
            val mapaNuevo = HashMap<String, InformacionVoz>(vocesOrdenadas.size)
            val porRegion = vocesOrdenadas.groupBy { it.locale.country }

            porRegion.forEach { (_, listaDeRegion) ->
                listaDeRegion.forEachIndexed { indice, voz ->
                    val nombrePais = voz.locale.getDisplayCountry(idiomaSistema)
                        .ifBlank { voz.locale.displayCountry }
                    val nombreIdioma = voz.locale.getDisplayLanguage(idiomaSistema)
                        .ifBlank { voz.locale.displayLanguage }
                        .replaceFirstChar { if (it.isLowerCase()) it.titlecase(idiomaSistema) else it.toString() }

                    val idiomaPais = if (nombrePais.isNotBlank()) {
                        "$nombreIdioma ($nombrePais)"
                    } else {
                        nombreIdioma
                    }

                    val nombreAmigable = "$idiomaPais · Voz ${indice + 1}"
                    val esNatural = voz.quality >= Voice.QUALITY_HIGH
                    val esPredeterminada = (voz.name == vozPredeterminadaSistema?.name)

                    val informacion = InformacionVoz(
                        id = voz.name,
                        nombreAmigable = nombreAmigable,
                        idiomaPais = idiomaPais,
                        esNatural = esNatural,
                        esPredeterminada = esPredeterminada,
                        requiereRed = voz.isNetworkConnectionRequired
                    )
                    resultado.add(informacion)
                    mapaNuevo[voz.name.lowercase()] = informacion
                }
            }

            mapaVocesPorId = mapaNuevo
            vozPredeterminadaInfo = resultado.firstOrNull { it.esPredeterminada } ?: resultado.firstOrNull()
            _vocesInfoDisponibles.value = resultado
        } catch (_: Exception) {
            mapaVocesPorId = emptyMap()
            vozPredeterminadaInfo = null
            _vocesDisponibles.value = emptyList()
            _vocesInfoDisponibles.value = emptyList()
        }
    }

    // Traduce un identificador técnico de voz a un nombre legible
    fun resolverNombreAmigable(idVoz: String?): String {
        if (!ttsInicializado) {
            return "Cargando voz del sistema…"
        }

        if (idVoz.isNullOrBlank() || idVoz.contains("Lucía", ignoreCase = true)) {
            val predeterminada = vozPredeterminadaInfo
            return if (predeterminada != null) {
                "Predeterminada (${predeterminada.nombreAmigable})"
            } else {
                "Predeterminada del sistema"
            }
        }

        // Busca el nombre amigable directamente en el índice de voces
        val encontrada = mapaVocesPorId[idVoz.lowercase()]
        if (encontrada != null) {
            return encontrada.nombreAmigable
        }

        return vozPredeterminadaInfo?.nombreAmigable ?: "Predeterminada del sistema"
    }

    // Reproduce una muestra breve de voz sin alterar el artículo abierto
    fun probarVoz(idVoz: String?) {
        if (!ttsInicializado) return

        // Pausa la lectura en curso preservando la lista y el índice
        if (_estado.value.reproduciendo) {
            pausar()
        }

        if (!solicitarFocoAudio()) return

        try {
            val motor = motorTts ?: return
            val idiomaSistema = obtenerIdiomaSistema()

            if (!idVoz.isNullOrBlank()) {
                val vozObjetivo = motor.voices?.firstOrNull { it.name.equals(idVoz, ignoreCase = true) }
                if (vozObjetivo != null) {
                    motor.voice = vozObjetivo
                }
            } else {
                motor.defaultVoice?.let { motor.voice = it }
            }

            motor.setSpeechRate(velocidadActual)
            val textoMuestra = if (idiomaSistema.language.equals("en", ignoreCase = true)) {
                TEXTO_MUESTRA_EN
            } else {
                TEXTO_MUESTRA_ES
            }
            val parametros = Bundle().apply {
                putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f)
            }
            motor.speak(textoMuestra, TextToSpeech.QUEUE_FLUSH, parametros, ID_MUESTRA_VOZ)
        } catch (_: Exception) {
            liberarFocoAudio()
        }
    }

    // Carga una lista de oraciones preparando idioma, velocidad y posición inicial
    fun cargarOraciones(
        lista: List<Oracion>,
        idioma: String,
        velocidadInicial: Float = 1.5f,
        indiceInicial: Int = 0
    ) {
        // Detiene cualquier síntesis previa antes de reemplazar el contenido
        reproduccionPendienteAlIniciar = false
        motorTts?.stop()
        this.oraciones = lista
        this.idiomaActual = idioma
        this.velocidadActual = velocidadInicial.coerceIn(0.75f, 2.5f)
        this.indiceActual = if (lista.isEmpty()) 0 else indiceInicial.coerceIn(0, lista.lastIndex)

        configurarIdiomaYVoz(idioma)
        actualizarEstado(
            reproduciendo = false,
            pausado = false,
            indiceActual = this.indiceActual,
            totalOraciones = lista.size,
            oracionActualTexto = lista.getOrNull(this.indiceActual)?.textoPlano ?: "",
            velocidad = this.velocidadActual,
            idiomaActual = idioma
        )
    }

    // Detiene la reproducción y borra el artículo cargado en memoria
    fun limpiarArticulo() {
        reproduccionPendienteAlIniciar = false
        motorTts?.stop()
        liberarFocoAudio()
        oraciones = emptyList()
        indiceActual = 0
        actualizarEstado(
            reproduciendo = false,
            pausado = false,
            indiceActual = 0,
            totalOraciones = 0,
            oracionActualTexto = ""
        )
    }

    // Inicia o reanuda la lectura desde la oración actual
    fun reproducir() {
        if (oraciones.isEmpty()) return
        if (!ttsInicializado) {
            reproduccionPendienteAlIniciar = true
            return
        }

        if (!solicitarFocoAudio()) return

        reproducirOracionEnIndice(indiceActual)
    }

    // Pausa la síntesis actual y libera el foco de audio
    fun pausar() {
        reproduccionPendienteAlIniciar = false
        if (!ttsInicializado) return
        motorTts?.stop()
        actualizarEstado(reproduciendo = false, pausado = true)
        liberarFocoAudio()
    }

    // Alterna entre estado pausado y reproducción activa
    fun alternarPausaReanudar() {
        if (_estado.value.reproduciendo) {
            pausar()
        } else {
            reproducir()
        }
    }

    // Avanza a la siguiente oración conservando el estado de reproducción
    fun siguienteOracion() {
        if (indiceActual + 1 < oraciones.size) {
            indiceActual++
            if (_estado.value.reproduciendo) {
                reproducirOracionEnIndice(indiceActual)
            } else {
                actualizarEstado(
                    indiceActual = indiceActual,
                    oracionActualTexto = oraciones[indiceActual].textoPlano
                )
            }
        }
    }

    // Retrocede a la oración anterior conservando el estado de reproducción
    fun anteriorOracion() {
        if (indiceActual > 0) {
            indiceActual--
            if (_estado.value.reproduciendo) {
                reproducirOracionEnIndice(indiceActual)
            } else {
                actualizarEstado(
                    indiceActual = indiceActual,
                    oracionActualTexto = oraciones[indiceActual].textoPlano
                )
            }
        }
    }

    // Salta directamente a la oración indicada e inicia su lectura
    fun saltarAOracion(indice: Int) {
        if (indice in oraciones.indices) {
            indiceActual = indice
            if (!solicitarFocoAudio()) {
                actualizarEstado(
                    indiceActual = indiceActual,
                    oracionActualTexto = oraciones[indiceActual].textoPlano
                )
                return
            }
            reproducirOracionEnIndice(indiceActual)
        }
    }

    // Ajusta la velocidad de lectura dentro del rango permitido
    fun cambiarVelocidad(nuevaVelocidad: Float) {
        velocidadActual = nuevaVelocidad.coerceIn(0.75f, 2.5f)
        motorTts?.setSpeechRate(velocidadActual)
        actualizarEstado(velocidad = velocidadActual)
        if (_estado.value.reproduciendo) {
            reproducirOracionEnIndice(indiceActual)
        }
    }

    // Incrementa la velocidad de lectura en 0.25x hasta el límite superior
    fun aumentarVelocidad() {
        cambiarVelocidad((velocidadActual + 0.25f).coerceAtMost(2.5f))
    }

    // Reduce la velocidad de lectura en 0.25x hasta el límite inferior
    fun disminuirVelocidad() {
        cambiarVelocidad((velocidadActual - 0.25f).coerceAtLeast(0.75f))
    }

    // Guarda la preferencia de voz seleccionada y la aplica al motor
    fun configurarVozPreferida(nombreVoz: String?, usarNatural: Boolean) {
        val limpia = nombreVoz?.takeIf { it.isNotBlank() && !it.contains("Lucía", ignoreCase = true) }
        val idiomaSistema = obtenerIdiomaSistema().language

        this.nombreVozPreferida = if (limpia != null) {
            val vozValida = motorTts?.voices?.firstOrNull {
                it.name.equals(limpia, ignoreCase = true) &&
                    it.locale.language.equals(idiomaSistema, ignoreCase = true)
            }
            vozValida?.name ?: if (motorTts == null) limpia else null
        } else null

        this.usarVozNatural = usarNatural
        configurarIdiomaYVoz(idiomaActual)
    }

    // Devuelve la lista vigente de voces nativas disponibles
    fun obtenerVocesDisponibles(): List<Voice> {
        return _vocesDisponibles.value
    }

    // Envía la oración seleccionada al motor TTS y actualiza el estado
    private fun reproducirOracionEnIndice(indice: Int) {
        val oracion = oraciones.getOrNull(indice) ?: return

        motorTts?.stop()
        motorTts?.setSpeechRate(velocidadActual)

        val parametros = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f)
        }

        val identificadorLocucion = "oracion_$indice"
        motorTts?.speak(oracion.textoPlano, TextToSpeech.QUEUE_FLUSH, parametros, identificadorLocucion)

        actualizarEstado(
            reproduciendo = true,
            pausado = false,
            indiceActual = indice,
            oracionActualTexto = oracion.textoPlano
        )
    }

    // Selecciona idioma y mejor voz compatible según preferencia y calidad
    private fun configurarIdiomaYVoz(codigoIdioma: String) {
        if (!ttsInicializado) return

        val idiomaSistema = obtenerIdiomaSistema()
        val configuracionRegional = if (codigoIdioma.startsWith("en", ignoreCase = true)) {
            Locale.ENGLISH
        } else if (codigoIdioma.startsWith("es", ignoreCase = true)) {
            if (idiomaSistema.language.equals("es", ignoreCase = true)) {
                idiomaSistema
            } else {
                Locale("es", "MX")
            }
        } else {
            Locale(codigoIdioma)
        }

        motorTts?.language = configuracionRegional

        try {
            val voces = motorTts?.voices ?: return

            // Prioriza la voz elegida por el usuario si coincide el idioma
            val vozSeleccionada = if (!nombreVozPreferida.isNullOrBlank()) {
                voces.firstOrNull {
                    it.locale.language.equals(configuracionRegional.language, ignoreCase = true) &&
                        it.name.equals(nombreVozPreferida, ignoreCase = true)
                }
            } else null

            // Usa la voz predeterminada del motor si coincide con el idioma del sistema
            val vozPredeterminadaSistema = if (configuracionRegional.language.equals(idiomaSistema.language, ignoreCase = true)) {
                motorTts?.defaultVoice?.takeIf {
                    it.locale.language.equals(configuracionRegional.language, ignoreCase = true)
                }
            } else null

            // Respaldo con voz natural de alta calidad o primera voz del idioma
            val vozFinal = vozSeleccionada ?: vozPredeterminadaSistema ?: voces.firstOrNull { voz ->
                voz.locale.language.equals(configuracionRegional.language, ignoreCase = true) &&
                    (!usarVozNatural || voz.quality >= Voice.QUALITY_HIGH)
            } ?: voces.firstOrNull { voz ->
                voz.locale.language.equals(configuracionRegional.language, ignoreCase = true)
            }

            if (vozFinal != null) {
                motorTts?.voice = vozFinal
                val nombreAmigable = resolverNombreAmigable(vozFinal.name)
                actualizarEstado(vozActualNombre = nombreAmigable)
            }
        } catch (_: Exception) {
            // Omite selección manual en motores TTS sin catálogo de voces
        }
    }

    // Solicita el foco de audio del sistema para lectura de voz
    private fun solicitarFocoAudio(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val solicitud = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .build()
                )
                .setOnAudioFocusChangeListener { cambioFoco ->
                    when (cambioFoco) {
                        AudioManager.AUDIOFOCUS_LOSS,
                        AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
                        AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> pausar()
                    }
                }
                .build()
            solicitudFocoAudio = solicitud
            gestorAudio.requestAudioFocus(solicitud) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        } else {
            @Suppress("DEPRECATION")
            gestorAudio.requestAudioFocus(
                { cambioFoco ->
                    if (cambioFoco == AudioManager.AUDIOFOCUS_LOSS ||
                        cambioFoco == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT ||
                        cambioFoco == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK
                    ) {
                        pausar()
                    }
                },
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN
            ) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        }
    }

    // Libera el foco de audio previamente concedido al reproductor
    private fun liberarFocoAudio() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            solicitudFocoAudio?.let {
                gestorAudio.abandonAudioFocusRequest(it)
                solicitudFocoAudio = null
            }
        } else {
            @Suppress("DEPRECATION")
            gestorAudio.abandonAudioFocus(null)
        }
    }

    // Publica un nuevo estado del reproductor y notifica al observador externo
    private fun actualizarEstado(
        reproduciendo: Boolean = _estado.value.reproduciendo,
        pausado: Boolean = _estado.value.pausado,
        indiceActual: Int = this.indiceActual,
        totalOraciones: Int = this.oraciones.size,
        oracionActualTexto: String = this.oraciones.getOrNull(indiceActual)?.textoPlano ?: "",
        velocidad: Float = this.velocidadActual,
        idiomaActual: String = this.idiomaActual,
        vozActualNombre: String = _estado.value.vozActualNombre
    ) {
        val nuevo = EstadoReproductor(
            reproduciendo = reproduciendo,
            pausado = pausado,
            indiceOracionActual = indiceActual,
            totalOraciones = totalOraciones,
            oracionActualTexto = oracionActualTexto,
            velocidad = velocidad,
            idiomaActual = idiomaActual,
            vozActualNombre = vozActualNombre
        )
        _estado.value = nuevo
        alCambiarEstado?.invoke(nuevo)
    }

    // Desregistra receptores, libera foco de audio y apaga el motor TTS
    fun liberar() {
        try {
            contexto.unregisterReceiver(receptorAuriculares)
        } catch (_: Exception) {
        }
        liberarFocoAudio()
        motorTts?.stop()
        motorTts?.shutdown()
        motorTts = null
    }
}
