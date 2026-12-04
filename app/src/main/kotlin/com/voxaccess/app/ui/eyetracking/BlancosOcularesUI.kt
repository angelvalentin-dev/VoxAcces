package com.voxaccess.app.ui.eyetracking

import android.content.res.Resources
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PauseCircleOutline
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voxaccess.app.eyetracking.BlancoOcular
import com.voxaccess.app.eyetracking.ControladorFijacionOcular
import com.voxaccess.app.eyetracking.CoordinadorSeguimientoOcular
import com.voxaccess.app.eyetracking.EstadoFijacionOcular
import com.voxaccess.app.eyetracking.EstadoMirada
import com.voxaccess.app.eyetracking.EstadoMotorOcular
import com.voxaccess.app.eyetracking.RectanguloPantalla
import com.voxaccess.app.ui.theme.TemaVox
import com.voxaccess.app.ui.theme.escalar

/**
 * Contexto compartido en toda la jerarquía Compose (incluyendo modales y diálogos)
 * para registrar blancos oculares y dibujar el progreso de fijación.
 */
@Stable
data class ContextoOcularUI(
    val coordinador: CoordinadorSeguimientoOcular,
    val activo: Boolean,
    val estadoMotor: EstadoMotorOcular,
    val estadoMirada: EstadoMirada,
    val estadoFijacion: EstadoFijacionOcular,
    val pausadoTemporalmente: Boolean,
    val calibrando: Boolean
)

val LocalContextoOcular = compositionLocalOf<ContextoOcularUI?> { null }

/**
 * Convierte cualquier control de VoxAccess en un blanco seleccionable por fijación ocular (600–800 ms),
 * usando coordenadas absolutas de pantalla para funcionar de forma exacta tanto en la pantalla principal
 * como dentro de ModalBottomSheet y Dialog.
 */
fun Modifier.blancoOcular(
    id: String,
    etiqueta: String,
    capa: Int = ControladorFijacionOcular.CAPA_PRINCIPAL,
    habilitado: Boolean = true,
    requiereDobleConfirmacion: Boolean = false,
    descripcionConfirmacion: String = "",
    esZonaContinua: Boolean = false,
    tiempoFijacionPersonalizadoMs: Int? = null,
    radioEsquina: Dp = 14.dp,
    alActivar: () -> Unit
): Modifier = composed {
    val contextoOcular = LocalContextoOcular.current
    val vista = LocalView.current
    val colores = TemaVox.colores
    val accionActualizada by rememberUpdatedState(alActivar)
    val habilitadoActualizado by rememberUpdatedState(habilitado)

    if (contextoOcular == null || !contextoOcular.activo) {
        return@composed this
    }

    val ubicacionVentana = remember { IntArray(2) }
    var ultimoRect by remember(id) { mutableStateOf<RectanguloPantalla?>(null) }

    // Actualizar registro cuando cambian propiedades sin depender de un re-layout
    LaunchedEffect(
        id,
        etiqueta,
        capa,
        habilitado,
        requiereDobleConfirmacion,
        descripcionConfirmacion,
        esZonaContinua,
        tiempoFijacionPersonalizadoMs,
        ultimoRect
    ) {
        val rect = ultimoRect ?: return@LaunchedEffect
        if (habilitado && rect.esValido) {
            contextoOcular.coordinador.controladorFijacion.registrarBlanco(
                BlancoOcular(
                    id = id,
                    etiqueta = etiqueta,
                    rectangulo = rect,
                    capa = capa,
                    habilitado = true,
                    requiereDobleConfirmacion = requiereDobleConfirmacion,
                    descripcionConfirmacion = descripcionConfirmacion,
                    esZonaContinua = esZonaContinua,
                    tiempoFijacionPersonalizadoMs = tiempoFijacionPersonalizadoMs,
                    accion = { accionActualizada() }
                )
            )
        } else {
            contextoOcular.coordinador.controladorFijacion.eliminarBlanco(id)
        }
    }

    DisposableEffect(id, contextoOcular.coordinador) {
        onDispose {
            contextoOcular.coordinador.controladorFijacion.eliminarBlanco(id)
        }
    }

    val enfocado = contextoOcular.estadoFijacion.idBlancoEnfocado == id
    val progreso = if (enfocado) contextoOcular.estadoFijacion.progresoFijacion else 0f
    val colorResaltado = if (requiereDobleConfirmacion) colores.primario else colores.secundario

    this
        .onGloballyPositioned { coordenadas ->
            if (!coordenadas.isAttached) return@onGloballyPositioned
            vista.getLocationOnScreen(ubicacionVentana)
            val limites = coordenadas.boundsInWindow()
            val rect = RectanguloPantalla(
                izquierda = limites.left + ubicacionVentana[0],
                arriba = limites.top + ubicacionVentana[1],
                derecha = limites.right + ubicacionVentana[0],
                abajo = limites.bottom + ubicacionVentana[1]
            )
            ultimoRect = rect
            if (habilitadoActualizado && rect.esValido) {
                contextoOcular.coordinador.controladorFijacion.registrarBlanco(
                    BlancoOcular(
                        id = id,
                        etiqueta = etiqueta,
                        rectangulo = rect,
                        capa = capa,
                        habilitado = true,
                        requiereDobleConfirmacion = requiereDobleConfirmacion,
                        descripcionConfirmacion = descripcionConfirmacion,
                        esZonaContinua = esZonaContinua,
                        tiempoFijacionPersonalizadoMs = tiempoFijacionPersonalizadoMs,
                        accion = { accionActualizada() }
                    )
                )
            } else {
                contextoOcular.coordinador.controladorFijacion.eliminarBlanco(id)
            }
        }
        .drawWithContent {
            drawContent()
            if (enfocado && habilitado) {
                val radioPx = radioEsquina.toPx()
                // Sutil velo y borde iluminado con barra inferior de progreso de fijación
                drawRoundRect(
                    color = colorResaltado.copy(alpha = 0.16f + 0.16f * progreso),
                    cornerRadius = CornerRadius(radioPx, radioPx)
                )
                drawRoundRect(
                    color = colorResaltado,
                    cornerRadius = CornerRadius(radioPx, radioPx),
                    style = Stroke(width = 3.5.dp.toPx())
                )
                if (progreso > 0.02f) {
                    val altoBarra = 6.dp.toPx()
                    drawRoundRect(
                        color = colorResaltado,
                        topLeft = Offset(0f, size.height - altoBarra),
                        size = Size(size.width * progreso.coerceIn(0f, 1f), altoBarra),
                        cornerRadius = CornerRadius(altoBarra / 2f, altoBarra / 2f)
                    )
                }
            }
        }
}

/**
 * Dibuja el puntero ocular (punto central + anillo de progreso radial de fijación)
 * alineado con coordenadas absolutas de pantalla dentro de la ventana actual.
 */
@Composable
fun CapaCursorOcular(
    modificador: Modifier = Modifier
) {
    val contextoOcular = LocalContextoOcular.current ?: return
    if (!contextoOcular.activo || contextoOcular.calibrando || contextoOcular.pausadoTemporalmente) {
        return
    }
    val mirada = contextoOcular.estadoMirada
    if (!mirada.rostroDetectado) return

    val vista = LocalView.current
    val colores = TemaVox.colores
    val fijacion = contextoOcular.estadoFijacion
    val metricas = Resources.getSystem().displayMetrics
    val anchoPantalla = metricas.widthPixels.toFloat().coerceAtLeast(1f)
    val altoPantalla = metricas.heightPixels.toFloat().coerceAtLeast(1f)

    var desplazamientoVentanaX by remember { mutableFloatStateOf(0f) }
    var desplazamientoVentanaY by remember { mutableFloatStateOf(0f) }
    val ubicacion = remember { IntArray(2) }

    Canvas(
        modifier = modificador
            .fillMaxSize()
            .onGloballyPositioned {
                vista.getLocationOnScreen(ubicacion)
                desplazamientoVentanaX = ubicacion[0].toFloat()
                desplazamientoVentanaY = ubicacion[1].toFloat()
            }
    ) {
        val xLocal = (mirada.xNormalizada * anchoPantalla) - desplazamientoVentanaX
        val yLocal = (mirada.yNormalizada * altoPantalla) - desplazamientoVentanaY

        if (xLocal < -60f || xLocal > size.width + 60f || yLocal < -60f || yLocal > size.height + 60f) {
            return@Canvas
        }

        val radioExterior = 24.dp.toPx()
        val radioCentro = 5.5.dp.toPx()
        val progreso = fijacion.progresoFijacion.coerceIn(0f, 1f)
        val colorAnillo = if (progreso > 0f) colores.secundario else colores.primario

        // Halo de contraste para legibilidad sobre cualquier fondo (WCAG AAA)
        drawCircle(
            color = Color.Black.copy(alpha = 0.55f),
            radius = radioExterior + 4.dp.toPx(),
            center = Offset(xLocal, yLocal)
        )

        // Anillo base
        drawCircle(
            color = Color.White.copy(alpha = 0.85f),
            radius = radioExterior,
            center = Offset(xLocal, yLocal),
            style = Stroke(width = 2.5.dp.toPx())
        )

        // Arco progresivo de fijación (0° a 360°)
        if (progreso > 0.01f) {
            drawArc(
                color = colorAnillo,
                startAngle = -90f,
                sweepAngle = 360f * progreso,
                useCenter = false,
                topLeft = Offset(xLocal - radioExterior, yLocal - radioExterior),
                size = Size(radioExterior * 2f, radioExterior * 2f),
                style = Stroke(width = 5.5.dp.toPx(), cap = StrokeCap.Round)
            )
        }

        // Punto central de mira
        drawCircle(
            color = if (mirada.ojosCerrados) colores.primario else Color.White,
            radius = radioCentro,
            center = Offset(xLocal, yLocal)
        )
    }
}

/**
 * Barra compacta superior visible cuando el seguimiento ocular está encendido.
 * Informa el estado local de la cámara/atención y ofrece accesos rápidos sin manos.
 */
@Composable
fun BarraEstadoOcular(
    pausadoPorMirada: Boolean,
    mensajeError: String?,
    alAlternarPausaCursor: () -> Unit,
    alAbrirTutorial: () -> Unit,
    alAbrirCalibracion: () -> Unit,
    alSolicitarPermisoCamara: () -> Unit,
    modificador: Modifier = Modifier
) {
    val contextoOcular = LocalContextoOcular.current ?: return
    if (!contextoOcular.activo) return

    val colores = TemaVox.colores
    val escalaBarra = TemaVox.escalaBarra
    val estadoMotor = contextoOcular.estadoMotor
    val mirada = contextoOcular.estadoMirada
    val cursorPausado = contextoOcular.pausadoTemporalmente

    val (textoEstado, colorPunto) = when {
        estadoMotor == EstadoMotorOcular.SIN_PERMISO -> "Falta permiso de cámara" to colores.primario
        estadoMotor == EstadoMotorOcular.ERROR -> (mensajeError ?: "Error de cámara frontal") to colores.primario
        estadoMotor == EstadoMotorOcular.INICIANDO -> "Iniciando seguimiento ocular local…" to colores.primario
        cursorPausado -> "Cursor en pausa · Parpadeo largo para reanudar" to colores.primario
        pausadoPorMirada -> "Audio pausado: vuelve a mirar para reanudar" to colores.primario
        !mirada.rostroDetectado -> "Rostro no detectado · Acércate o ilumina" to colores.primario
        else -> "Mirada activa · Local" to colores.secundario
    }

    Row(
        modifier = modificador
            .fillMaxWidth()
            .background(colores.superficie)
            .then(
                if (colores.esAltoContraste) {
                    Modifier.border(1.dp, colores.bordeSuperficie)
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(colorPunto)
        )

        Text(
            text = textoEstado,
            color = colores.textoPrincipal,
            fontSize = 12.5.sp.escalar(escalaBarra),
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )

        if (estadoMotor == EstadoMotorOcular.SIN_PERMISO) {
            ChipAccionBarraOcular(
                id = "ocular_barra_permiso",
                etiqueta = "Permitir",
                icono = Icons.Default.Visibility,
                resaltado = true,
                alActivar = alSolicitarPermisoCamara
            )
        } else {
            ChipAccionBarraOcular(
                id = "ocular_barra_pausa",
                etiqueta = if (cursorPausado) "Reanudar" else "Pausar",
                icono = if (cursorPausado) Icons.Default.PlayCircleOutline else Icons.Default.PauseCircleOutline,
                resaltado = cursorPausado,
                alActivar = alAlternarPausaCursor
            )
            ChipAccionBarraOcular(
                id = "ocular_barra_calibrar",
                etiqueta = "Calibrar",
                icono = Icons.Default.CenterFocusStrong,
                resaltado = false,
                alActivar = alAbrirCalibracion
            )
            ChipAccionBarraOcular(
                id = "ocular_barra_guia",
                etiqueta = "Guía",
                icono = Icons.Default.HelpOutline,
                resaltado = false,
                alActivar = alAbrirTutorial
            )
        }
    }
}

@Composable
private fun ChipAccionBarraOcular(
    id: String,
    etiqueta: String,
    icono: androidx.compose.ui.graphics.vector.ImageVector,
    resaltado: Boolean,
    alActivar: () -> Unit
) {
    val colores = TemaVox.colores
    val fondo = if (resaltado) colores.primario else colores.varianteSuperficie
    val contenido = if (resaltado) colores.textoSobreAcento else colores.textoPrincipal

    Row(
        modifier = Modifier
            .heightIn(min = 38.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(fondo)
            .then(
                if (!resaltado && colores.esAltoContraste) {
                    Modifier.border(1.dp, colores.bordeSuperficie, RoundedCornerShape(10.dp))
                } else {
                    Modifier
                }
            )
            .blancoOcular(
                id = id,
                etiqueta = etiqueta,
                capa = ControladorFijacionOcular.CAPA_PRINCIPAL,
                radioEsquina = 10.dp,
                alActivar = alActivar
            )
            .clickable(role = Role.Button, onClick = alActivar)
            .semantics { contentDescription = "$etiqueta seguimiento ocular" }
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icono,
            contentDescription = null,
            tint = contenido,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = etiqueta,
            color = contenido,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

/**
 * Controles grandes y accesibles para desplazarse hacia arriba o abajo en listas y pantallas
 * desplazables completamente sin manos (con repetición continua al mantener la mirada).
 */
@Composable
fun ControlesDesplazamientoOcular(
    prefijoId: String,
    capa: Int = ControladorFijacionOcular.CAPA_PRINCIPAL,
    puedeSubir: Boolean,
    puedeBajar: Boolean,
    alSubir: () -> Unit,
    alBajar: () -> Unit,
    modificador: Modifier = Modifier
) {
    val contextoOcular = LocalContextoOcular.current ?: return
    if (!contextoOcular.activo) return

    val colores = TemaVox.colores
    val escalaBarra = TemaVox.escalaBarra

    Row(
        modifier = modificador
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        BotonDesplazamientoOcular(
            id = "${prefijoId}_subir",
            etiqueta = "Subir",
            icono = Icons.Default.KeyboardArrowUp,
            habilitado = puedeSubir,
            capa = capa,
            escala = escalaBarra,
            alActivar = alSubir,
            modificador = Modifier.weight(1f)
        )
        BotonDesplazamientoOcular(
            id = "${prefijoId}_bajar",
            etiqueta = "Bajar",
            icono = Icons.Default.KeyboardArrowDown,
            habilitado = puedeBajar,
            capa = capa,
            escala = escalaBarra,
            alActivar = alBajar,
            modificador = Modifier.weight(1f)
        )
    }
}

@Composable
private fun BotonDesplazamientoOcular(
    id: String,
    etiqueta: String,
    icono: androidx.compose.ui.graphics.vector.ImageVector,
    habilitado: Boolean,
    capa: Int,
    escala: Float,
    alActivar: () -> Unit,
    modificador: Modifier = Modifier
) {
    val colores = TemaVox.colores
    val fondo = if (habilitado) colores.varianteSuperficie else colores.superficie
    val contenido = if (habilitado) colores.textoPrincipal else colores.textoSecundario.copy(alpha = 0.5f)

    Row(
        modifier = modificador
            .heightIn(min = 50.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(fondo)
            .then(
                if (colores.esAltoContraste) {
                    Modifier.border(
                        width = if (habilitado) 1.5.dp else 1.dp,
                        color = if (habilitado) colores.bordeSuperficie else colores.divisor,
                        shape = RoundedCornerShape(12.dp)
                    )
                } else {
                    Modifier
                }
            )
            .blancoOcular(
                id = id,
                etiqueta = etiqueta,
                capa = capa,
                habilitado = habilitado,
                esZonaContinua = true,
                tiempoFijacionPersonalizadoMs = 500,
                radioEsquina = 12.dp,
                alActivar = alActivar
            )
            .clickable(enabled = habilitado, role = Role.Button, onClick = alActivar)
            .semantics { contentDescription = "$etiqueta en la lista" }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icono,
            contentDescription = null,
            tint = if (habilitado) colores.primario else contenido,
            modifier = Modifier.size(24.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = etiqueta,
            color = contenido,
            fontSize = 15.sp.escalar(escala),
            fontWeight = FontWeight.Bold
        )
    }
}
