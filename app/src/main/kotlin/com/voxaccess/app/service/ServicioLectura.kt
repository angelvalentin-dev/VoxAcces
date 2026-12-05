package com.voxaccess.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.MediaStyleNotificationHelper
import com.voxaccess.app.ActividadPrincipal
import com.voxaccess.app.AplicacionVoxAccess
import com.voxaccess.app.audio.EstadoReproductor
import com.voxaccess.app.audio.ReproductorMultimediaTts

// Servicio multimedia en primer plano para lectura en segundo plano
@OptIn(UnstableApi::class)
class ServicioLectura : MediaSessionService() {

    // Sesión multimedia activa y adaptador del reproductor de voz
    private var sesionMultimedia: MediaSession? = null
    private var reproductorTts: ReproductorMultimediaTts? = null

    companion object {
        // Identificadores del canal y la notificación persistente de lectura
        const val CANAL_ID = "voxaccess_lectura_canal"
        const val NOTIFICACION_ID = 1001

        // Acciones de intención atendidas desde los botones de la notificación
        const val ACCION_REPRODUCIR_PAUSAR = "com.voxaccess.app.ACCION_PLAY_PAUSE"
        const val ACCION_SIGUIENTE = "com.voxaccess.app.ACCION_SIGUIENTE"
        const val ACCION_ANTERIOR = "com.voxaccess.app.ACCION_ANTERIOR"
        const val ACCION_DETENER = "com.voxaccess.app.ACCION_DETENER"

        // Referencia a la instancia activa del servicio si está ejecutándose
        var instanciaActiva: ServicioLectura? = null
            private set

        // Inicia el servicio en primer plano o sincroniza su notificación actual
        fun iniciarOActualizar(
            contexto: Context,
            tituloArticulo: String,
            estado: EstadoReproductor
        ) {
            val instancia = instanciaActiva
            if (instancia != null) {
                instancia.sincronizarEstado(tituloArticulo, estado)
                return
            }

            try {
                val intencion = Intent(contexto, ServicioLectura::class.java)
                ContextCompat.startForegroundService(contexto, intencion)
            } catch (_: Exception) {
                // Mantiene la lectura activa si el sistema restringe servicios en primer plano
            }
        }
    }

    // Crea el canal de notificación, el adaptador multimedia y la sesión Media3
    override fun onCreate() {
        super.onCreate()
        instanciaActiva = this
        crearCanalNotificacion()

        val aplicacion = application as AplicacionVoxAccess
        val reproductor = ReproductorMultimediaTts(aplicacion.controladorTTS).also {
            val titulo = aplicacion.repositorioArticulos.obtenerArticuloActivo()?.titulo ?: "VoxAccess"
            it.fijarTituloArticulo(titulo)
        }
        reproductorTts = reproductor

        val intencionAbrir = Intent(this, ActividadPrincipal::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val intencionPendienteAbrir = PendingIntent.getActivity(
            this,
            0,
            intencionAbrir,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        sesionMultimedia = MediaSession.Builder(this, reproductor)
            .setSessionActivity(intencionPendienteAbrir)
            .build()
    }

    // Ejecuta la acción multimedia recibida y actualiza la notificación visible
    override fun onStartCommand(intencion: Intent?, banderas: Int, idInicio: Int): Int {
        super.onStartCommand(intencion, banderas, idInicio)

        val aplicacion = application as AplicacionVoxAccess
        val controlador = aplicacion.controladorTTS

        when (intencion?.action) {
            ACCION_DETENER -> {
                controlador.pausar()
                detenerServicioLimpiamente()
                return START_NOT_STICKY
            }
            ACCION_REPRODUCIR_PAUSAR -> controlador.alternarPausaReanudar()
            ACCION_SIGUIENTE -> controlador.siguienteOracion()
            ACCION_ANTERIOR -> controlador.anteriorOracion()
        }

        val titulo = aplicacion.repositorioArticulos.obtenerArticuloActivo()?.titulo ?: "VoxAccess"
        sincronizarEstado(titulo, controlador.estado.value)

        return START_STICKY
    }

    // Retira la notificación persistente y detiene el servicio de forma segura
    fun detenerServicioLimpiamente() {
        try {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        } catch (_: Exception) {
        }
        try {
            val gestorNotificaciones = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            gestorNotificaciones.cancel(NOTIFICACION_ID)
        } catch (_: Exception) {
        }
        stopSelf()
    }

    // Detiene el servicio al cerrar la tarea si no hay lectura activa
    override fun onTaskRemoved(intencionRaiz: Intent?) {
        val aplicacion = application as AplicacionVoxAccess
        if (!aplicacion.controladorTTS.estado.value.reproduciendo) {
            detenerServicioLimpiamente()
        }
    }

    // Expone la sesión multimedia a clientes del sistema y pantalla bloqueada
    override fun onGetSession(informacionControlador: MediaSession.ControllerInfo): MediaSession? {
        return sesionMultimedia
    }

    // Sincroniza título y estado entre el reproductor Media3 y la notificación
    fun sincronizarEstado(tituloArticulo: String, estado: EstadoReproductor) {
        reproductorTts?.fijarTituloArticulo(tituloArticulo)
        mostrarNotificacion(
            tituloArticulo = tituloArticulo,
            oracionActual = estado.oracionActualTexto,
            reproduciendo = estado.reproduciendo
        )
    }

    // Construye y publica la notificación multimedia con controles de lectura
    fun mostrarNotificacion(tituloArticulo: String, oracionActual: String, reproduciendo: Boolean) {
        val sesion = sesionMultimedia ?: return

        val intencionAbrir = Intent(this, ActividadPrincipal::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val intencionPendienteAbrir = PendingIntent.getActivity(
            this,
            0,
            intencionAbrir,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val accionAnterior = NotificationCompat.Action(
            android.R.drawable.ic_media_previous,
            "Oración anterior",
            crearIntencionPendienteAccion(ACCION_ANTERIOR, 1)
        )
        val accionReproducirPausar = NotificationCompat.Action(
            if (reproduciendo) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
            if (reproduciendo) "Pausar lectura" else "Reanudar lectura",
            crearIntencionPendienteAccion(ACCION_REPRODUCIR_PAUSAR, 2)
        )
        val accionSiguiente = NotificationCompat.Action(
            android.R.drawable.ic_media_next,
            "Oración siguiente",
            crearIntencionPendienteAccion(ACCION_SIGUIENTE, 3)
        )
        val accionDetener = NotificationCompat.Action(
            android.R.drawable.ic_menu_close_clear_cancel,
            "Detener",
            crearIntencionPendienteAccion(ACCION_DETENER, 4)
        )

        val constructorNotificacion = NotificationCompat.Builder(this, CANAL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle(tituloArticulo.ifEmpty { "VoxAccess" })
            .setContentText(oracionActual.ifEmpty { "Lectura activa" })
            .setContentIntent(intencionPendienteAbrir)
            .setOngoing(reproduciendo)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(accionAnterior)
            .addAction(accionReproducirPausar)
            .addAction(accionSiguiente)
            .addAction(accionDetener)
            .setStyle(
                MediaStyleNotificationHelper.MediaStyle(sesion)
                    .setShowActionsInCompactView(0, 1, 2)
            )

        val notificacion: Notification = constructorNotificacion.build()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICACION_ID,
                    notificacion,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                )
            } else {
                startForeground(NOTIFICACION_ID, notificacion)
            }
        } catch (_: Exception) {
            val gestorNotificaciones = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            gestorNotificaciones.notify(NOTIFICACION_ID, notificacion)
        }
    }

    // Crea la intención pendiente asociada a un botón de la notificación
    private fun crearIntencionPendienteAccion(accion: String, codigoSolicitud: Int): PendingIntent {
        val intencion = Intent(this, ServicioLectura::class.java).apply {
            action = accion
        }
        return PendingIntent.getService(
            this,
            codigoSolicitud,
            intencion,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    // Registra el canal de notificaciones requerido a partir de Android 8
    private fun crearCanalNotificacion() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val canal = NotificationChannel(
                CANAL_ID,
                "Reproducción de Artículos",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Controles de lectura accesible en segundo plano y pantalla bloqueada"
            }
            val gestorNotificaciones = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            gestorNotificaciones.createNotificationChannel(canal)
        }
    }

    // Libera la sesión multimedia y limpia las referencias al destruir el servicio
    override fun onDestroy() {
        sesionMultimedia?.run {
            release()
            sesionMultimedia = null
        }
        reproductorTts = null
        instanciaActiva = null
        super.onDestroy()
    }
}
