package com.voxaccess.app.ui.screens

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voxaccess.app.ui.components.VoxHeader
import com.voxaccess.app.ui.theme.TemaVox
import com.voxaccess.app.ui.theme.escalar

// Pantalla de entrada para capturar o dictar enlaces
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntradaScreen(
    cargando: Boolean,
    mensajeEstado: String,
    alProcesarUrl: (String) -> Unit,
    alIniciarDictado: () -> Unit,
    alVibrarToque: () -> Unit,
    modificador: Modifier = Modifier
) {
    val contexto = LocalContext.current
    val colores = TemaVox.colores
    val escala = TemaVox.escalaTexto
    var mostrarModalOpciones by remember { mutableStateOf(false) }
    var textoManual by remember { mutableStateOf("") }

    Column(
        modifier = modificador
            .fillMaxSize()
            .background(colores.fondo)
    ) {
        VoxHeader(subtitulo = "Entrada")

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = maxHeight)
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 16.dp)
            ) {
                // Estado anunciado por TalkBack
                Text(
                    text = mensajeEstado,
                    color = colores.textoPrincipal,
                    fontSize = 18.sp.escalar(escala),
                    lineHeight = 24.sp.escalar(escala),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite }
                )

                Spacer(modifier = Modifier.weight(1f))
                Spacer(modifier = Modifier.height(16.dp))

                // Tarjeta principal de captura
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp)
                        .heightIn(min = 320.dp)
                        .clip(RoundedCornerShape(32.dp))
                        .background(colores.primario)
                        .clickable(
                            role = Role.Button,
                            onClickLabel = "Elegir cómo ingresar el enlace",
                            onClick = {
                                alVibrarToque()
                                mostrarModalOpciones = true
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(24.dp)
                    ) {
                        // Icono del micrófono
                        Box(
                            modifier = Modifier
                                .size(80.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(colores.primarioResaltado.copy(alpha = 0.35f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Mic,
                                contentDescription = null,
                                tint = colores.textoSobreAcento,
                                modifier = Modifier.size(46.dp)
                            )
                        }

                        Spacer(modifier = Modifier.height(28.dp))

                        Text(
                            text = "Toca para dictar\no pegar enlace",
                            color = colores.textoSobreAcento,
                            fontSize = 28.sp.escalar(escala),
                            fontWeight = FontWeight.Bold,
                            lineHeight = 36.sp.escalar(escala),
                            textAlign = TextAlign.Center
                        )
                    }

                    if (cargando) {
                        CircularProgressIndicator(
                            color = colores.textoSobreAcento,
                            modifier = Modifier.size(48.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(32.dp))

                // Indicador de estado del micrófono
                Row(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(horizontal = 24.dp)
                        .semantics(mergeDescendants = true) { },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(if (cargando) colores.primario else colores.secundario)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = if (cargando) "Descargando artículo..." else "Listo para capturar",
                        color = colores.textoPrincipal,
                        fontSize = 20.sp.escalar(escala),
                        lineHeight = 26.sp.escalar(escala),
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Spacer(modifier = Modifier.weight(1.2f))
            }
        }
    }

    // Opciones de entrada al tocar la tarjeta
    if (mostrarModalOpciones) {
        ModalBottomSheet(
            onDismissRequest = { mostrarModalOpciones = false },
            containerColor = colores.superficie,
            contentColor = colores.textoPrincipal
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 16.dp)
                    .then(
                        if (colores.esAltoContraste) {
                            Modifier
                                .border(
                                    width = 1.5.dp,
                                    color = colores.bordeSuperficie,
                                    shape = RoundedCornerShape(20.dp)
                                )
                                .padding(20.dp)
                        } else {
                            Modifier.padding(bottom = 8.dp)
                        }
                    ),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = "Seleccionar método de entrada",
                    fontSize = 20.sp.escalar(escala),
                    lineHeight = 26.sp.escalar(escala),
                    fontWeight = FontWeight.Bold,
                    color = colores.textoPrincipal,
                    modifier = Modifier.semantics { heading() }
                )

                // Pegar desde el portapapeles
                Button(
                    onClick = {
                        alVibrarToque()
                        val portapapeles = contexto.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        val recorte = portapapeles.primaryClip
                        val textoPegado = (if ((recorte?.itemCount ?: 0) > 0) recorte?.getItemAt(0)?.text?.toString() else null) ?: ""
                        mostrarModalOpciones = false
                        alProcesarUrl(textoPegado)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colores.primario),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 64.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ContentPaste,
                        contentDescription = null,
                        tint = colores.textoSobreAcento,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "Pegar enlace del portapapeles",
                        color = colores.textoSobreAcento,
                        fontSize = 17.sp.escalar(escala),
                        lineHeight = 22.sp.escalar(escala),
                        fontWeight = FontWeight.Bold
                    )
                }

                // Dictar por voz
                Button(
                    onClick = {
                        alVibrarToque()
                        mostrarModalOpciones = false
                        alIniciarDictado()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colores.secundario),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 64.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Mic,
                        contentDescription = null,
                        tint = colores.textoSobreAcento,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "Dictar por voz",
                        color = colores.textoSobreAcento,
                        fontSize = 17.sp.escalar(escala),
                        lineHeight = 22.sp.escalar(escala),
                        fontWeight = FontWeight.Bold
                    )
                }

                // Escribir el enlace manualmente
                OutlinedTextField(
                    value = textoManual,
                    onValueChange = { textoManual = it },
                    textStyle = TextStyle(
                        fontSize = 16.sp.escalar(escala),
                        color = colores.textoPrincipal
                    ),
                    label = {
                        Text(
                            text = "O escribir enlace web:",
                            fontSize = 14.sp.escalar(escala)
                        )
                    },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colores.primario,
                        unfocusedBorderColor = if (colores.esAltoContraste) colores.bordeSuperficie else colores.varianteSuperficie,
                        focusedTextColor = colores.textoPrincipal,
                        unfocusedTextColor = colores.textoPrincipal,
                        focusedLabelColor = colores.primario,
                        unfocusedLabelColor = colores.textoSecundario,
                        cursorColor = colores.primario
                    ),
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                if (textoManual.isNotBlank()) {
                                    alVibrarToque()
                                    mostrarModalOpciones = false
                                    alProcesarUrl(textoManual)
                                }
                            }
                        ) {
                            Icon(Icons.Default.Send, contentDescription = "Cargar enlace", tint = colores.primario)
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}
