package com.voxaccess.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Settings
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
import com.voxaccess.app.audio.InformacionVoz
import com.voxaccess.app.ui.components.VoxHeader
import com.voxaccess.app.ui.theme.*
import kotlin.math.roundToInt

// Pantalla de configuración de voz, velocidad y accesibilidad visual
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AjustesScreen(
    velocidadInicial: Float,
    hapticoActivo: Boolean,
    vozNaturalActiva: Boolean,
    escalaTexto: Float,
    altoContrasteActivo: Boolean,
    nombreVozSeleccionada: String,
    idVozSeleccionada: String,
    vocesDisponibles: List<InformacionVoz>,
    cargandoVoces: Boolean,
    alCambiarVelocidadInicial: (Float) -> Unit,
    alCambiarHapticoActivo: (Boolean) -> Unit,
    alCambiarVozNaturalActiva: (Boolean) -> Unit,
    alCambiarEscalaTexto: (Float) -> Unit,
    alCambiarAltoContrasteActivo: (Boolean) -> Unit,
    alSeleccionarVoz: (String) -> Unit,
    alAbrirAjustesTTS: () -> Unit,
    alVibrarToque: () -> Unit,
    modificador: Modifier = Modifier
) {
    val colores = TemaVox.colores
    val escala = TemaVox.escalaTexto
    var mostrarSelectorVoces by remember { mutableStateOf(false) }

    Column(
        modifier = modificador
            .fillMaxSize()
            .background(colores.fondo)
    ) {
        VoxHeader(subtitulo = "Ajustes")

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 8.dp)
        ) {
            Text(
                text = "Voz y accesibilidad",
                color = colores.textoPrincipal,
                fontSize = 32.sp.escalar(escala),
                lineHeight = 38.sp.escalar(escala),
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .padding(vertical = 16.dp)
                    .semantics { heading() }
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Voz natural
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Voz natural",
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
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 56.dp)
                            .padding(end = 12.dp)
                            .clickable(role = Role.Button, onClickLabel = "Cambiar de voz") {
                                alVibrarToque()
                                mostrarSelectorVoces = true
                            }
                            .semantics(mergeDescendants = true) {
                                contentDescription = "Voz actual: $nombreVozSeleccionada. Toca dos veces para cambiar."
                            }
                    ) {
                        Text(
                            text = nombreVozSeleccionada,
                            color = colores.textoPrincipal,
                            fontSize = 20.sp.escalar(escala),
                            lineHeight = 26.sp.escalar(escala),
                            fontWeight = FontWeight.Normal
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                    }

                    Switch(
                        checked = vozNaturalActiva,
                        onCheckedChange = { nuevoEstado ->
                            alVibrarToque()
                            alCambiarVozNaturalActiva(nuevoEstado)
                        },
                        colors = coloresInterruptor(colores),
                        modifier = Modifier.semantics {
                            contentDescription = "Preferencia de voz natural"
                            stateDescription = if (vozNaturalActiva) "Activada" else "Desactivada"
                        }
                    )
                }
            }

            SeparadorAjustes(colores)

            // Velocidad inicial
            ControlIncrementoAccesible(
                titulo = "Velocidad inicial",
                valorMostrado = String.format("%.2fx", velocidadInicial).replace(".00x", ".0x"),
                descripcionValor = "Velocidad inicial actual: ${String.format("%.2f", velocidadInicial)} por",
                descripcionDisminuir = "Disminuir velocidad inicial",
                descripcionAumentar = "Aumentar velocidad inicial",
                colores = colores,
                escala = escala,
                alDisminuir = {
                    alVibrarToque()
                    val nuevaVelocidad = (velocidadInicial - 0.25f).coerceAtLeast(0.75f)
                    alCambiarVelocidadInicial(nuevaVelocidad)
                },
                alAumentar = {
                    alVibrarToque()
                    val nuevaVelocidad = (velocidadInicial + 0.25f).coerceAtMost(2.5f)
                    alCambiarVelocidadInicial(nuevaVelocidad)
                }
            )

            SeparadorAjustes(colores)

            // Confirmación háptica
            FilaInterruptorAjuste(
                titulo = "Confirmación háptica",
                estadoTexto = if (hapticoActivo) "Activada" else "Desactivada",
                activo = hapticoActivo,
                colores = colores,
                escala = escala,
                alCambiar = { activo ->
                    alVibrarToque()
                    alCambiarHapticoActivo(activo)
                }
            )

            SeparadorAjustes(colores)

            // Tamaño de textos
            val porcentajeTexto = formatearPorcentajeTexto(escalaTexto)
            val porcentajeNumero = (normalizarEscalaTexto(escalaTexto) * 100f).roundToInt()
            ControlIncrementoAccesible(
                titulo = "Tamaño de textos",
                valorMostrado = porcentajeTexto,
                descripcionValor = "Tamaño de textos actual: $porcentajeNumero por ciento",
                descripcionDisminuir = "Disminuir tamaño de textos",
                descripcionAumentar = "Aumentar tamaño de textos",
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

            // Colores de alto contraste
            FilaInterruptorAjuste(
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

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    // Selector de voces instaladas
    if (mostrarSelectorVoces) {
        ModalBottomSheet(
            onDismissRequest = { mostrarSelectorVoces = false },
            containerColor = colores.superficie,
            contentColor = colores.textoPrincipal
        ) {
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
                Text(
                    text = "Seleccionar voz del sistema",
                    fontSize = 20.sp.escalar(escala),
                    lineHeight = 26.sp.escalar(escala),
                    fontWeight = FontWeight.Bold,
                    color = colores.textoPrincipal,
                    modifier = Modifier.semantics { heading() }
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Solo se muestran las voces instaladas para el idioma del dispositivo.",
                    fontSize = 14.sp.escalar(escala),
                    lineHeight = 20.sp.escalar(escala),
                    color = colores.textoSecundario
                )
                Spacer(modifier = Modifier.height(16.dp))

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
                } else if (vocesDisponibles.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Voz predeterminada del sistema activa.",
                            color = colores.textoPrincipal,
                            fontSize = 16.sp.escalar(escala),
                            lineHeight = 22.sp.escalar(escala),
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "No se detectaron voces locales descargadas para este idioma. Puedes instalar voces de alta calidad desde los ajustes de síntesis de voz de Android.",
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
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxHeight(0.6f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(vocesDisponibles) { voz ->
                            val esSeleccionada = voz.id.equals(idVozSeleccionada, ignoreCase = true) ||
                                (idVozSeleccionada.isBlank() && voz.esPredeterminada)

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (esSeleccionada) colores.primario else colores.varianteSuperficie)
                                    .then(
                                        if (!esSeleccionada && colores.esAltoContraste) {
                                            Modifier.border(1.dp, colores.bordeSuperficie, RoundedCornerShape(8.dp))
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .clickable(role = Role.RadioButton) {
                                        alVibrarToque()
                                        alSeleccionarVoz(voz.id)
                                        mostrarSelectorVoces = false
                                    }
                                    .semantics {
                                        selected = esSeleccionada
                                        contentDescription = buildString {
                                            append(voz.nombreAmigable)
                                            if (voz.esNatural) append(", voz natural de alta calidad")
                                            if (voz.esPredeterminada) append(", voz predeterminada del sistema")
                                            if (esSeleccionada) append(", seleccionada")
                                        }
                                    }
                                    .heightIn(min = 56.dp)
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = voz.nombreAmigable,
                                        color = if (esSeleccionada) colores.textoSobreAcento else colores.textoPrincipal,
                                        fontSize = 16.sp.escalar(escala),
                                        lineHeight = 22.sp.escalar(escala),
                                        fontWeight = if (esSeleccionada) FontWeight.Bold else FontWeight.Normal
                                    )
                                    if (voz.esPredeterminada) {
                                        Text(
                                            text = "Predeterminada del sistema",
                                            color = if (esSeleccionada) colores.textoSobreAcento.copy(alpha = 0.85f) else colores.textoSecundario,
                                            fontSize = 13.sp.escalar(escala),
                                            lineHeight = 18.sp.escalar(escala)
                                        )
                                    }
                                }

                                if (voz.esNatural) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Surface(
                                        color = if (esSeleccionada) colores.textoSobreAcento else colores.secundario,
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Text(
                                            text = "Natural",
                                            color = if (esSeleccionada) colores.textoPrincipal else colores.textoSobreAcento,
                                            fontSize = 12.sp.escalar(escala),
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SeparadorAjustes(colores: PaletaColoresVox) {
    Spacer(modifier = Modifier.height(24.dp))
    HorizontalDivider(color = colores.divisor, thickness = 1.dp)
    Spacer(modifier = Modifier.height(24.dp))
}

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

@Composable
private fun FilaInterruptorAjuste(
    titulo: String,
    estadoTexto: String,
    activo: Boolean,
    colores: PaletaColoresVox,
    escala: Float,
    alCambiar: (Boolean) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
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

@Composable
private fun ControlIncrementoAccesible(
    titulo: String,
    valorMostrado: String,
    descripcionValor: String,
    descripcionDisminuir: String,
    descripcionAumentar: String,
    colores: PaletaColoresVox,
    escala: Float,
    alDisminuir: () -> Unit,
    alAumentar: () -> Unit
) {
    // Limita la escala del indicador numérico para no chocar con los botones laterales
    val escalaIndicador = escala.coerceAtMost(1.35f)

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = titulo,
            color = colores.textoPrincipal,
            fontSize = 24.sp.escalar(escala),
            lineHeight = 30.sp.escalar(escala),
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(18.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(colores.primario)
                    .clickable(role = Role.Button, onClick = alDisminuir)
                    .semantics { contentDescription = descripcionDisminuir },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Remove,
                    contentDescription = null,
                    tint = colores.textoSobreAcento,
                    modifier = Modifier.size(38.dp)
                )
            }

            Text(
                text = valorMostrado,
                color = colores.textoPrincipal,
                fontSize = 34.sp.escalar(escalaIndicador),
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
                    .size(72.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(colores.primario)
                    .clickable(role = Role.Button, onClick = alAumentar)
                    .semantics { contentDescription = descripcionAumentar },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = null,
                    tint = colores.textoSobreAcento,
                    modifier = Modifier.size(38.dp)
                )
            }
        }
    }
}
