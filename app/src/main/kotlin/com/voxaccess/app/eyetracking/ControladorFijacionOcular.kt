package com.voxaccess.app.eyetracking

import java.util.concurrent.ConcurrentHashMap

// Gestiona el registro de blancos oculares, la fijación y doble confirmación
class ControladorFijacionOcular(
    private val alCompletarSeleccion: ((BlancoOcular) -> Unit)? = null,
    private val alSolicitarDobleConfirmacion: ((ConfirmacionPendienteOcular) -> Unit)? = null,
    private val alConfirmarAccionDelicada: ((ConfirmacionPendienteOcular, FuenteConfirmacion) -> Unit)? = null,
    private val alCancelarAccionDelicada: ((ConfirmacionPendienteOcular) -> Unit)? = null
) {

    // Mapa concurrente de todos los controles interactivos registrados actualmente
    private val blancos = ConcurrentHashMap<String, BlancoOcular>()

    // Estado interno del blanco enfocado, tiempos y enfriamiento tras activación
    private var idEnfocado: String? = null
    private var inicioFijacionMs: Long = 0L
    private var ultimaVezEnBlancoMs: Long = 0L
    private var enfriamientoHastaMs: Long = 0L
    private var idEnfriamiento: String? = null
    private var ultimoActivadoId: String? = null

    // Acción delicada en espera de confirmación adicional del usuario
    private var confirmacionPendiente: ConfirmacionPendienteOcular? = null

    // Registra o actualiza un control seleccionable por fijación ocular
    fun registrarBlanco(blanco: BlancoOcular) {
        if (blanco.rectangulo.esValido) {
            blancos[blanco.id] = blanco
        } else {
            blancos.remove(blanco.id)
        }
    }

    // Elimina un control registrado y limpia su enfoque si correspondía
    fun eliminarBlanco(id: String) {
        blancos.remove(id)
        if (idEnfocado == id) {
            idEnfocado = null
            inicioFijacionMs = 0L
        }
    }

    // Borra todos los controles registrados y reinicia el estado de fijación
    fun limpiarTodosLosBlancos() {
        blancos.clear()
        idEnfocado = null
        inicioFijacionMs = 0L
        confirmacionPendiente = null
    }

    // Devuelve la confirmación delicada pendiente si existe
    fun obtenerConfirmacionPendiente(): ConfirmacionPendienteOcular? = confirmacionPendiente

    // Cancela la confirmación pendiente y notifica al observador correspondiente
    fun cancelarConfirmacionPendiente(): Boolean {
        val pendiente = confirmacionPendiente ?: return false
        confirmacionPendiente = null
        idEnfocado = null
        inicioFijacionMs = 0L
        alCancelarAccionDelicada?.invoke(pendiente)
        return true
    }

    // Ejecuta la acción delicada pendiente mediante una señal de confirmación válida
    fun confirmarPendiente(fuente: FuenteConfirmacion, ahoraMs: Long = System.currentTimeMillis()): Boolean {
        val pendiente = confirmacionPendiente ?: return false
        confirmacionPendiente = null
        idEnfocado = null
        inicioFijacionMs = 0L
        enfriamientoHastaMs = ahoraMs + ENFRIAMIENTO_POST_ACTIVACION_MS
        idEnfriamiento = pendiente.idBlanco
        ultimoActivadoId = pendiente.idBlanco
        alConfirmarAccionDelicada?.invoke(pendiente, fuente)
        pendiente.accion()
        return true
    }

    // Confirma una acción pendiente o activa el control enfocado por pulsador
    fun activarPorPulsadorExterno(ahoraMs: Long = System.currentTimeMillis()): Boolean {
        if (confirmacionPendiente != null) {
            return confirmarPendiente(FuenteConfirmacion.PULSADOR_EXTERNO, ahoraMs)
        }
        val objetivoId = idEnfocado ?: return false
        val blanco = blancos[objetivoId]?.takeIf { it.habilitado } ?: return false
        enfriamientoHastaMs = ahoraMs + ENFRIAMIENTO_POST_ACTIVACION_MS
        idEnfriamiento = blanco.id
        ultimoActivadoId = blanco.id
        idEnfocado = null
        inicioFijacionMs = 0L
        alCompletarSeleccion?.invoke(blanco)
        blanco.accion()
        return true
    }

    // Evalúa las coordenadas actuales de mirada y actualiza el progreso de fijación
    fun actualizar(
        xPantallaPx: Float,
        yPantallaPx: Float,
        miradaValida: Boolean,
        progresoParpadeoLargo: Float,
        parpadeoLargoDetectado: Boolean,
        configuracion: ConfiguracionSeguimientoOcular,
        margenToleranciaPx: Float,
        ahoraMs: Long
    ): EstadoFijacionOcular {
        // Gestiona el tiempo restante y disparo de doble confirmación pendiente
        confirmacionPendiente?.let { pendiente ->
            val restante = ConstantesOculares.TIEMPO_LIMITE_DOBLE_CONFIRMACION_MS - (ahoraMs - pendiente.creadaEnMs)
            if (restante <= 0L) {
                cancelarConfirmacionPendiente()
            } else if (parpadeoLargoDetectado) {
                confirmarPendiente(FuenteConfirmacion.PARPADEO_LARGO, ahoraMs)
            } else {
                val actualizada = pendiente.copy(
                    tiempoRestanteMs = restante,
                    progresoParpadeo = progresoParpadeoLargo
                )
                confirmacionPendiente = actualizada
            }
        }

        if (!miradaValida) {
            // Conserva una breve gracia temporal ante parpadeos momentáneos
            if (idEnfocado != null && (ahoraMs - ultimaVezEnBlancoMs) > GRACIA_PERDIDA_BLANCO_MS) {
                idEnfocado = null
                inicioFijacionMs = 0L
            }
            return construirEstado(0f)
        }

        // Selecciona los controles habilitados pertenecientes a la capa activa superior
        val activos = blancos.values.filter { it.habilitado && it.rectangulo.esValido }
        if (activos.isEmpty()) {
            idEnfocado = null
            inicioFijacionMs = 0L
            return construirEstado(0f)
        }

        // Restringe la interacción a la capa de confirmación cuando está abierta
        val capaMinimaPermitida = if (confirmacionPendiente != null) CAPA_CONFIRMACION else 0
        val candidatosPorCapa = activos.filter { it.capa >= capaMinimaPermitida }
        val capaSuperior = candidatosPorCapa.maxOfOrNull { it.capa } ?: return construirEstado(0f)

        // Bloquea controles inferiores cuando existe un modal o diálogo abierto
        val candidatos = if (capaSuperior > 0) {
            candidatosPorCapa.filter { it.capa == capaSuperior }
        } else {
            candidatosPorCapa
        }

        // Evalúa impacto directo o cercanía dentro del margen de tolerancia angular
        val golpeDirecto = candidatos
            .filter { it.rectangulo.contiene(xPantallaPx, yPantallaPx, margenPx = 0f) }
            .minByOrNull { it.rectangulo.ancho * it.rectangulo.alto }

        val blancoDetectado = golpeDirecto ?: candidatos
            .filter { it.rectangulo.contiene(xPantallaPx, yPantallaPx, margenPx = margenToleranciaPx) }
            .minByOrNull { it.rectangulo.distanciaAlBorde(xPantallaPx, yPantallaPx) }

        if (blancoDetectado == null) {
            if (idEnfocado != null && (ahoraMs - ultimaVezEnBlancoMs) <= GRACIA_PERDIDA_BLANCO_MS) {
                // Congela brevemente el progreso ante microdesviaciones o lecturas ruidosas
                val blancoPrevio = candidatos.firstOrNull { it.id == idEnfocado }
                if (blancoPrevio != null) {
                    val duracionMeta = duracionObjetivo(blancoPrevio, configuracion)
                    val progreso = ((ultimaVezEnBlancoMs - inicioFijacionMs).toFloat() / duracionMeta)
                        .coerceIn(0f, 1f)
                    return construirEstado(progreso)
                }
            }
            idEnfocado = null
            inicioFijacionMs = 0L
            return construirEstado(0f)
        }

        // Respeta el enfriamiento tras activar recientemente el mismo control
        if (blancoDetectado.id == idEnfriamiento && ahoraMs < enfriamientoHastaMs) {
            return EstadoFijacionOcular(
                idBlancoEnfocado = blancoDetectado.id,
                etiquetaEnfocada = blancoDetectado.etiqueta,
                progresoFijacion = 0f,
                ultimoBlancoActivadoId = ultimoActivadoId,
                confirmacionPendiente = confirmacionPendiente
            )
        }

        if (blancoDetectado.id != idEnfocado) {
            idEnfocado = blancoDetectado.id
            inicioFijacionMs = ahoraMs
            ultimaVezEnBlancoMs = ahoraMs
            return construirEstado(0f)
        }

        ultimaVezEnBlancoMs = ahoraMs
        val duracionObjetivo = duracionObjetivo(blancoDetectado, configuracion)
        val transcurrido = (ahoraMs - inicioFijacionMs).coerceAtLeast(0L)
        val progreso = (transcurrido.toFloat() / duracionObjetivo).coerceIn(0f, 1f)

        // Ejecuta la acción o solicita doble confirmación al completar la fijación
        if (transcurrido >= duracionObjetivo) {
            ultimoActivadoId = blancoDetectado.id
            if (blancoDetectado.esZonaContinua) {
                // Permite repetición controlada mientras la mirada permanece fija
                enfriamientoHastaMs = ahoraMs + ENFRIAMIENTO_ZONA_CONTINUA_MS
                idEnfriamiento = blancoDetectado.id
                inicioFijacionMs = ahoraMs + ENFRIAMIENTO_ZONA_CONTINUA_MS
            } else {
                enfriamientoHastaMs = ahoraMs + ENFRIAMIENTO_POST_ACTIVACION_MS
                idEnfriamiento = blancoDetectado.id
                idEnfocado = null
                inicioFijacionMs = 0L
            }

            if (blancoDetectado.requiereDobleConfirmacion &&
                configuracion.dobleConfirmacionDelicada &&
                confirmacionPendiente == null
            ) {
                val nuevaConfirmacion = ConfirmacionPendienteOcular(
                    idBlanco = blancoDetectado.id,
                    etiqueta = blancoDetectado.etiqueta,
                    descripcion = blancoDetectado.descripcionConfirmacion.ifBlank {
                        "Confirma para ejecutar: ${blancoDetectado.etiqueta}"
                    },
                    creadaEnMs = ahoraMs,
                    tiempoRestanteMs = ConstantesOculares.TIEMPO_LIMITE_DOBLE_CONFIRMACION_MS,
                    progresoParpadeo = 0f,
                    accion = blancoDetectado.accion
                )
                confirmacionPendiente = nuevaConfirmacion
                alSolicitarDobleConfirmacion?.invoke(nuevaConfirmacion)
            } else {
                alCompletarSeleccion?.invoke(blancoDetectado)
                blancoDetectado.accion()
            }
            return construirEstado(0f)
        }

        return construirEstado(progreso)
    }

    // Determina el tiempo objetivo de fijación para un blanco específico
    private fun duracionObjetivo(
        blanco: BlancoOcular,
        configuracion: ConfiguracionSeguimientoOcular
    ): Long {
        val milisegundos = blanco.tiempoFijacionPersonalizadoMs ?: configuracion.tiempoFijacionMs
        return milisegundos.coerceAtLeast(250).toLong()
    }

    // Construye el estado inmutable actual de fijación y confirmación
    private fun construirEstado(progreso: Float): EstadoFijacionOcular {
        val blanco = idEnfocado?.let { blancos[it] }
        return EstadoFijacionOcular(
            idBlancoEnfocado = blanco?.id,
            etiquetaEnfocada = blanco?.etiqueta,
            progresoFijacion = progreso,
            ultimoBlancoActivadoId = ultimoActivadoId,
            confirmacionPendiente = confirmacionPendiente
        )
    }

    companion object {
        // Niveles de prioridad visual para aislar modales y diálogos
        const val CAPA_PRINCIPAL = 0
        const val CAPA_MODAL = 1
        const val CAPA_DIALOGO = 2
        const val CAPA_CONFIRMACION = 3

        // Tiempos internos de tolerancia y enfriamiento entre activaciones
        private const val GRACIA_PERDIDA_BLANCO_MS = 180L
        private const val ENFRIAMIENTO_POST_ACTIVACION_MS = 650L
        private const val ENFRIAMIENTO_ZONA_CONTINUA_MS = 320L
    }
}
