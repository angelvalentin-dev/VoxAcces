package com.voxaccess.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.voxaccess.app.audio.InformacionVoz
import com.voxaccess.app.eyetracking.ConfiguracionSeguimientoOcular
import com.voxaccess.app.eyetracking.ConstantesOculares
import com.voxaccess.app.eyetracking.ControladorFijacionOcular
import com.voxaccess.app.preferences.PreferenciasAplicacion
import com.voxaccess.app.ui.components.EncabezadoVox
import com.voxaccess.app.ui.eyetracking.CapaCursorOcular
import com.voxaccess.app.ui.eyetracking.ControlesDesplazamientoOcular
import com.voxaccess.app.ui.eyetracking.LocalContextoOcular
import com.voxaccess.app.ui.eyetracking.blancoOcular
import com.voxaccess.app.ui.theme.*
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

// Pantalla de configuración de voz, velocidad, accesibilidad visual y ocular
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PantallaAjustes(
    velocidadInicial: Float,
    hapticoActivo: Boolean,
    vozNaturalActiva: Boolean,
    escalaTexto: Float,
    altoContrasteActivo: Boolean,
    configuracionOcular: ConfiguracionSeguimientoOcular,
    nombreVozSeleccionada: String,
    idVozSeleccionada: String,
    vocesDisponibles: List<InformacionVoz>,
    cargandoVoces: Boolean,
    mensajeAjustes: String?,
    alCambiarVelocidadInicial: (Float) -> Unit,
    alRestablecerVelocidad: () -> Unit,
    alCambiarHapticoActivo: (Boolean) -> Unit,
    alCambiarVozNaturalActiva: (Boolean) -> Unit,
    alCambiarEscalaTexto: (Float) -> Unit,
    alCambiarAltoContrasteActivo: (Boolean) -> Unit,
    alCambiarSeguimientoOcularActivo: (Boolean) -> Unit,
    alCambiarTiempoFijacionOcular: (Int) -> Unit,
    alCambiarPausaAutomaticaMirada: (Boolean) -> Unit,
    alCambiarDobleConfirmacionOcular: (Boolean) -> Unit,
    alCambiarSensibilidadOcular: (Float) -> Unit,
    alAbrirCalibracionOcular: () -> Unit,
    alRestablecerCalibracionOcular: () -> Unit,
    alAbrirTutorialOcular: () -> Unit,
    alSeleccionarVoz: (String) -> Unit,
    alProbarVoz: (String) -> Unit,
    alBorrarArticulosGuardados: () -> Unit,
    alAbrirBienvenida: () -> Unit,
    alAbrirAjustesTTS: () -> Unit,
    alVibrarToque: () -> Unit,
    modificador: Modifier = Modifier
) {
    val colores = TemaVox.colores
    val escala = TemaVox.escalaTexto
    val ocularActivo = LocalContextoOcular.current?.activo == true
    val estadoDesplazamiento = rememberScrollState()
    val alcanceCorrutina = rememberCoroutineScope()
    var mostrarSelectorVoces by remember { mutableStateOf(false) }
    var mostrarConfirmacionBorrar by remember { mutableStateOf(false) }

    Column(
        modifier = modificador
            .fillMaxSize()
            .background(colores.fondo)
    ) {
        EncabezadoVox(subtitulo = "Ajustes")

        // Controles oculares para desplazarse por toda la lista de ajustes
        if (ocularActivo) {
            ControlesDesplazamientoOcular(
                prefijoId = "ajustes_scroll",
                puedeSubir = estadoDesplazamiento.value > 0,
                puedeBajar = estadoDesplazamiento.value < estadoDesplazamiento.maxValue,
                alSubir = {
                    alcanceCorrutina.launch {
                        estadoDesplazamiento.animateScrollTo((estadoDesplazamiento.value - 320).coerceAtLeast(0))
                    }
                },
                alBajar = {
                    alcanceCorrutina.launch {
                        estadoDesplazamiento.animateScrollTo((estadoDesplazamiento.value + 320).coerceAtMost(estadoDesplazamiento.maxValue))
                    }
                }
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(estadoDesplazamiento)
                .padding(horizontal = 24.dp, vertical = 8.dp)
        ) {
            Text(
                text = "Voz y accesibilidad",
                color = colores.textoPrincipal,
                fontSize = 30.sp.escalar(escala),
                lineHeight = 36.sp.escalar(escala),
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .padding(vertical = 12.dp)
                    .semantics { heading() }
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Sección de selección de voz del motor de síntesis
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Voz de lectura",
                    color = colores.textoPrincipal,
                    fontSize = 24.sp.escalar(escala),
                    lineHeight = 30.sp.escalar(escala),
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(8.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(colores.superficie)
                        .then(
                            if (colores.esAltoContraste) {
                                Modifier.border(1.5.dp, colores.bordeSuperficie, RoundedCornerShape(14.dp))
                            } else {
                                Modifier
                            }
                        )
                        .blancoOcular(
                            id = "ajustes_selector_voz",
                            etiqueta = "Cambiar voz de lectura",
                            radioEsquina = 14.dp,
                            alActivar = {
                                alVibrarToque()
                                mostrarSelectorVoces = true
                            }
                        )
                        .clickable(role = Role.Button, onClickLabel = "Cambiar voz de lectura") {
                            alVibrarToque()
                            mostrarSelectorVoces = true
                        }
                        .semantics(mergeDescendants = true) {
                            contentDescription = "Voz actual: $nombreVozSeleccionada. Toca para cambiar de voz."
                        }
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Text(
                        text = nombreVozSeleccionada,
                        color = colores.textoPrincipal,
                        fontSize = 20.sp.escalar(escala),
                        lineHeight = 26.sp.escalar(escala),
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Toca para elegir o escuchar una muestra",
                        color = colores.textoSecundario,
                        fontSize = 14.sp.escalar(escala),
                        lineHeight = 20.sp.escalar(escala)
                    )
                }
            }

            SeparadorAjustes(colores)

            // Interruptor independiente para priorizar voces de alta calidad
            FilaInterruptorAjuste(
                idOcular = "ajustes_voz_natural",
                titulo = "Priorizar voz natural",
                estadoTexto = if (vozNaturalActiva) "Activada" else "Desactivada",
                activo = vozNaturalActiva,
                colores = colores,
                escala = escala,
                alCambiar = { nuevoEstado ->
                    alVibrarToque()
                    alCambiarVozNaturalActiva(nuevoEstado)
                }
            )

            SeparadorAjustes(colores)

            // Control de velocidad inicial con restablecimiento rápido a 1.5x
            val enMinimoVelocidad = velocidadInicial <= PreferenciasAplicacion.VELOCIDAD_MINIMA + 0.001f
            val enMaximoVelocidad = velocidadInicial >= PreferenciasAplicacion.VELOCIDAD_MAXIMA - 0.001f
            val esVelocidadPorDefecto = abs(velocidadInicial - PreferenciasAplicacion.VELOCIDAD_POR_DEFECTO) < 0.01f

            ControlIncrementoAccesible(
                prefijoIdOcular = "ajustes_velocidad",
                titulo = "Velocidad inicial",
                valorMostrado = String.format("%.2fx", velocidadInicial).replace(".00x", ".0x"),
                descripcionValor = "Velocidad inicial actual: ${String.format("%.2f", velocidadInicial)} por",
                descripcionDisminuir = "Disminuir velocidad inicial",
                descripcionAumentar = "Aumentar velocidad inicial",
                habilitadoDisminuir = !enMinimoVelocidad,
                habilitadoAumentar = !enMaximoVelocidad,
                colores = colores,
                escala = escala,
                alDisminuir = {
                    alVibrarToque()
                    val nuevaVelocidad = (velocidadInicial - 0.25f).coerceAtLeast(PreferenciasAplicacion.VELOCIDAD_MINIMA)
                    alCambiarVelocidadInicial(nuevaVelocidad)
                },
                alAumentar = {
                    alVibrarToque()
                    val nuevaVelocidad = (velocidadInicial + 0.25f).coerceAtMost(PreferenciasAplicacion.VELOCIDAD_MAXIMA)
                    alCambiarVelocidadInicial(nuevaVelocidad)
                }
            )

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedButton(
                onClick = {
                    alVibrarToque()
                    alRestablecerVelocidad()
                },
                enabled = !esVelocidadPorDefecto,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .blancoOcular(
                        id = "ajustes_restablecer_velocidad",
                        etiqueta = "Restablecer velocidad a 1.5x",
                        habilitado = !esVelocidadPorDefecto,
                        radioEsquina = 12.dp,
                        alActivar = {
                            alVibrarToque()
                            alRestablecerVelocidad()
                        }
                    )
                    .semantics {
                        contentDescription = "Restablecer velocidad inicial a 1.5 por"
                    }
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = null,
                    tint = if (esVelocidadPorDefecto) colores.textoSecundario else colores.primario,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Restablecer a 1.5x",
                    color = if (esVelocidadPorDefecto) colores.textoSecundario else colores.textoPrincipal,
                    fontSize = 16.sp.escalar(escala),
                    lineHeight = 22.sp.escalar(escala),
                    fontWeight = FontWeight.Bold
                )
            }

            SeparadorAjustes(colores)

            // Interruptor de confirmación háptica con efecto inmediato
            FilaInterruptorAjuste(
                idOcular = "ajustes_haptico",
                titulo = "Confirmación háptica",
                estadoTexto = if (hapticoActivo) "Activada" else "Desactivada",
                activo = hapticoActivo,
                colores = colores,
                escala = escala,
                alCambiar = { activo ->
                    alCambiarHapticoActivo(activo)
                    if (activo) {
                        alVibrarToque()
                    }
                }
            )

            SeparadorAjustes(colores)

            // Control del tamaño tipográfico de la interfaz
            val escalaActualNormalizada = normalizarEscalaTexto(escalaTexto)
            val porcentajeTexto = formatearPorcentajeTexto(escalaActualNormalizada)
            val porcentajeNumero = (escalaActualNormalizada * 100f).roundToInt()
            ControlIncrementoAccesible(
                prefijoIdOcular = "ajustes_tamano_texto",
                titulo = "Tamaño de textos",
                valorMostrado = porcentajeTexto,
                descripcionValor = "Tamaño de textos actual: $porcentajeNumero por ciento",
                descripcionDisminuir = "Disminuir tamaño de textos",
                descripcionAumentar = "Aumentar tamaño de textos",
                habilitadoDisminuir = escalaActualNormalizada > ESCALA_TEXTO_MINIMA + 0.001f,
                habilitadoAumentar = escalaActualNormalizada < ESCALA_TEXTO_MAXIMA - 0.001f,
                colores = colores,
                escala = escala,
                alDisminuir = {
                    alVibrarToque()
                    val nuevaEscala = normalizarEscalaTexto(escalaTexto - PASO_ESCALA_TEXTO)
                    alCambiarEscalaTexto(nuevaEscala)
                },
                alAumentar = {
                    alVibrarToque()
                    val nuevaEscala = normalizarEscalaTexto(escalaTexto + PASO_ESCALA_TEXTO)
                    alCambiarEscalaTexto(nuevaEscala)
                }
            )

            SeparadorAjustes(colores)

            // Interruptor del modo visual de alto contraste
            FilaInterruptorAjuste(
                idOcular = "ajustes_alto_contraste",
                titulo = "Colores de alto contraste",
                estadoTexto = if (altoContrasteActivo) "Activados" else "Desactivados",
                activo = altoContrasteActivo,
                colores = colores,
                escala = escala,
                alCambiar = { activo ->
                    alVibrarToque()
                    alCambiarAltoContrasteActivo(activo)
                }
            )

            SeparadorAjustes(colores)

            // Sección de configuración y calibración del seguimiento ocular local
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Visibility,
                        contentDescription = null,
                        tint = colores.primario,
                        modifier = Modifier.size(28.dp)
                    )
                    Text(
                        text = "Seguimiento ocular",
                        color = colores.textoPrincipal,
                        fontSize = 26.sp.escalar(escala),
                        lineHeight = 32.sp.escalar(escala),
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics { heading() }
                    )
                }

                Text(
                    text = "Controla toda la aplicación con la mirada usando la cámara frontal. Procesamiento 100% local con MediaPipe Face Landmarker y compatible con Interruptores por Cámara, sin enviar video ni datos externos.",
                    color = colores.textoSecundario,
                    fontSize = 15.sp.escalar(escala),
                    lineHeight = 22.sp.escalar(escala)
                )

                FilaInterruptorAjuste(
                    idOcular = "ajustes_ocular_activar",
                    titulo = "Activar control por mirada",
                    estadoTexto = if (configuracionOcular.activo) "Activado (local)" else "Desactivado",
                    activo = configuracionOcular.activo,
                    colores = colores,
                    escala = escala,
                    alCambiar = { nuevoEstado ->
                        alVibrarToque()
                        alCambiarSeguimientoOcularActivo(nuevoEstado)
                    }
                )

                // Control del tiempo de fijación ocular en milisegundos
                val tiempoMs = configuracionOcular.tiempoFijacionMs
                ControlIncrementoAccesible(
                    prefijoIdOcular = "ajustes_ocular_fijacion",
                    titulo = "Tiempo de fijación",
                    valorMostrado = "$tiempoMs ms",
                    descripcionValor = "Tiempo de fijación actual: $tiempoMs milisegundos",
                    descripcionDisminuir = "Disminuir tiempo de fijación",
                    descripcionAumentar = "Aumentar tiempo de fijación",
                    habilitadoDisminuir = tiempoMs > ConstantesOculares.TIEMPO_FIJACION_MINIMO_MS,
                    habilitadoAumentar = tiempoMs < ConstantesOculares.TIEMPO_FIJACION_MAXIMO_MS,
                    colores = colores,
                    escala = escala,
                    alDisminuir = {
                        alVibrarToque()
                        alCambiarTiempoFijacionOcular(tiempoMs - ConstantesOculares.PASO_TIEMPO_FIJACION_MS)
                    },
                    alAumentar = {
                        alVibrarToque()
                        alCambiarTiempoFijacionOcular(tiempoMs + ConstantesOculares.PASO_TIEMPO_FIJACION_MS)
                    }
                )

                // Interruptor de pausa y reanudación automática por mirada
                FilaInterruptorAjuste(
                    idOcular = "ajustes_ocular_pausa_mirada",
                    titulo = "Pausar al apartar la vista",
                    estadoTexto = if (configuracionOcular.pausaAutomaticaMirada) {
                        "Activada (reanuda al volver a mirar)"
                    } else {
                        "Desactivada"
                    },
                    activo = configuracionOcular.pausaAutomaticaMirada,
                    colores = colores,
                    escala = escala,
                    alCambiar = { activa ->
                        alVibrarToque()
                        alCambiarPausaAutomaticaMirada(activa)
                    }
                )

                // Interruptor de doble confirmación en acciones delicadas
                FilaInterruptorAjuste(
                    idOcular = "ajustes_ocular_doble_confirmacion",
                    titulo = "Doble confirmación delicada",
                    estadoTexto = if (configuracionOcular.dobleConfirmacionDelicada) {
                        "Activada (parpadeo largo, voz o pulsador)"
                    } else {
                        "Desactivada"
                    },
                    activo = configuracionOcular.dobleConfirmacionDelicada,
                    colores = colores,
                    escala = escala,
                    alCambiar = { activa ->
                        alVibrarToque()
                        alCambiarDobleConfirmacionOcular(activa)
                    }
                )

                // Control de sensibilidad del puntero ocular
                val sensibilidadPorcentaje = (configuracionOcular.sensibilidad * 100f).roundToInt()
                ControlIncrementoAccesible(
                    prefijoIdOcular = "ajustes_ocular_sensibilidad",
                    titulo = "Sensibilidad de mirada",
                    valorMostrado = "$sensibilidadPorcentaje%",
                    descripcionValor = "Sensibilidad de mirada actual: $sensibilidadPorcentaje por ciento",
                    descripcionDisminuir = "Disminuir sensibilidad de mirada",
                    descripcionAumentar = "Aumentar sensibilidad de mirada",
                    habilitadoDisminuir = configuracionOcular.sensibilidad > ConstantesOculares.SENSIBILIDAD_MINIMA + 0.01f,
                    habilitadoAumentar = configuracionOcular.sensibilidad < ConstantesOculares.SENSIBILIDAD_MAXIMA - 0.01f,
                    colores = colores,
                    escala = escala,
                    alDisminuir = {
                        alVibrarToque()
                        alCambiarSensibilidadOcular(configuracionOcular.sensibilidad - ConstantesOculares.PASO_SENSIBILIDAD)
                    },
                    alAumentar = {
                        alVibrarToque()
                        alCambiarSensibilidadOcular(configuracionOcular.sensibilidad + ConstantesOculares.PASO_SENSIBILIDAD)
                    }
                )

                Button(
                    onClick = {
                        alVibrarToque()
                        alAbrirCalibracionOcular()
                    },
                    enabled = configuracionOcular.activo,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colores.secundario,
                        contentColor = colores.textoSobreAcento
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .blancoOcular(
                            id = "ajustes_ocular_calibrar",
                            etiqueta = "Calibrar seguimiento ocular",
                            habilitado = configuracionOcular.activo,
                            radioEsquina = 12.dp,
                            alActivar = {
                                alVibrarToque()
                                alAbrirCalibracionOcular()
                            }
                        )
                ) {
                    Icon(
                        imageVector = Icons.Default.CenterFocusStrong,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (configuracionOcular.calibracion.calibrado) {
                            "Recalibrar mirada (5 puntos · Calibrado)"
                        } else {
                            "Calibrar mirada (5 puntos)"
                        },
                        fontSize = 16.sp.escalar(escala),
                        lineHeight = 22.sp.escalar(escala),
                        fontWeight = FontWeight.Bold
                    )
                }

                if (configuracionOcular.calibracion.calibrado) {
                    OutlinedButton(
                        onClick = {
                            alVibrarToque()
                            alRestablecerCalibracionOcular()
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .blancoOcular(
                                id = "ajustes_ocular_restablecer_cal",
                                etiqueta = "Restablecer calibración ocular",
                                radioEsquina = 12.dp,
                                alActivar = {
                                    alVibrarToque()
                                    alRestablecerCalibracionOcular()
                                }
                            )
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = null,
                            tint = colores.primario,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Restablecer calibración",
                            color = colores.textoPrincipal,
                            fontSize = 15.5.sp.escalar(escala),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                OutlinedButton(
                    onClick = {
                        alVibrarToque()
                        alAbrirTutorialOcular()
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .blancoOcular(
                            id = "ajustes_ocular_tutorial",
                            etiqueta = "Ver tutorial de seguimiento ocular",
                            radioEsquina = 12.dp,
                            alActivar = {
                                alVibrarToque()
                                alAbrirTutorialOcular()
                            }
                        )
                ) {
                    Icon(
                        imageVector = Icons.Default.School,
                        contentDescription = null,
                        tint = colores.primario,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Ver tutorial de seguimiento ocular",
                        color = colores.textoPrincipal,
                        fontSize = 16.sp.escalar(escala),
                        lineHeight = 22.sp.escalar(escala),
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            SeparadorAjustes(colores)

            // Sección de privacidad y borrado de artículos locales
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Privacidad y datos locales",
                    color = colores.textoPrincipal,
                    fontSize = 24.sp.escalar(escala),
                    lineHeight = 30.sp.escalar(escala),
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { heading() }
                )

                Text(
                    text = "VoxAccess extrae y lee los artículos directamente en tu dispositivo. No envía tu historial de lectura, preferencias ni artículos guardados a servidores de terceros.",
                    color = colores.textoSecundario,
                    fontSize = 15.sp.escalar(escala),
                    lineHeight = 22.sp.escalar(escala)
                )

                if (!mensajeAjustes.isNullOrBlank()) {
                    Text(
                        text = mensajeAjustes,
                        color = colores.secundario,
                        fontSize = 15.sp.escalar(escala),
                        lineHeight = 21.sp.escalar(escala),
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                    )
                }

                OutlinedButton(
                    onClick = {
                        alVibrarToque()
                        mostrarConfirmacionBorrar = true
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .blancoOcular(
                            id = "ajustes_borrar_articulos",
                            etiqueta = "Borrar artículos guardados",
                            requiereDobleConfirmacion = true,
                            descripcionConfirmacion = "Se eliminarán todos los artículos guardados localmente y tu posición de lectura actual.",
                            radioEsquina = 12.dp,
                            alActivar = {
                                alVibrarToque()
                                alBorrarArticulosGuardados()
                            }
                        )
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = null,
                        tint = colores.primario,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Borrar artículos guardados",
                        color = colores.textoPrincipal,
                        fontSize = 16.sp.escalar(escala),
                        lineHeight = 22.sp.escalar(escala),
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            SeparadorAjustes(colores)

            // Acceso para volver a abrir la guía de bienvenida
            OutlinedButton(
                onClick = {
                    alVibrarToque()
                    alAbrirBienvenida()
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .blancoOcular(
                        id = "ajustes_ver_bienvenida",
                        etiqueta = "Ver guía de bienvenida",
                        radioEsquina = 12.dp,
                        alActivar = {
                            alVibrarToque()
                            alAbrirBienvenida()
                        }
                    )
            ) {
                Icon(
                    imageVector = Icons.Default.HelpOutline,
                    contentDescription = null,
                    tint = colores.primario,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Ver guía de bienvenida",
                    color = colores.textoPrincipal,
                    fontSize = 16.sp.escalar(escala),
                    lineHeight = 22.sp.escalar(escala),
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    // Diálogo de confirmación antes de eliminar artículos locales
    if (mostrarConfirmacionBorrar) {
        Dialog(
            onDismissRequest = { mostrarConfirmacionBorrar = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp)
                        .then(
                            if (colores.esAltoContraste) {
                                Modifier.border(2.dp, colores.bordeSuperficie, RoundedCornerShape(24.dp))
                            } else {
                                Modifier
                            }
                        ),
                    shape = RoundedCornerShape(24.dp),
                    color = colores.superficie,
                    contentColor = colores.textoPrincipal
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Text(
                            text = "¿Borrar artículos guardados?",
                            fontSize = 20.sp.escalar(escala),
                            lineHeight = 26.sp.escalar(escala),
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.semantics { heading() }
                        )
                        Text(
                            text = "Se eliminarán todos los artículos guardados localmente y la posición de lectura actual. Esta acción no se puede deshacer.",
                            fontSize = 15.sp.escalar(escala),
                            lineHeight = 22.sp.escalar(escala),
                            color = colores.textoSecundario
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    alVibrarToque()
                                    mostrarConfirmacionBorrar = false
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 52.dp)
                                    .blancoOcular(
                                        id = "dialog_borrar_cancelar",
                                        etiqueta = "Cancelar borrado",
                                        capa = ControladorFijacionOcular.CAPA_DIALOGO,
                                        radioEsquina = 12.dp,
                                        alActivar = {
                                            alVibrarToque()
                                            mostrarConfirmacionBorrar = false
                                        }
                                    )
                            ) {
                                Text("Cancelar", color = colores.textoPrincipal, fontSize = 15.sp.escalar(escala), fontWeight = FontWeight.Bold)
                            }
                            Button(
                                onClick = {
                                    alVibrarToque()
                                    mostrarConfirmacionBorrar = false
                                    alBorrarArticulosGuardados()
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colores.primario,
                                    contentColor = colores.textoSobreAcento
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 52.dp)
                                    .blancoOcular(
                                        id = "dialog_borrar_confirmar",
                                        etiqueta = "Borrar todo",
                                        capa = ControladorFijacionOcular.CAPA_DIALOGO,
                                        requiereDobleConfirmacion = true,
                                        descripcionConfirmacion = "Se eliminarán definitivamente los artículos guardados.",
                                        radioEsquina = 12.dp,
                                        alActivar = {
                                            alVibrarToque()
                                            mostrarConfirmacionBorrar = false
                                            alBorrarArticulosGuardados()
                                        }
                                    )
                            ) {
                                Text("Borrar todo", fontSize = 15.sp.escalar(escala), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                CapaCursorOcular()
            }
        }
    }

    // Hoja inferior para elegir o probar voces instaladas del sistema
    if (mostrarSelectorVoces) {
        val estadoListaVoces = rememberLazyListState()
        val alcanceListaVoces = rememberCoroutineScope()
        ModalBottomSheet(
            onDismissRequest = { mostrarSelectorVoces = false },
            containerColor = colores.superficie,
            contentColor = colores.textoPrincipal
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 16.dp)
                        .then(
                            if (colores.esAltoContraste) {
                                Modifier
                                    .border(1.5.dp, colores.bordeSuperficie, RoundedCornerShape(20.dp))
                                    .padding(16.dp)
                            } else {
                                Modifier
                            }
                        )
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Seleccionar voz del sistema",
                            fontSize = 20.sp.escalar(escala),
                            lineHeight = 26.sp.escalar(escala),
                            fontWeight = FontWeight.Bold,
                            color = colores.textoPrincipal,
                            modifier = Modifier
                                .weight(1f)
                                .semantics { heading() }
                        )
                        if (ocularActivo) {
                            OutlinedButton(
                                onClick = {
                                    alVibrarToque()
                                    mostrarSelectorVoces = false
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .blancoOcular(
                                        id = "modal_voces_cerrar",
                                        etiqueta = "Cerrar selector de voces",
                                        capa = ControladorFijacionOcular.CAPA_MODAL,
                                        radioEsquina = 12.dp,
                                        alActivar = {
                                            alVibrarToque()
                                            mostrarSelectorVoces = false
                                        }
                                    )
                            ) {
                                Icon(Icons.Default.Close, contentDescription = null, tint = colores.textoPrincipal)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Cerrar", color = colores.textoPrincipal, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Puedes escuchar una muestra corta antes de elegir una voz sin perder tu artículo abierto.",
                        fontSize = 14.sp.escalar(escala),
                        lineHeight = 20.sp.escalar(escala),
                        color = colores.textoSecundario
                    )

                    if (ocularActivo && !cargandoVoces) {
                        Spacer(modifier = Modifier.height(8.dp))
                        ControlesDesplazamientoOcular(
                            prefijoId = "modal_voces_scroll",
                            capa = ControladorFijacionOcular.CAPA_MODAL,
                            puedeSubir = estadoListaVoces.canScrollBackward,
                            puedeBajar = estadoListaVoces.canScrollForward,
                            alSubir = {
                                alcanceListaVoces.launch {
                                    val destino = (estadoListaVoces.firstVisibleItemIndex - 2).coerceAtLeast(0)
                                    estadoListaVoces.animateScrollToItem(destino)
                                }
                            },
                            alBajar = {
                                alcanceListaVoces.launch {
                                    val indiceMaximo = vocesDisponibles.size.coerceAtLeast(0)
                                    val destino = (estadoListaVoces.firstVisibleItemIndex + 2).coerceAtMost(indiceMaximo)
                                    estadoListaVoces.animateScrollToItem(destino)
                                }
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    if (cargandoVoces) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(
                                color = colores.primario,
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(modifier = Modifier.width(16.dp))
                            Text(
                                text = "Consultando voces instaladas…",
                                color = colores.textoSecundario,
                                fontSize = 16.sp.escalar(escala)
                            )
                        }
                    } else {
                        LazyColumn(
                            state = estadoListaVoces,
                            modifier = Modifier.fillMaxHeight(0.6f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Opción inicial fija para usar la voz predeterminada
                            item(key = "voz_predeterminada_sistema") {
                                val predeterminadaActiva = idVozSeleccionada.isBlank()
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (predeterminadaActiva) colores.primario else colores.varianteSuperficie)
                                        .then(
                                            if (!predeterminadaActiva && colores.esAltoContraste) {
                                                Modifier.border(1.dp, colores.bordeSuperficie, RoundedCornerShape(10.dp))
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .heightIn(min = 56.dp)
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .blancoOcular(
                                                id = "modal_voz_predeterminada",
                                                etiqueta = "Voz predeterminada del sistema",
                                                capa = ControladorFijacionOcular.CAPA_MODAL,
                                                radioEsquina = 10.dp,
                                                alActivar = {
                                                    alVibrarToque()
                                                    alSeleccionarVoz("")
                                                    mostrarSelectorVoces = false
                                                }
                                            )
                                            .clickable(role = Role.RadioButton) {
                                                alVibrarToque()
                                                alSeleccionarVoz("")
                                                mostrarSelectorVoces = false
                                            }
                                            .semantics(mergeDescendants = true) {
                                                selected = predeterminadaActiva
                                                contentDescription = "Usar voz predeterminada del sistema" +
                                                    if (predeterminadaActiva) ", seleccionada" else ""
                                            }
                                            .padding(end = 8.dp)
                                    ) {
                                        Text(
                                            text = "Usar voz predeterminada del sistema",
                                            color = if (predeterminadaActiva) colores.textoSobreAcento else colores.textoPrincipal,
                                            fontSize = 16.sp.escalar(escala),
                                            lineHeight = 22.sp.escalar(escala),
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Selección automática según los ajustes de Android",
                                            color = if (predeterminadaActiva) colores.textoSobreAcento.copy(alpha = 0.85f) else colores.textoSecundario,
                                            fontSize = 13.sp.escalar(escala),
                                            lineHeight = 18.sp.escalar(escala)
                                        )
                                    }

                                    IconButton(
                                        onClick = {
                                            alVibrarToque()
                                            alProbarVoz("")
                                        },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .blancoOcular(
                                                id = "modal_voz_predeterminada_probar",
                                                etiqueta = "Probar voz predeterminada",
                                                capa = ControladorFijacionOcular.CAPA_MODAL,
                                                radioEsquina = 12.dp,
                                                alActivar = {
                                                    alVibrarToque()
                                                    alProbarVoz("")
                                                }
                                            )
                                            .semantics {
                                                contentDescription = "Escuchar muestra de la voz predeterminada del sistema"
                                            }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.PlayArrow,
                                            contentDescription = null,
                                            tint = if (predeterminadaActiva) colores.textoSobreAcento else colores.primario
                                        )
                                    }
                                }
                            }

                            if (vocesDisponibles.isEmpty()) {
                                item(key = "sin_voces_extras") {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 12.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Text(
                                            text = "No se detectaron voces adicionales instaladas para este idioma. Puedes descargar voces desde los ajustes de síntesis de voz de Android.",
                                            color = colores.textoSecundario,
                                            fontSize = 14.sp.escalar(escala),
                                            lineHeight = 20.sp.escalar(escala)
                                        )
                                        Button(
                                            onClick = {
                                                alVibrarToque()
                                                alAbrirAjustesTTS()
                                            },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = colores.primario,
                                                contentColor = colores.textoSobreAcento
                                            ),
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 52.dp)
                                                .blancoOcular(
                                                    id = "modal_voces_abrir_tts",
                                                    etiqueta = "Abrir ajustes de texto a voz",
                                                    capa = ControladorFijacionOcular.CAPA_MODAL,
                                                    radioEsquina = 12.dp,
                                                    alActivar = {
                                                        alVibrarToque()
                                                        alAbrirAjustesTTS()
                                                    }
                                                )
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Settings,
                                                contentDescription = null,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = "Abrir ajustes de texto a voz",
                                                fontSize = 16.sp.escalar(escala),
                                                lineHeight = 22.sp.escalar(escala),
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            } else {
                                items(vocesDisponibles, key = { it.id }) { voz ->
                                    val esSeleccionada = voz.id.equals(idVozSeleccionada, ignoreCase = true)
                                    val tipoRedTexto = if (voz.requiereRed) "De red" else "Local"

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (esSeleccionada) colores.primario else colores.varianteSuperficie)
                                            .then(
                                                if (!esSeleccionada && colores.esAltoContraste) {
                                                    Modifier.border(1.dp, colores.bordeSuperficie, RoundedCornerShape(10.dp))
                                                } else {
                                                    Modifier
                                                }
                                            )
                                            .heightIn(min = 56.dp)
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .blancoOcular(
                                                    id = "modal_voz_${voz.id}",
                                                    etiqueta = voz.nombreAmigable,
                                                    capa = ControladorFijacionOcular.CAPA_MODAL,
                                                    radioEsquina = 10.dp,
                                                    alActivar = {
                                                        alVibrarToque()
                                                        alSeleccionarVoz(voz.id)
                                                        mostrarSelectorVoces = false
                                                    }
                                                )
                                                .clickable(role = Role.RadioButton) {
                                                    alVibrarToque()
                                                    alSeleccionarVoz(voz.id)
                                                    mostrarSelectorVoces = false
                                                }
                                                .semantics(mergeDescendants = true) {
                                                    selected = esSeleccionada
                                                    contentDescription = buildString {
                                                        append(voz.nombreAmigable)
                                                        append(", voz ")
                                                        append(tipoRedTexto.lowercase())
                                                        if (voz.esNatural) append(", alta calidad")
                                                        if (voz.esPredeterminada) append(", predeterminada del sistema")
                                                        if (esSeleccionada) append(", seleccionada")
                                                    }
                                                }
                                                .padding(end = 8.dp)
                                        ) {
                                            Text(
                                                text = voz.nombreAmigable,
                                                color = if (esSeleccionada) colores.textoSobreAcento else colores.textoPrincipal,
                                                fontSize = 16.sp.escalar(escala),
                                                lineHeight = 22.sp.escalar(escala),
                                                fontWeight = if (esSeleccionada) FontWeight.Bold else FontWeight.Normal
                                            )
                                            Spacer(modifier = Modifier.height(4.dp))
                                            val etiquetas = buildString {
                                                append(tipoRedTexto)
                                                if (voz.esNatural) append(" · Natural")
                                                if (voz.esPredeterminada) append(" · Predeterminada")
                                            }
                                            Text(
                                                text = etiquetas,
                                                color = if (esSeleccionada) colores.textoSobreAcento.copy(alpha = 0.85f) else colores.textoSecundario,
                                                fontSize = 13.sp.escalar(escala),
                                                lineHeight = 18.sp.escalar(escala)
                                            )
                                        }

                                        // Botón para escuchar una muestra corta de esta voz
                                        IconButton(
                                            onClick = {
                                                alVibrarToque()
                                                alProbarVoz(voz.id)
                                            },
                                            modifier = Modifier
                                                .size(48.dp)
                                                .blancoOcular(
                                                    id = "modal_voz_probar_${voz.id}",
                                                    etiqueta = "Probar ${voz.nombreAmigable}",
                                                    capa = ControladorFijacionOcular.CAPA_MODAL,
                                                    radioEsquina = 12.dp,
                                                    alActivar = {
                                                        alVibrarToque()
                                                        alProbarVoz(voz.id)
                                                    }
                                                )
                                                .semantics {
                                                    contentDescription = "Escuchar muestra de ${voz.nombreAmigable}"
                                                }
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.PlayArrow,
                                                contentDescription = null,
                                                tint = if (esSeleccionada) colores.textoSobreAcento else colores.primario
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                CapaCursorOcular(modificador = Modifier.matchParentSize())
            }
        }
    }
}

// Dibuja una línea divisoria espaciada entre secciones de ajustes
@Composable
private fun SeparadorAjustes(colores: PaletaColoresVox) {
    Spacer(modifier = Modifier.height(24.dp))
    HorizontalDivider(color = colores.divisor, thickness = 1.dp)
    Spacer(modifier = Modifier.height(24.dp))
}

// Configura los colores accesibles del interruptor según el tema activo
@Composable
private fun coloresInterruptor(colores: PaletaColoresVox): SwitchColors {
    return SwitchDefaults.colors(
        checkedThumbColor = colores.textoSobreAcento,
        checkedTrackColor = colores.secundario,
        uncheckedThumbColor = if (colores.esAltoContraste) colores.textoPrincipal else colores.textoSecundario,
        uncheckedTrackColor = colores.varianteSuperficie,
        uncheckedBorderColor = if (colores.esAltoContraste) colores.bordeSuperficie else Color.Transparent
    )
}

// Renderiza una fila de ajuste booleano con etiqueta, estado e interruptor
@Composable
private fun FilaInterruptorAjuste(
    idOcular: String,
    titulo: String,
    estadoTexto: String,
    activo: Boolean,
    colores: PaletaColoresVox,
    escala: Float,
    alCambiar: (Boolean) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .blancoOcular(
                id = idOcular,
                etiqueta = titulo,
                radioEsquina = 12.dp,
                alActivar = { alCambiar(!activo) }
            )
            .padding(vertical = 4.dp)
    ) {
        Text(
            text = titulo,
            color = colores.textoPrincipal,
            fontSize = 24.sp.escalar(escala),
            lineHeight = 30.sp.escalar(escala),
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = estadoTexto,
                color = colores.textoPrincipal,
                fontSize = 20.sp.escalar(escala),
                lineHeight = 26.sp.escalar(escala),
                fontWeight = FontWeight.Normal,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp)
            )

            Switch(
                checked = activo,
                onCheckedChange = alCambiar,
                colors = coloresInterruptor(colores),
                modifier = Modifier.semantics {
                    contentDescription = titulo
                    stateDescription = estadoTexto
                }
            )
        }
    }
}

// Renderiza un control numérico accesible con botones grandes de incremento
@Composable
private fun ControlIncrementoAccesible(
    prefijoIdOcular: String,
    titulo: String,
    valorMostrado: String,
    descripcionValor: String,
    descripcionDisminuir: String,
    descripcionAumentar: String,
    habilitadoDisminuir: Boolean = true,
    habilitadoAumentar: Boolean = true,
    colores: PaletaColoresVox,
    escala: Float,
    alDisminuir: () -> Unit,
    alAumentar: () -> Unit
) {
    // Acota la escala numérica para evitar solapamientos en pantallas angostas
    val escalaIndicador = escala.coerceAtMost(1.3f)

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = titulo,
            color = colores.textoPrincipal,
            fontSize = 24.sp.escalar(escala),
            lineHeight = 30.sp.escalar(escala),
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(if (habilitadoDisminuir) colores.primario else colores.varianteSuperficie)
                    .then(
                        if (!habilitadoDisminuir && colores.esAltoContraste) {
                            Modifier.border(1.dp, colores.bordeSuperficie, RoundedCornerShape(18.dp))
                        } else {
                            Modifier
                        }
                    )
                    .blancoOcular(
                        id = "${prefijoIdOcular}_menos",
                        etiqueta = descripcionDisminuir,
                        habilitado = habilitadoDisminuir,
                        radioEsquina = 18.dp,
                        alActivar = alDisminuir
                    )
                    .clickable(enabled = habilitadoDisminuir, role = Role.Button, onClick = alDisminuir)
                    .semantics { contentDescription = descripcionDisminuir },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Remove,
                    contentDescription = null,
                    tint = if (habilitadoDisminuir) colores.textoSobreAcento else colores.textoSecundario,
                    modifier = Modifier.size(34.dp)
                )
            }

            Text(
                text = valorMostrado,
                color = colores.textoPrincipal,
                fontSize = 30.sp.escalar(escalaIndicador),
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp)
                    .semantics { contentDescription = descripcionValor }
            )

            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(if (habilitadoAumentar) colores.primario else colores.varianteSuperficie)
                    .then(
                        if (!habilitadoAumentar && colores.esAltoContraste) {
                            Modifier.border(1.dp, colores.bordeSuperficie, RoundedCornerShape(18.dp))
                        } else {
                            Modifier
                        }
                    )
                    .blancoOcular(
                        id = "${prefijoIdOcular}_mas",
                        etiqueta = descripcionAumentar,
                        habilitado = habilitadoAumentar,
                        radioEsquina = 18.dp,
                        alActivar = alAumentar
                    )
                    .clickable(enabled = habilitadoAumentar, role = Role.Button, onClick = alAumentar)
                    .semantics { contentDescription = descripcionAumentar },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = null,
                    tint = if (habilitadoAumentar) colores.textoSobreAcento else colores.textoSecundario,
                    modifier = Modifier.size(34.dp)
                )
            }
        }
    }
}
