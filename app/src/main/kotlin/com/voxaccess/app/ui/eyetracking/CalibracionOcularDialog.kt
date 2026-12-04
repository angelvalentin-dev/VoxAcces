package com.voxaccess.app.ui.eyetracking

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.voxaccess.app.eyetracking.CalibracionOcular
import com.voxaccess.app.eyetracking.EstadoMirada
import com.voxaccess.app.ui.theme.TemaVox
import com.voxaccess.app.ui.theme.escalar
import kotlinx.coroutines.delay

private data class PuntoCalibracion(
    val nombre: String,
    val xFraccion: Float,
    val yFraccion: Float
)

private val PUNTOS_CALIBRACION = listOf(
    PuntoCalibracion("Centro", 0.50f, 0.50f),
    PuntoCalibracion("Arriba izquierda", 0.14f, 0.16f),
    PuntoCalibracion("Arriba derecha", 0.86f, 0.16f),
    PuntoCalibracion("Abajo derecha", 0.86f, 0.84f),
    PuntoCalibracion("Abajo izquierda", 0.14f, 0.84f)
)

/**
 * Calibración rápida de 5 puntos (~5–6 segundos) que adapta el seguimiento ocular
 * a la distancia, ángulo de cámara y postura natural del usuario.
 */
@Composable
fun CalibracionOcularDialog(
    estadoMirada: EstadoMirada,
    alRegistrarPunto: () -> Unit,
    alCompletarCalibracion: (CalibracionOcular) -> Unit,
    alCancelar: () -> Unit
) {
    val colores = TemaVox.colores
    val escala = TemaVox.escalaTexto
    val miradaActual by rememberUpdatedState(estadoMirada)

    var indicePunto by remember { mutableIntStateOf(0) }
    var progresoPunto by remember { mutableFloatStateOf(0f) }
    val promediosCapturados = remember { mutableStateListOf<Pair<Float, Float>>() }

    LaunchedEffect(indicePunto) {
        if (indicePunto >= PUNTOS_CALIBRACION.size) return@LaunchedEffect

        progresoPunto = 0f
        // Breve pausa para que el usuario dirija la mirada hacia el nuevo punto
        delay(550L)

        val muestrasX = mutableListOf<Float>()
        val muestrasY = mutableListOf<Float>()
        val muestrasObjetivo = 18

        while (muestrasX.size < muestrasObjetivo) {
            delay(55L)
            val m = miradaActual
            if (m.rostroDetectado && !m.ojosCerrados) {
                muestrasX.add(m.rawX)
                muestrasY.add(m.rawY)
                progresoPunto = (muestrasX.size.toFloat() / muestrasObjetivo).coerceIn(0f, 1f)
            }
        }

        // Descartar extremos (media recortada) para eliminar cualquier parpadeo o sacada
        val promedioX = promedioRecortado(muestrasX)
        val promedioY = promedioRecortado(muestrasY)
        promediosCapturados.add(promedioX to promedioY)
        alRegistrarPunto()

        if (indicePunto == PUNTOS_CALIBRACION.lastIndex && promediosCapturados.size == 5) {
            val calibracion = CalibracionOcular.desdeMuestrasCincoPuntos(
                centro = promediosCapturados[0],
                arribaIzq = promediosCapturados[1],
                arribaDer = promediosCapturados[2],
                abajoDer = promediosCapturados[3],
                abajoIzq = promediosCapturados[4]
            )
            alCompletarCalibracion(calibracion)
        } else {
            indicePunto++
        }
    }

    val punto = PUNTOS_CALIBRACION[indicePunto.coerceIn(0, PUNTOS_CALIBRACION.lastIndex)]

    Dialog(
        onDismissRequest = alCancelar,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colores.fondo)
        ) {
            // Punto de calibración animado
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width * punto.xFraccion
                val cy = size.height * punto.yFraccion
                val radioExterior = 36.dp.toPx()
                val radioInterior = 10.dp.toPx()

                drawCircle(
                    color = colores.superficie,
                    radius = radioExterior + 8.dp.toPx(),
                    center = Offset(cx, cy)
                )
                drawCircle(
                    color = colores.primario,
                    radius = radioExterior,
                    center = Offset(cx, cy),
                    style = Stroke(width = 3.5.dp.toPx())
                )
                if (progresoPunto > 0f) {
                    drawArc(
                        color = colores.secundario,
                        startAngle = -90f,
                        sweepAngle = 360f * progresoPunto,
                        useCenter = false,
                        topLeft = Offset(cx - radioExterior, cy - radioExterior),
                        size = Size(radioExterior * 2f, radioExterior * 2f),
                        style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
                drawCircle(
                    color = Color.White,
                    radius = radioInterior,
                    center = Offset(cx, cy)
                )
            }

            // Tarjeta informativa posicionada sin tapar el punto actual
            val alineacionTarjeta = if (indicePunto == 0) Alignment.TopCenter else Alignment.Center
            Column(
                modifier = Modifier
                    .align(alineacionTarjeta)
                    .padding(horizontal = 24.dp, vertical = 48.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(colores.superficie.copy(alpha = 0.94f))
                    .then(
                        if (colores.esAltoContraste) {
                            Modifier.border(1.5.dp, colores.bordeSuperficie, RoundedCornerShape(20.dp))
                        } else {
                            Modifier
                        }
                    )
                    .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Calibración ocular (${indicePunto + 1}/5)",
                    color = colores.primario,
                    fontSize = 18.sp.escalar(escala),
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = if (estadoMirada.rostroDetectado) {
                        "Mira fijamente el círculo en: ${punto.nombre}"
                    } else {
                        "No detectamos tu rostro. Acércate frente a la cámara frontal."
                    },
                    color = colores.textoPrincipal,
                    fontSize = 15.5.sp.escalar(escala),
                    textAlign = TextAlign.Center
                )
                OutlinedButton(
                    onClick = alCancelar,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(
                        text = "Cancelar",
                        color = colores.textoPrincipal,
                        fontSize = 15.sp.escalar(escala),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

private fun promedioRecortado(valores: List<Float>): Float {
    if (valores.isEmpty()) return 0f
    if (valores.size < 5) return valores.average().toFloat()
    val ordenados = valores.sorted()
    val recorte = (ordenados.size * 0.2f).toInt().coerceAtLeast(1)
    val sub = ordenados.subList(recorte, ordenados.size - recorte)
    return if (sub.isEmpty()) ordenados.average().toFloat() else sub.average().toFloat()
}
