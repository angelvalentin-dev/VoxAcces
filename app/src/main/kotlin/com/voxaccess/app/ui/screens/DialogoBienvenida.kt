package com.voxaccess.app.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.voxaccess.app.eyetracking.ControladorFijacionOcular
import com.voxaccess.app.ui.eyetracking.CapaCursorOcular
import com.voxaccess.app.ui.eyetracking.blancoOcular
import com.voxaccess.app.ui.theme.TemaVox
import com.voxaccess.app.ui.theme.escalar

// Modela un paso informativo dentro de la guía de bienvenida
private data class PasoBienvenida(
    val titulo: String,
    val descripcion: String
)

// Lista ordenada de pasos presentados al iniciar por primera vez
private val PASOS_BIENVENIDA = listOf(
    PasoBienvenida(
        titulo = "1. Captura artículos",
        descripcion = "Pega un enlace web, díctalo por voz, compártelo desde tu navegador o pega texto directo cuando un sitio restrinja descargas automáticas."
    ),
    PasoBienvenida(
        titulo = "2. Escucha a tu ritmo",
        descripcion = "Controla pausa, oración anterior o siguiente y velocidad desde la pantalla, la notificación o tus audífonos. VoxAccess recuerda tu posición exacta."
    ),
    PasoBienvenida(
        titulo = "3. Acciones de TalkBack",
        descripcion = "Con TalkBack activo, usa el menú de acciones personalizadas sobre el texto o los botones inferiores. En Ajustes puedes activar alto contraste y texto hasta 200%."
    ),
    PasoBienvenida(
        titulo = "4. Seguimiento ocular sin manos",
        descripcion = "En Ajustes puedes activar el seguimiento ocular local con la cámara frontal: selecciona controles mirando de 0.6 a 0.8 s, cambia de oración con los costados del reproductor y pausa automáticamente al apartar la vista."
    )
)

// Presenta el diálogo inicial con los pasos esenciales de uso accesible
@Composable
fun DialogoBienvenida(
    alFinalizarOOmitir: () -> Unit,
    alVibrarToque: () -> Unit
) {
    val colores = TemaVox.colores
    val escala = TemaVox.escalaTexto
    var pasoActual by remember { mutableIntStateOf(0) }
    val paso = PASOS_BIENVENIDA[pasoActual]

    Dialog(
        onDismissRequest = alFinalizarOOmitir,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Surface(
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 24.dp)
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
                        .verticalScroll(rememberScrollState())
                        .padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Encabezado del diálogo y acción rápida para omitir
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Bienvenido a VoxAccess",
                            color = colores.primario,
                            fontSize = 18.sp.escalar(escala),
                            lineHeight = 24.sp.escalar(escala),
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .weight(1f)
                                .semantics { heading() }
                        )
                        TextButton(
                            onClick = {
                                alVibrarToque()
                                alFinalizarOOmitir()
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .blancoOcular(
                                    id = "bienvenida_omitir",
                                    etiqueta = "Omitir bienvenida",
                                    capa = ControladorFijacionOcular.CAPA_DIALOGO,
                                    radioEsquina = 12.dp,
                                    alActivar = {
                                        alVibrarToque()
                                        alFinalizarOOmitir()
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

                    Text(
                        text = "Paso ${pasoActual + 1} de ${PASOS_BIENVENIDA.size}",
                        color = colores.textoSecundario,
                        fontSize = 14.sp.escalar(escala),
                        lineHeight = 20.sp.escalar(escala)
                    )

                    Text(
                        text = paso.titulo,
                        color = colores.textoPrincipal,
                        fontSize = 22.sp.escalar(escala),
                        lineHeight = 28.sp.escalar(escala),
                        fontWeight = FontWeight.Bold
                    )

                    Text(
                        text = paso.descripcion,
                        color = colores.textoPrincipal,
                        fontSize = 16.sp.escalar(escala),
                        lineHeight = 24.sp.escalar(escala)
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // Botones de navegación entre pasos de bienvenida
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
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 52.dp)
                                    .blancoOcular(
                                        id = "bienvenida_anterior",
                                        etiqueta = "Anterior",
                                        capa = ControladorFijacionOcular.CAPA_DIALOGO,
                                        radioEsquina = 12.dp,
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
                                if (pasoActual < PASOS_BIENVENIDA.lastIndex) {
                                    pasoActual++
                                } else {
                                    alFinalizarOOmitir()
                                }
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
                                    id = "bienvenida_siguiente",
                                    etiqueta = if (pasoActual < PASOS_BIENVENIDA.lastIndex) "Siguiente" else "Comenzar",
                                    capa = ControladorFijacionOcular.CAPA_DIALOGO,
                                    radioEsquina = 12.dp,
                                    alActivar = {
                                        alVibrarToque()
                                        if (pasoActual < PASOS_BIENVENIDA.lastIndex) {
                                            pasoActual++
                                        } else {
                                            alFinalizarOOmitir()
                                        }
                                    }
                                )
                        ) {
                            Text(
                                text = if (pasoActual < PASOS_BIENVENIDA.lastIndex) "Siguiente" else "Comenzar",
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
