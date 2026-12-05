package com.voxaccess.app

import android.app.Application
import com.voxaccess.app.audio.ControladorTTS
import com.voxaccess.app.eyetracking.CoordinadorSeguimientoOcular
import com.voxaccess.app.preferences.PreferenciasAplicacion
import com.voxaccess.app.service.ServicioLectura
import com.voxaccess.app.util.GestorHaptico
import com.voxaccess.core.repository.RepositorioArticulos
import com.voxaccess.core.storage.AlmacenamientoArticulos

// Inicializa y mantiene las dependencias compartidas de VoxAccess
class AplicacionVoxAccess : Application() {

    // Almacenamiento local de artículos procesados en disco
    lateinit var almacenamiento: AlmacenamientoArticulos
        private set

    // Repositorio principal para descarga y extracción de artículos
    lateinit var repositorioArticulos: RepositorioArticulos
        private set

    // Almacén reactivo de preferencias del usuario
    lateinit var preferencias: PreferenciasAplicacion
        private set

    // Controlador de vibraciones accesibles para acciones táctiles y oculares
    lateinit var gestorHaptico: GestorHaptico
        private set

    // Motor principal de lectura de texto a voz
    lateinit var controladorTTS: ControladorTTS
        private set

    // Orquestador local de cámara frontal y selección por mirada
    lateinit var coordinadorOcular: CoordinadorSeguimientoOcular
        private set

    // Configura los servicios compartidos al crearse el proceso de aplicación
    override fun onCreate() {
        super.onCreate()
        instancia = this

        almacenamiento = AlmacenamientoArticulos(filesDir)
        repositorioArticulos = RepositorioArticulos(almacenamiento = almacenamiento)
        preferencias = PreferenciasAplicacion(this)
        gestorHaptico = GestorHaptico(this)
        coordinadorOcular = CoordinadorSeguimientoOcular(
            contexto = this,
            gestorHaptico = gestorHaptico
        )

        controladorTTS = ControladorTTS(
            contexto = this,
            alCambiarEstado = { estado ->
                val titulo = repositorioArticulos.obtenerArticuloActivo()?.titulo ?: "VoxAccess"
                if (estado.reproduciendo) {
                    ServicioLectura.iniciarOActualizar(this, titulo, estado)
                } else {
                    ServicioLectura.instanciaActiva?.sincronizarEstado(titulo, estado)
                }
            }
        )
    }

    companion object {
        // Instancia global de la aplicación para acceso interno
        lateinit var instancia: AplicacionVoxAccess
            private set
    }
}
