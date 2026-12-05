package com.voxaccess.app.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voxaccess.app.R
import com.voxaccess.app.ui.theme.TemaVox
import com.voxaccess.app.ui.theme.escalar

// Dibuja el encabezado superior con logotipo y nombre de la sección actual
@Composable
fun EncabezadoVox(
    subtitulo: String,
    modificador: Modifier = Modifier
) {
    val colores = TemaVox.colores
    val escalaBarra = TemaVox.escalaBarra

    Row(
        modifier = modificador
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 16.dp)
            .semantics { heading() },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            painter = painterResource(id = R.drawable.ic_logo),
            contentDescription = "Logotipo de VoxAccess",
            modifier = Modifier
                .height(36.dp)
                .width(62.dp),
            contentScale = ContentScale.Fit
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column {
            Text(
                text = "VOXACCESS",
                color = colores.textoPrincipal,
                fontSize = 18.sp.escalar(escalaBarra),
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
            Text(
                text = subtitulo,
                color = colores.primario,
                fontSize = 14.sp.escalar(escalaBarra),
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
