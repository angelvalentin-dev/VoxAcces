package com.voxaccess.app.ui.screens

import android.content.Context
import android.view.accessibility.AccessibilityManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.FormatListBulleted
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voxaccess.app.audio.EstadoReproductor
import com.voxaccess.app.ui.components.VoxHeader
import com.voxaccess.app.ui.theme.TemaVox
import com.voxaccess.app.ui.theme.escalar
import com.voxaccess.core.model.Oracion
import kotlin.math.abs

// Comprueba si la exploración táctil de TalkBack está activa
@Composable
private fun recordarExploracionTactilActiva(): Boolean {
    val contexto = LocalContext.current
    val gestorAccesibilidad = remember {
        contexto.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
    }
    var activa by remember { mutableStateOf(gestorAccesibilidad.isEnabled && gestorAccesibilidad.isTouchExplorationEnabled) }
    DisposableEffect(gestorAccesibilidad) {
        val oyente = AccessibilityManager.TouchExplorationStateChangeListener { habilitada ->
            activa = gestorAccesibilidad.isEnabled && habilitada
        }
        gestorAccesibilidad.addTouchExplorationStateChangeListener(oyente)
        onDispose { gestorAccesibilidad.removeTouchExplorationStateChangeListener(oyente) }
    }
    return activa
}

// Pantalla del reproductor de audio con gestos y controles accesibles
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReproductorScreen(
    estado: EstadoReproductor,
    tituloArticulo: String,
    oraciones: List<Oracion>,
    alAlternarPausa: () -> Unit,
    alSiguienteOracion: () -> Unit,
    alAnteriorOracion: () -> Unit,
    alSaltarAOracion: (Int) -> Unit,
    alAumentarVelocidad: () -> Unit,
    alDisminuirVelocidad: () -> Unit,
    alVibrarToque: () -> Unit,
    modificador: Modifier = Modifier
) {
    val colores = TemaVox.colores
    val escala = TemaVox.escalaTexto
    val estaReproduciendo = estado.reproduciendo
    val velocidadFormateada = String.format("%.2fx", estado.velocidad)
        .replace(".00x", ".0x")
    val textoEstado = if (estaReproduciendo) "Reproduciendo" else "Pausado"

    val lectorActivo = recordarExploracionTactilActiva()
    var mostrarListaOraciones by remember { mutableStateOf(false) }

    // Umbral de deslizamiento independiente de la densidad de pantalla
    val umbralDeslizamiento = with(LocalDensity.current) { 56.dp.toPx() }

    Column(
        modifier = modificador
            .fillMaxSize()
            .background(colores.fondo)
    ) {
        VoxHeader(subtitulo = "Reproductor")

        // Indicador del estado de reproducción y botón para abrir la lista de oraciones
        Row(
            modifier = Modifier
                .padding(horizontal = 24.dp, vertical = 8.dp)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 56.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .background(if (estaReproduciendo) colores.secundario else colores.varianteSuperficie)
                    .then(
                        if (!estaReproduciendo && colores.esAltoContraste) {
                            Modifier.border(1.5.dp, colores.bordeSuperficie, RoundedCornerShape(28.dp))
                        } else {
                            Modifier
                        }
                    )
                    .semantics(mergeDescendants = true) {
                        contentDescription = "$textoEstado, velocidad $velocidadFormateada"
                    }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "$textoEstado ($velocidadFormateada)",
                    color = if (estaReproduciendo) colores.textoSobreAcento else colores.textoPrincipal,
                    fontSize = 20.sp.escalar(escala),
                    lineHeight = 24.sp.escalar(escala),
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
            }

            if (oraciones.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(28.dp))
                        .background(colores.varianteSuperficie)
                        .then(
                            if (colores.esAltoContraste) {
                                Modifier.border(1.5.dp, colores.bordeSuperficie, RoundedCornerShape(28.dp))
                            } else {
                                Modifier
                            }
                        )
                        .clickable(
                            role = Role.Button,
                            onClickLabel = "Ver lista de oraciones",
                            onClick = {
                                alVibrarToque()
                                mostrarListaOraciones = true
                            }
                        )
                        .semantics {
                            contentDescription = "Lista de oraciones (${oraciones.size})"
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.FormatListBulleted,
                        contentDescription = null,
                        tint = colores.primario,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
        }

        // Área de lectura con soporte para gestos y accesibilidad
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 8.dp)
                .weight(1f)
                .heightIn(min = 160.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(colores.superficie)
                .then(
                    if (colores.esAltoContraste) {
                        Modifier.border(1.5.dp, colores.bordeSuperficie, RoundedCornerShape(24.dp))
                    } else {
                        Modifier
                    }
                )
                .then(
                    if (lectorActivo) {
                        Modifier
                    } else {
                        Modifier
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onTap = {
                                        alVibrarToque()
                                        alAlternarPausa()
                                    }
                                )
                            }
                            .pointerInput(umbralDeslizamiento) {
                                var desplazamientoX = 0f
                                var desplazamientoY = 0f
                                detectDragGestures(
                                    onDrag = { cambio, cantidadArrastre ->
                                        cambio.consume()
                                        desplazamientoX += cantidadArrastre.x
                                        desplazamientoY += cantidadArrastre.y
                                    },
                                    onDragEnd = {
                                        if (abs(desplazamientoX) > abs(desplazamientoY)) {
                                            if (desplazamientoX > umbralDeslizamiento) {
                                                alVibrarToque()
                                                alAnteriorOracion()
                                            } else if (desplazamientoX < -umbralDeslizamiento) {
                                                alVibrarToque()
                                                alSiguienteOracion()
                                            }
                                        } else {
                                            if (desplazamientoY < -umbralDeslizamiento) {
                                                alVibrarToque()
                                                alAumentarVelocidad()
                                            } else if (desplazamientoY > umbralDeslizamiento) {
                                                alVibrarToque()
                                                alDisminuirVelocidad()
                                            }
                                        }
                                        desplazamientoX = 0f
                                        desplazamientoY = 0f
                                    },
                                    onDragCancel = {
                                        desplazamientoX = 0f
                                        desplazamientoY = 0f
                                    }
                                )
                            }
                    }
                )
                .semantics(mergeDescendants = true) {
                    stateDescription = textoEstado
                    onClick(label = if (estaReproduciendo) "Pausar lectura" else "Reanudar lectura") {
                        alAlternarPausa()
                        true
                    }
                    customActions = buildList {
                        add(CustomAccessibilityAction("Oración siguiente") { alSiguienteOracion(); true })
                        add(CustomAccessibilityAction("Oración anterior") { alAnteriorOracion(); true })
                        add(CustomAccessibilityAction("Aumentar velocidad") { alAumentarVelocidad(); true })
                        add(CustomAccessibilityAction("Disminuir velocidad") { alDisminuirVelocidad(); true })
                        if (oraciones.isNotEmpty()) {
                            add(CustomAccessibilityAction("Abrir lista de oraciones") {
                                mostrarListaOraciones = true
                                true
                            })
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Icon(
                    imageVector = Icons.Default.SwapVert,
                    contentDescription = null,
                    tint = colores.textoSecundario,
                    modifier = Modifier.size(32.dp)
                )

                // Oración activa (sin liveRegion: TalkBack no debe leerla encima de la voz de la app)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    if (tituloArticulo.isNotBlank()) {
                        Text(
                            text = tituloArticulo,
                            color = colores.primario,
                            fontSize = 16.sp.escalar(escala),
                            lineHeight = 22.sp.escalar(escala),
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            maxLines = 3,
                            modifier = Modifier.semantics { heading() }
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                    }
                    val tamanoBaseOracion = if (estado.oracionActualTexto.length > 80) 22.sp else 28.sp
                    Text(
                        text = estado.oracionActualTexto.ifBlank {
                            "Aún no hay artículo. Ve a la pestaña Entrada."
                        },
                        color = colores.textoPrincipal,
                        fontSize = tamanoBaseOracion.escalar(escala),
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        lineHeight = (tamanoBaseOracion.value * 1.3f).sp.escalar(escala)
                    )
                    if (estado.totalOraciones > 0) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Oración ${estado.indiceOracionActual + 1} de ${estado.totalOraciones}",
                            color = colores.textoSecundario,
                            fontSize = 16.sp.escalar(escala),
                            lineHeight = 22.sp.escalar(escala),
                            textAlign = TextAlign.Center
                        )
                    }
                }

                Icon(
                    imageVector = Icons.Default.SwapHoriz,
                    contentDescription = null,
                    tint = colores.textoSecundario,
                    modifier = Modifier.size(32.dp)
                )
            }
        }

        // Controles con botones accesibles alternativos a gestos
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BotonControl(
                icono = Icons.Default.Remove,
                descripcion = "Disminuir velocidad",
                fondo = colores.varianteSuperficie,
                tinte = colores.textoPrincipal,
                borde = if (colores.esAltoContraste) colores.bordeSuperficie else Color.Transparent,
                modificador = Modifier.weight(1f)
            ) {
                alVibrarToque(); alDisminuirVelocidad()
            }
            BotonControl(
                icono = Icons.Default.SkipPrevious,
                descripcion = "Oración anterior",
                fondo = colores.varianteSuperficie,
                tinte = colores.textoPrincipal,
                borde = if (colores.esAltoContraste) colores.bordeSuperficie else Color.Transparent,
                modificador = Modifier.weight(1f)
            ) {
                alVibrarToque(); alAnteriorOracion()
            }
            BotonControl(
                icono = if (estaReproduciendo) Icons.Default.Pause else Icons.Default.PlayArrow,
                descripcion = if (estaReproduciendo) "Pausar lectura" else "Reanudar lectura",
                fondo = colores.primario,
                tinte = colores.textoSobreAcento,
                borde = Color.Transparent,
                modificador = Modifier.weight(1.3f)
            ) {
                alVibrarToque(); alAlternarPausa()
            }
            BotonControl(
                icono = Icons.Default.SkipNext,
                descripcion = "Oración siguiente",
                fondo = colores.varianteSuperficie,
                tinte = colores.textoPrincipal,
                borde = if (colores.esAltoContraste) colores.bordeSuperficie else Color.Transparent,
                modificador = Modifier.weight(1f)
            ) {
                alVibrarToque(); alSiguienteOracion()
            }
            BotonControl(
                icono = Icons.Default.Add,
                descripcion = "Aumentar velocidad",
                fondo = colores.varianteSuperficie,
                tinte = colores.textoPrincipal,
                borde = if (colores.esAltoContraste) colores.bordeSuperficie else Color.Transparent,
                modificador = Modifier.weight(1f)
            ) {
                alVibrarToque(); alAumentarVelocidad()
            }
        }

        // Indicaciones de control: acciones personalizadas con TalkBack o gestos visuales sin TalkBack
        if (lectorActivo) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 140.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 28.dp, vertical = 8.dp)
                    .semantics(mergeDescendants = true) { },
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "Modo TalkBack activo",
                    color = colores.primario,
                    fontSize = 15.sp.escalar(escala),
                    lineHeight = 20.sp.escalar(escala),
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Usa acciones personalizadas sobre el texto o los botones inferiores para pausar, cambiar de oración o ajustar la velocidad.",
                    color = colores.textoPrincipal,
                    fontSize = 15.sp.escalar(escala),
                    lineHeight = 20.sp.escalar(escala)
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 140.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 28.dp, vertical = 8.dp)
                    .clearAndSetSemantics { },
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "Un toque: pausa o reanuda",
                    color = colores.textoPrincipal,
                    fontSize = 15.sp.escalar(escala),
                    lineHeight = 20.sp.escalar(escala)
                )
                Text(
                    text = "Deslizar izq/der: oración siguiente/anterior",
                    color = colores.textoPrincipal,
                    fontSize = 15.sp.escalar(escala),
                    lineHeight = 20.sp.escalar(escala)
                )
                Text(
                    text = "Deslizar arriba/abajo: velocidad",
                    color = colores.textoPrincipal,
                    fontSize = 15.sp.escalar(escala),
                    lineHeight = 20.sp.escalar(escala)
                )
            }
        }
    }

    // Ventana modal con la lista de oraciones del artículo
    if (mostrarListaOraciones && oraciones.isNotEmpty()) {
        val estadoLista = rememberLazyListState(
            initialFirstVisibleItemIndex = estado.indiceOracionActual.coerceIn(0, oraciones.lastIndex)
        )
        ModalBottomSheet(
            onDismissRequest = { mostrarListaOraciones = false },
            containerColor = colores.superficie,
            contentColor = colores.textoPrincipal
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
                    .then(
                        if (colores.esAltoContraste) {
                            Modifier
                                .border(1.5.dp, colores.bordeSuperficie, RoundedCornerShape(18.dp))
                                .padding(14.dp)
                        } else {
                            Modifier
                        }
                    )
            ) {
                Text(
                    text = "Oraciones del artículo (${oraciones.size})",
                    fontSize = 20.sp.escalar(escala),
                    lineHeight = 26.sp.escalar(escala),
                    fontWeight = FontWeight.Bold,
                    color = colores.textoPrincipal,
                    modifier = Modifier.semantics { heading() }
                )
                Spacer(modifier = Modifier.height(12.dp))

                LazyColumn(
                    state = estadoLista,
                    modifier = Modifier.fillMaxHeight(0.7f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(oraciones) { indice, oracion ->
                        val activa = indice == estado.indiceOracionActual
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (activa) colores.primario else colores.varianteSuperficie)
                                .then(
                                    if (!activa && colores.esAltoContraste) {
                                        Modifier.border(1.dp, colores.bordeSuperficie, RoundedCornerShape(12.dp))
                                    } else {
                                        Modifier
                                    }
                                )
                                .clickable(
                                    role = Role.Button,
                                    onClickLabel = "Leer desde la oración ${indice + 1}"
                                ) {
                                    alVibrarToque()
                                    alSaltarAOracion(indice)
                                    mostrarListaOraciones = false
                                }
                                .semantics {
                                    selected = activa
                                    contentDescription = "Oración ${indice + 1}: ${oracion.textoPlano}"
                                }
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${indice + 1}. ${oracion.textoPlano}",
                                color = if (activa) colores.textoSobreAcento else colores.textoPrincipal,
                                fontSize = 16.sp.escalar(escala),
                                lineHeight = 22.sp.escalar(escala),
                                fontWeight = if (activa) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun BotonControl(
    icono: ImageVector,
    descripcion: String,
    fondo: Color,
    tinte: Color,
    borde: Color,
    modificador: Modifier = Modifier,
    alHacerClic: () -> Unit
) {
    Box(
        modifier = modificador
            .heightIn(min = 56.dp)
            .height(64.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(fondo)
            .then(
                if (borde != Color.Transparent) {
                    Modifier.border(1.5.dp, borde, RoundedCornerShape(16.dp))
                } else {
                    Modifier
                }
            )
            .clickable(role = Role.Button, onClickLabel = descripcion, onClick = alHacerClic)
            .semantics { contentDescription = descripcion },
        contentAlignment = Alignment.Center
    ) {
        Icon(imageVector = icono, contentDescription = null, tint = tinte, modifier = Modifier.size(30.dp))
    }
}
