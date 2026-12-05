package com.voxaccess.app.ui.eyetracking

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.voxaccess.app.eyetracking.ControladorFijacionOcular
import com.voxaccess.app.ui.theme.TemaVox
import com.voxaccess.app.ui.theme.escalar

// Modela cada paso explicativo del tutorial de seguimiento ocular
private data class PasoTutorialOcular(
    val titulo: String,
    val descripcion: String,
    val consejo: String,
    val icono: ImageVector
)

// Contenido secuencial de los cinco pasos del tutorial ocular
private val PASOS_TUTORIAL_OCULAR = listOf(
    PasoTutorialOcular(
        titulo = "1. Posición y privacidad local",
        descripcion = "Coloca el teléfono frente a ti a unos 30–50 cm con buena luz frontal. Todo el análisis ocular corre 100% en tu dispositivo con MediaPipe Face Landmarker: nunca se graba ni se envía video.",
        consejo = "Mantén tu rostro centrado frente a la cámara frontal.",
        icono = Icons.Default.Lock
    ),
    PasoTutorialOcular(
        titulo = "2. Mira para seleccionar (fijación)",
        descripcion = "Al mover la mirada verás un puntero con anillo de progreso. Mantén la vista fija sobre cualquier botón durante 0.6 a 0.8 segundos hasta llenar el anillo para activarlo sin tocar la pantalla.",
        consejo = "Prueba ahora fijando tu mirada en el botón de práctica de abajo.",
        icono = Icons.Default.Visibility
    ),
    PasoTutorialOcular(
        titulo = "3. Lectura sin manos en el Reproductor",
        descripcion = "En el Reproductor puedes mirar los costados izquierdo o derecho del texto para retroceder o avanzar de oración. Además, si apartas la vista de la pantalla, el audio se pausa solo y se reanuda al regresar la mirada.",
        consejo = "El centro del texto no se activa por mirada para que puedas leer con calma.",
        icono = Icons.Default.PlayArrow
    ),
    PasoTutorialOcular(
        titulo = "4. Doble confirmación (Anti-Toque de Midas)",
        descripcion = "Para evitar disparos accidentales, acciones delicadas como borrar artículos guardados o cargar un enlace nuevo piden una segunda señal: haz un parpadeo largo (~0.5 s), di «Confirmar» o pulsa tu interruptor externo.",
        consejo = "Prueba hacer un parpadeo largo ahora y observa la barra de abajo.",
        icono = Icons.Default.Shield
    ),
    PasoTutorialOcular(
        titulo = "5. Control total y calibración rápida",
        descripcion = "Todas las pantallas, pestañas, listas y ajustes funcionan con la mirada. En listas largas verás botones grandes «Subir» y «Bajar» para desplazarte sin manos. Te recomendamos hacer la calibración rápida de 5 segundos.",
        consejo = "Puedes volver a abrir esta guía o recalibrar desde Ajustes cuando quieras.",
        icono = Icons.Default.CenterFocusStrong
    )
)

// Muestra la guía interactiva paso a paso del seguimiento ocular
@Composable
fun DialogoTutorialOcular(
    tiempoFijacionMs: Int,
    contadorParpadeoLargo: Int,
    alFinalizar: () -> Unit,
    alIniciarCalibracion: () -> Unit,
    alVibrarToque: () -> Unit
) {
    val colores = TemaVox.colores
    val escala = TemaVox.escalaTexto
    val contextoOcular = LocalContextoOcular.current

    var pasoActual by remember { mutableIntStateOf(0) }
    var practicaFijacionCompletada by remember { mutableStateOf(false) }
    var parpadeoBaseEnPaso4 by remember { mutableIntStateOf(contadorParpadeoLargo) }
    var practicaParpadeoCompletada by remember { mutableStateOf(false) }

    // Registra el contador base al llegar al paso de práctica de parpadeo
    LaunchedEffect(pasoActual) {
        if (pasoActual == 3) {
            parpadeoBaseEnPaso4 = contadorParpadeoLargo
        }
    }

    // Marca completada la práctica al detectar un nuevo parpadeo largo
    LaunchedEffect(contadorParpadeoLargo, pasoActual) {
        if (pasoActual == 3 && contadorParpadeoLargo > parpadeoBaseEnPaso4) {
            practicaParpadeoCompletada = true
            alVibrarToque()
        }
    }

    val paso = PASOS_TUTORIAL_OCULAR[pasoActual]
    val rostroDetectado = contextoOcular?.estadoMirada?.rostroDetectado == true
    val progresoParpadeo = contextoOcular?.estadoMirada?.progresoParpadeoLargo ?: 0f

    Dialog(
        onDismissRequest = alFinalizar,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Surface(
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 22.dp)
                    .then(
                        if (colores.esAltoContraste) {
                            Modifier.border(2.dp, colores.bordeSuperficie, RoundedCornerShape(24.dp))
                        } else {
                            Modifier.border(1.5.dp, colores.primario.copy(alpha = 0.5f), RoundedCornerShape(24.dp))
                        }
                    ),
                shape = RoundedCornerShape(24.dp),
                color = colores.superficie,
                contentColor = colores.textoPrincipal
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Encabezado del tutorial y botón para omitir
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Tutorial de seguimiento ocular",
                            color = colores.primario,
                            fontSize = 17.sp.escalar(escala),
                            lineHeight = 23.sp.escalar(escala),
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .weight(1f)
                                .semantics { heading() }
                        )
                        TextButton(
                            onClick = {
                                alVibrarToque()
                                alFinalizar()
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .blancoOcular(
                                    id = "tutorial_ocular_omitir",
                                    etiqueta = "Omitir tutorial",
                                    capa = ControladorFijacionOcular.CAPA_DIALOGO,
                                    radioEsquina = 12.dp,
                                    alActivar = {
                                        alVibrarToque()
                                        alFinalizar()
                                    }
                                )
                        ) {
                            Text(
                                text = "Omitir",
                                color = colores.textoPrincipal,
                                fontSize = 15.sp.escalar(escala),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    // Barra segmentada de avance entre pasos del tutorial
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PASOS_TUTORIAL_OCULAR.indices.forEach { indice ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(
                                        when {
                                            indice == pasoActual -> colores.primario
                                            indice < pasoActual -> colores.secundario
                                            else -> colores.varianteSuperficie
                                        }
                                    )
                            )
                        }
                    }

                    Text(
                        text = "Paso ${pasoActual + 1} de ${PASOS_TUTORIAL_OCULAR.size}",
                        color = colores.textoSecundario,
                        fontSize = 13.5.sp.escalar(escala)
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(colores.primario.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = paso.icono,
                                contentDescription = null,
                                tint = colores.primario,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        Text(
                            text = paso.titulo,
                            color = colores.textoPrincipal,
                            fontSize = 20.sp.escalar(escala),
                            lineHeight = 26.sp.escalar(escala),
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Text(
                        text = paso.descripcion,
                        color = colores.textoPrincipal,
                        fontSize = 15.5.sp.escalar(escala),
                        lineHeight = 23.sp.escalar(escala)
                    )

                    // Muestra el bloque interactivo correspondiente al paso activo
                    when (pasoActual) {
                        0 -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(colores.varianteSuperficie)
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(if (rostroDetectado) colores.secundario else colores.primario)
                                )
                                Text(
                                    text = if (rostroDetectado) {
                                        "¡Rostro detectado! Estás en una buena posición."
                                    } else {
                                        "Buscando tu rostro con la cámara frontal…"
                                    },
                                    color = colores.textoPrincipal,
                                    fontSize = 14.5.sp.escalar(escala),
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        1 -> {
                            // Práctica en vivo de selección mediante fijación ocular
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 78.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(
                                        if (practicaFijacionCompletada) colores.secundario else colores.varianteSuperficie
                                    )
                                    .border(
                                        width = 1.5.dp,
                                        color = if (practicaFijacionCompletada) colores.secundario else colores.primario,
                                        shape = RoundedCornerShape(16.dp)
                                    )
                                    .blancoOcular(
                                        id = "tutorial_ocular_practica_fijacion",
                                        etiqueta = "Botón de práctica",
                                        capa = ControladorFijacionOcular.CAPA_DIALOGO,
                                        radioEsquina = 16.dp,
                                        alActivar = {
                                            alVibrarToque()
                                            practicaFijacionCompletada = true
                                        }
                                    )
                                    .clickable(role = Role.Button) {
                                        alVibrarToque()
                                        practicaFijacionCompletada = true
                                    }
                                    .padding(16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = if (practicaFijacionCompletada) Icons.Default.CheckCircle else Icons.Default.TouchApp,
                                        contentDescription = null,
                                        tint = if (practicaFijacionCompletada) colores.textoSobreAcento else colores.primario,
                                        modifier = Modifier.size(28.dp)
                                    )
                                    Text(
                                        text = if (practicaFijacionCompletada) {
                                            "¡Excelente! Selección por fijación lograda"
                                        } else {
                                            "Mírame durante ${tiempoFijacionMs} ms para probar"
                                        },
                                        color = if (practicaFijacionCompletada) colores.textoSobreAcento else colores.textoPrincipal,
                                        fontSize = 16.sp.escalar(escala),
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }

                        3 -> {
                            // Práctica en vivo del gesto de parpadeo largo
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(colores.varianteSuperficie)
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = if (practicaParpadeoCompletada) Icons.Default.CheckCircle else Icons.Default.VisibilityOff,
                                        contentDescription = null,
                                        tint = if (practicaParpadeoCompletada) colores.secundario else colores.primario,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Text(
                                        text = if (practicaParpadeoCompletada) {
                                            "¡Parpadeo largo detectado correctamente!"
                                        } else {
                                            "Cierra ambos ojos ~0.5 s para probarlo"
                                        },
                                        color = colores.textoPrincipal,
                                        fontSize = 14.5.sp.escalar(escala),
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { if (practicaParpadeoCompletada) 1f else progresoParpadeo },
                                    color = colores.secundario,
                                    trackColor = colores.fondo,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(10.dp)
                                        .clip(RoundedCornerShape(5.dp))
                                )
                            }
                        }

                        else -> {
                            Text(
                                text = paso.consejo,
                                color = colores.secundario,
                                fontSize = 14.5.sp.escalar(escala),
                                lineHeight = 20.sp.escalar(escala),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    // Botón de calibración rápida mostrado en el último paso
                    if (pasoActual == PASOS_TUTORIAL_OCULAR.lastIndex) {
                        Button(
                            onClick = {
                                alVibrarToque()
                                alIniciarCalibracion()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colores.secundario,
                                contentColor = colores.textoSobreAcento
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 58.dp)
                                .blancoOcular(
                                    id = "tutorial_ocular_calibrar",
                                    etiqueta = "Calibrar ahora",
                                    capa = ControladorFijacionOcular.CAPA_DIALOGO,
                                    radioEsquina = 14.dp,
                                    alActivar = {
                                        alVibrarToque()
                                        alIniciarCalibracion()
                                    }
                                )
                        ) {
                            Icon(Icons.Default.CenterFocusStrong, contentDescription = null, modifier = Modifier.size(22.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Calibrar ahora (5 puntos)",
                                fontSize = 16.sp.escalar(escala),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    // Controles de navegación entre pasos del tutorial
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (pasoActual > 0) {
                            OutlinedButton(
                                onClick = {
                                    alVibrarToque()
                                    pasoActual--
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 56.dp)
                                    .blancoOcular(
                                        id = "tutorial_ocular_anterior",
                                        etiqueta = "Anterior",
                                        capa = ControladorFijacionOcular.CAPA_DIALOGO,
                                        radioEsquina = 14.dp,
                                        alActivar = {
                                            alVibrarToque()
                                            pasoActual--
                                        }
                                    )
                            ) {
                                Text(
                                    text = "Anterior",
                                    color = colores.textoPrincipal,
                                    fontSize = 16.sp.escalar(escala),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Button(
                            onClick = {
                                alVibrarToque()
                                if (pasoActual < PASOS_TUTORIAL_OCULAR.lastIndex) {
                                    pasoActual++
                                } else {
                                    alFinalizar()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colores.primario,
                                contentColor = colores.textoSobreAcento
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 56.dp)
                                .blancoOcular(
                                    id = "tutorial_ocular_siguiente",
                                    etiqueta = if (pasoActual < PASOS_TUTORIAL_OCULAR.lastIndex) "Siguiente" else "Finalizar",
                                    capa = ControladorFijacionOcular.CAPA_DIALOGO,
                                    radioEsquina = 14.dp,
                                    alActivar = {
                                        alVibrarToque()
                                        if (pasoActual < PASOS_TUTORIAL_OCULAR.lastIndex) {
                                            pasoActual++
                                        } else {
                                            alFinalizar()
                                        }
                                    }
                                )
                        ) {
                            Text(
                                text = if (pasoActual < PASOS_TUTORIAL_OCULAR.lastIndex) "Siguiente" else "Comenzar",
                                fontSize = 16.sp.escalar(escala),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            CapaCursorOcular()
        }
    }
}
