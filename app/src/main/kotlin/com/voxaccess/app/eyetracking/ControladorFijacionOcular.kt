package com.voxaccess.app.eyetracking

import java.util.concurrent.ConcurrentHashMap

/**
 * Registro central de blancos oculares y máquina de estados para selección por fijación (600–800 ms)
 * con prevención del Toque de Midas (doble confirmación en acciones delicadas).
 */
class ControladorFijacionOcular(
    private val alCompletarSeleccion: ((BlancoOcular) -> Unit)? = null,
    private val alSolicitarDobleConfirmacion: ((ConfirmacionPendienteOcular) -> Unit)? = null,
    private val alConfirmarAccionDelicada: ((ConfirmacionPendienteOcular, FuenteConfirmacion) -> Unit)? = null,
    private val alCancelarAccionDelicada: ((ConfirmacionPendienteOcular) -> Unit)? = null
) {

    private val blancos = ConcurrentHashMap<String, BlancoOcular>()

    private var idEnfocado: String? = null
    private var inicioFijacionMs: Long = 0L
    private var ultimaVezEnBlancoMs: Long = 0L
    private var enfriamientoHastaMs: Long = 0L
    private var idEnfriamiento: String? = null
    private var ultimoActivadoId: String? = null

    private var confirmacionPendiente: ConfirmacionPendienteOcular? = null

    fun registrarBlanco(blanco: BlancoOcular) {
        if (blanco.rectangulo.esValido) {
            blancos[blanco.id] = blanco
        } else {
            blancos.remove(blanco.id)
        }
    }

    fun eliminarBlanco(id: String) {
        blancos.remove(id)
        if (idEnfocado == id) {
            idEnfocado = null
            inicioFijacionMs = 0L
        }
    }

    fun limpiarTodosLosBlancos() {
        blancos.clear()
        idEnfocado = null
        inicioFijacionMs = 0L
        confirmacionPendiente = null
    }

    fun obtenerConfirmacionPendiente(): ConfirmacionPendienteOcular? = confirmacionPendiente

    fun cancelarConfirmacionPendiente(): Boolean {
        val pendiente = confirmacionPendiente ?: return false
        confirmacionPendiente = null
        idEnfocado = null
        inicioFijacionMs = 0L
        alCancelarAccionDelicada?.invoke(pendiente)
        return true
    }

    /**
     * Confirma la acción delicada pendiente mediante parpadeo largo, comando de voz o pulsador externo.
     */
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

    /**
     * Permite que un pulsador externo (Interruptores por Cámara / botón hardware / teclado)
     * confirme una acción delicada pendiente o active de inmediato el control bajo la mirada.
     */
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

    /**
     * Evalúa el punto actual de mirada en píxeles de pantalla y avanza la fijación progresiva.
     */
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
        // 1. Gestionar confirmación doble pendiente (anti-Toque de Midas)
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
            // Conservar breve tolerancia por si el usuario solo está parpadeando
            if (idEnfocado != null && (ahoraMs - ultimaVezEnBlancoMs) > GRACIA_PERDIDA_BLANCO_MS) {
                idEnfocado = null
                inicioFijacionMs = 0L
            }
            return construirEstado(0f)
        }

        // 2. Determinar la capa interactiva superior activa
        val activos = blancos.values.filter { it.habilitado && it.rectangulo.esValido }
        if (activos.isEmpty()) {
            idEnfocado = null
            inicioFijacionMs = 0L
            return construirEstado(0f)
        }

        // Si hay confirmación pendiente, solo se permiten controles de la capa de confirmación (capa >= 3)
        val capaMinimaPermitida = if (confirmacionPendiente != null) CAPA_CONFIRMACION else 0
        val candidatosPorCapa = activos.filter { it.capa >= capaMinimaPermitida }
        val capaSuperior = candidatosPorCapa.maxOfOrNull { it.capa } ?: return construirEstado(0f)

        // Las capas 1+ son modales/diálogos/confirmación que bloquean los controles de capas inferiores.
        // En capa 0, todos los controles de la pantalla principal y barra inferior coexisten.
        val candidatos = if (capaSuperior > 0) {
            candidatosPorCapa.filter { it.capa == capaSuperior }
        } else {
            candidatosPorCapa
        }

        // 3. Hit-testing con tolerancia de error angular (0.5°-1°) y prioridad al blanco más cercano
        val golpeDirecto = candidatos
            .filter { it.rectangulo.contiene(xPantallaPx, yPantallaPx, margenPx = 0f) }
            .minByOrNull { it.rectangulo.ancho * it.rectangulo.alto }

        val blancoDetectado = golpeDirecto ?: candidatos
            .filter { it.rectangulo.contiene(xPantallaPx, yPantallaPx, margenPx = margenToleranciaPx) }
            .minByOrNull { it.rectangulo.distanciaAlBorde(xPantallaPx, yPantallaPx) }

        if (blancoDetectado == null) {
            if (idEnfocado != null && (ahoraMs - ultimaVezEnBlancoMs) <= GRACIA_PERDIDA_BLANCO_MS) {
                // Mantener progreso congelado brevemente ante micro-sacadas o frames ruidosos
                val blancoPrevio = candidatos.firstOrNull { it.id == idEnfocado }
                if (blancoPrevio != null) {
                    val duracionObj = duracionObjetivo(blancoPrevio, configuracion)
                    val progreso = ((ultimaVezEnBlancoMs - inicioFijacionMs).toFloat() / duracionObj)
                        .coerceIn(0f, 1f)
                    return construirEstado(progreso)
                }
            }
            idEnfocado = null
            inicioFijacionMs = 0L
            return construirEstado(0f)
        }

        // 4. Comprobar enfriamiento tras activar el mismo blanco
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

        if (transcurrido >= duracionObjetivo) {
            // Activación alcanzada
            ultimoActivadoId = blancoDetectado.id
            if (blancoDetectado.esZonaContinua) {
                // Permite desplazamiento continuo controlado mientras mantiene la mirada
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

    private fun duracionObjetivo(
        blanco: BlancoOcular,
        configuracion: ConfiguracionSeguimientoOcular
    ): Long {
        val ms = blanco.tiempoFijacionPersonalizadoMs ?: configuracion.tiempoFijacionMs
        return ms.coerceAtLeast(250).toLong()
    }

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
        const val CAPA_PRINCIPAL = 0
        const val CAPA_MODAL = 1
        const val CAPA_DIALOGO = 2
        const val CAPA_CONFIRMACION = 3

        private const val GRACIA_PERDIDA_BLANCO_MS = 180L
        private const val ENFRIAMIENTO_POST_ACTIVACION_MS = 650L
        private const val ENFRIAMIENTO_ZONA_CONTINUA_MS = 320L
    }
}
