package com.voxaccess.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voxaccess.app.eyetracking.ControladorFijacionOcular
import com.voxaccess.app.ui.eyetracking.blancoOcular
import com.voxaccess.app.ui.theme.TemaVox
import com.voxaccess.app.ui.theme.escalar

// Define las pestañas principales de navegación en la aplicación
enum class PantallaVox(val titulo: String, val icono: ImageVector) {
    ENTRADA("ENTRADA", Icons.Default.Mic),
    REPRODUCTOR("REPRODUCTOR", Icons.Default.PlayArrow),
    AJUSTES("AJUSTES", Icons.Default.Tune)
}

// Dibuja la barra inferior accesible compatible con tacto y seguimiento ocular
@Composable
fun BarraInferiorVox(
    pantallaActual: PantallaVox,
    alSeleccionarPantalla: (PantallaVox) -> Unit,
    modificador: Modifier = Modifier
) {
    val colores = TemaVox.colores
    val escalaBarra = TemaVox.escalaBarra

    Row(
        modifier = modificador
            .fillMaxWidth()
            .background(colores.fondo)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        PantallaVox.values().forEach { pantalla ->
            val seleccionada = pantalla == pantallaActual
            val colorFondo = if (seleccionada) colores.primario else colores.varianteSuperficie
            val colorContenido = if (seleccionada) colores.textoSobreAcento else colores.textoPrincipal

            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 68.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(colorFondo)
                    .blancoOcular(
                        id = "tab_${pantalla.name.lowercase()}",
                        etiqueta = "Pestaña ${pantalla.titulo.lowercase()}",
                        capa = ControladorFijacionOcular.CAPA_PRINCIPAL,
                        radioEsquina = 8.dp,
                        alActivar = { alSeleccionarPantalla(pantalla) }
                    )
                    .clickable(
                        role = Role.Tab,
                        onClick = { alSeleccionarPantalla(pantalla) }
                    )
                    .semantics {
                        contentDescription = "Pestaña ${pantalla.titulo.lowercase()}"
                        selected = seleccionada
                    }
                    .padding(horizontal = 4.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = pantalla.icono,
                        contentDescription = null,
                        tint = colorContenido,
                        modifier = Modifier.size(26.dp)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = pantalla.titulo,
                        color = colorContenido,
                        fontSize = 11.5.sp.escalar(escalaBarra),
                        fontWeight = FontWeight.Bold,
                        letterSpacing = if (escalaBarra > 1.15f) 0.1.sp else 0.5.sp,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
