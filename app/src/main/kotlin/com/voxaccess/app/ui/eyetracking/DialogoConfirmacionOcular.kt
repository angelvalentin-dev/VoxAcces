package com.voxaccess.app.ui.eyetracking

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.voxaccess.app.eyetracking.ConfirmacionPendienteOcular
import com.voxaccess.app.eyetracking.ConstantesOculares
import com.voxaccess.app.eyetracking.ControladorFijacionOcular
import com.voxaccess.app.eyetracking.FuenteConfirmacion
import com.voxaccess.app.ui.theme.TemaVox
import com.voxaccess.app.ui.theme.escalar

/**
 * Superposición de doble confirmación para prevenir el problema del Toque de Midas en acciones
 * delicadas (borrar artículos guardados, cargar un enlace nuevo, etc.).
 * Permite confirmar con: parpadeo largo (~0.5 s), comando de voz o pulsador externo.
 */
@Composable
fun DialogoConfirmacionOcular(
    confirmacion: ConfirmacionPendienteOcular,
    alConfirmarManual: (FuenteConfirmacion) -> Unit,
    alIniciarConfirmacionVoz: () -> Unit,
    alCancelar: () -> Unit
) {
    val colores = TemaVox.colores
    val escala = TemaVox.escalaTexto
    val segundosRestantes = ((confirmacion.tiempoRestanteMs + 999L) / 1000L).coerceAtLeast(1L)
    val progresoTiempo = (confirmacion.tiempoRestanteMs.toFloat() /
        ConstantesOculares.TIEMPO_LIMITE_DOBLE_CONFIRMACION_MS).coerceIn(0f, 1f)

    Dialog(
        onDismissRequest = alCancelar,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Surface(
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 24.dp)
                    .border(2.5.dp, colores.primario, RoundedCornerShape(24.dp)),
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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Shield,
                            contentDescription = null,
                            tint = colores.primario,
                            modifier = Modifier.size(28.dp)
                        )
                        Text(
                            text = "Confirmación requerida",
                            color = colores.primario,
                            fontSize = 20.sp.escalar(escala),
                            lineHeight = 26.sp.escalar(escala),
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.semantics { heading() }
                        )
                    }

                    Text(
                        text = confirmacion.etiqueta,
                        color = colores.textoPrincipal,
                        fontSize = 22.sp.escalar(escala),
                        lineHeight = 28.sp.escalar(escala),
                        fontWeight = FontWeight.Bold
                    )

                    Text(
                        text = confirmacion.descripcion,
                        color = colores.textoSecundario,
                        fontSize = 15.sp.escalar(escala),
                        lineHeight = 21.sp.escalar(escala)
                    )

                    // Indicador en vivo de parpadeo largo (~0.5 s)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(colores.varianteSuperficie)
                            .then(
                                if (colores.esAltoContraste) {
                                    Modifier.border(1.dp, colores.bordeSuperficie, RoundedCornerShape(14.dp))
                                } else {
                                    Modifier
                                }
                            )
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.VisibilityOff,
                                contentDescription = null,
                                tint = colores.secundario,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = "Parpadeo largo (~0.5 s) para confirmar",
                                color = colores.textoPrincipal,
                                fontSize = 15.sp.escalar(escala),
                                fontWeight = FontWeight.Bold
                            )
                        }

                        LinearProgressIndicator(
                            progress = { confirmacion.progresoParpadeo.coerceIn(0f, 1f) },
                            color = colores.secundario,
                            trackColor = colores.fondo,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(RoundedCornerShape(5.dp))
                        )

                        Text(
                            text = "También puedes usar tu pulsador externo (Interruptores por Cámara / Espacio / Volumen +) o confirmar por voz.",
                            color = colores.textoSecundario,
                            fontSize = 13.5.sp.escalar(escala),
                            lineHeight = 19.sp.escalar(escala)
                        )
                    }

                    // Botón para confirmar con comando de voz ("Confirmar" / "Sí")
                    Button(
                        onClick = alIniciarConfirmacionVoz,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colores.secundario,
                            contentColor = colores.textoSobreAcento
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 58.dp)
                            .blancoOcular(
                                id = "ocular_confirmacion_voz",
                                etiqueta = "Confirmar por voz",
                                capa = ControladorFijacionOcular.CAPA_CONFIRMACION,
                                radioEsquina = 14.dp,
                                alActivar = alIniciarConfirmacionVoz
                            )
                    ) {
                        Icon(
                            imageVector = Icons.Default.Mic,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Confirmar con voz («Sí»)",
                            fontSize = 16.sp.escalar(escala),
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = alCancelar,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 56.dp)
                                .blancoOcular(
                                    id = "ocular_confirmacion_cancelar",
                                    etiqueta = "Cancelar",
                                    capa = ControladorFijacionOcular.CAPA_CONFIRMACION,
                                    radioEsquina = 14.dp,
                                    alActivar = alCancelar
                                )
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = null,
                                tint = colores.textoPrincipal,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Cancelar",
                                color = colores.textoPrincipal,
                                fontSize = 15.sp.escalar(escala),
                                fontWeight = FontWeight.Bold
                            )
                        }

                        // Confirmación manual táctil (no se registra como blanco ocular para evitar Toque de Midas)
                        Button(
                            onClick = { alConfirmarManual(FuenteConfirmacion.TOQUE_MANUAL) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colores.primario,
                                contentColor = colores.textoSobreAcento
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 56.dp)
                        ) {
                            Text(
                                text = "Confirmar",
                                fontSize = 15.sp.escalar(escala),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    // Cuenta regresiva visual antes de autocancelación segura
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        LinearProgressIndicator(
                            progress = { progresoTiempo },
                            color = colores.primario,
                            trackColor = colores.varianteSuperficie,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                        )
                        Text(
                            text = "Se cancela automáticamente en $segundosRestantes s",
                            color = colores.textoSecundario,
                            fontSize = 12.5.sp.escalar(escala)
                        )
                    }
                }
            }

            CapaCursorOcular()
        }
    }
}
