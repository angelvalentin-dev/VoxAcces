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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LibraryBooks
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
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
import com.voxaccess.app.eyetracking.ControladorFijacionOcular
import com.voxaccess.app.ui.components.EncabezadoVox
import com.voxaccess.app.ui.eyetracking.CapaCursorOcular
import com.voxaccess.app.ui.eyetracking.ControlesDesplazamientoOcular
import com.voxaccess.app.ui.eyetracking.LocalContextoOcular
import com.voxaccess.app.ui.eyetracking.blancoOcular
import com.voxaccess.app.ui.theme.TemaVox
import com.voxaccess.app.ui.theme.escalar
import com.voxaccess.app.ui.viewmodel.TipoErrorEntrada
import com.voxaccess.core.repository.EtapaCarga
import kotlinx.coroutines.launch

// Pantalla principal para capturar enlaces web, dictado o texto directo
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PantallaEntrada(
    cargando: Boolean,
    etapaCarga: EtapaCarga?,
    mensajeEstado: String,
    tipoErrorEntrada: TipoErrorEntrada,
    textoEntrada: String,
    urlDictadaPendiente: String?,
    hayArticuloGuardado: Boolean,
    alCambiarTextoEntrada: (String) -> Unit,
    alProcesarUrl: (String) -> Unit,
    alProcesarTextoDirecto: (String) -> Unit,
    alCancelarCarga: () -> Unit,
    alIniciarDictado: () -> Unit,
    alConfirmarDictado: () -> Unit,
    alDescartarDictado: () -> Unit,
    alAbrirArticuloGuardado: () -> Unit,
    alVibrarToque: () -> Unit,
    modificador: Modifier = Modifier
) {
    val contexto = LocalContext.current
    val colores = TemaVox.colores
    val escala = TemaVox.escalaTexto
    val ocularActivo = LocalContextoOcular.current?.activo == true
    val estadoDesplazamiento = rememberScrollState()
    val alcanceCorrutina = rememberCoroutineScope()
    var mostrarModalOpciones by remember { mutableStateOf(false) }
    var mostrarModalTextoDirecto by remember { mutableStateOf(false) }
    var textoDirectoTemporal by remember { mutableStateOf("") }

    // Lee el texto actual almacenado en el portapapeles del dispositivo
    fun leerPortapapeles(): String {
        val portapapeles = contexto.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val recorte = portapapeles.primaryClip
        return (if ((recorte?.itemCount ?: 0) > 0) recorte?.getItemAt(0)?.text?.toString() else null) ?: ""
    }

    val textoIndicador = when {
        !cargando -> "Listo para capturar"
        etapaCarga == EtapaCarga.VALIDANDO -> "Validando enlace..."
        etapaCarga == EtapaCarga.DESCARGANDO -> "Descargando artículo..."
        etapaCarga == EtapaCarga.EXTRAYENDO -> "Extrayendo contenido..."
        else -> "Procesando artículo..."
    }

    Column(
        modifier = modificador
            .fillMaxSize()
            .background(colores.fondo)
    ) {
        EncabezadoVox(subtitulo = "Entrada")

        // Controles oculares para desplazar la vista cuando excede la pantalla
        if (ocularActivo && estadoDesplazamiento.maxValue > 0) {
            ControlesDesplazamientoOcular(
                prefijoId = "entrada_scroll",
                puedeSubir = estadoDesplazamiento.value > 0,
                puedeBajar = estadoDesplazamiento.value < estadoDesplazamiento.maxValue,
                alSubir = {
                    alcanceCorrutina.launch {
                        estadoDesplazamiento.animateScrollTo((estadoDesplazamiento.value - 260).coerceAtLeast(0))
                    }
                },
                alBajar = {
                    alcanceCorrutina.launch {
                        estadoDesplazamiento.animateScrollTo((estadoDesplazamiento.value + 260).coerceAtMost(estadoDesplazamiento.maxValue))
                    }
                }
            )
        }

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = maxHeight)
                    .verticalScroll(estadoDesplazamiento)
                    .padding(bottom = 16.dp)
            ) {
                // Región viva que anuncia el estado actual por TalkBack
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

                // Tarjeta para confirmar o editar un enlace recién dictado
                if (!urlDictadaPendiente.isNullOrBlank() && !cargando) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(colores.superficie)
                            .then(
                                if (colores.esAltoContraste) {
                                    Modifier.border(1.5.dp, colores.bordeSuperficie, RoundedCornerShape(20.dp))
                                } else {
                                    Modifier
                                }
                            )
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Confirmar enlace dictado",
                            color = colores.primario,
                            fontSize = 18.sp.escalar(escala),
                            lineHeight = 24.sp.escalar(escala),
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.semantics { heading() }
                        )
                        OutlinedTextField(
                            value = textoEntrada,
                            onValueChange = alCambiarTextoEntrada,
                            textStyle = TextStyle(
                                fontSize = 16.sp.escalar(escala),
                                color = colores.textoPrincipal
                            ),
                            label = {
                                Text(
                                    text = "Dirección web editable",
                                    fontSize = 14.sp.escalar(escala)
                                )
                            },
                            singleLine = false,
                            maxLines = 3,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = colores.primario,
                                unfocusedBorderColor = if (colores.esAltoContraste) colores.bordeSuperficie else colores.varianteSuperficie,
                                focusedTextColor = colores.textoPrincipal,
                                unfocusedTextColor = colores.textoPrincipal,
                                focusedLabelColor = colores.primario,
                                unfocusedLabelColor = colores.textoSecundario,
                                cursorColor = colores.primario
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    alVibrarToque()
                                    alConfirmarDictado()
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
                                        id = "entrada_dictado_cargar",
                                        etiqueta = "Cargar enlace dictado",
                                        requiereDobleConfirmacion = true,
                                        descripcionConfirmacion = "Se descargará el enlace dictado: $textoEntrada",
                                        radioEsquina = 12.dp,
                                        alActivar = {
                                            alVibrarToque()
                                            alConfirmarDictado()
                                        }
                                    )
                            ) {
                                Text(
                                    text = "Cargar",
                                    fontSize = 16.sp.escalar(escala),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    alVibrarToque()
                                    alDescartarDictado()
                                    mostrarModalOpciones = true
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 52.dp)
                                    .blancoOcular(
                                        id = "entrada_dictado_editar",
                                        etiqueta = "Editar enlace dictado",
                                        radioEsquina = 12.dp,
                                        alActivar = {
                                            alVibrarToque()
                                            alDescartarDictado()
                                            mostrarModalOpciones = true
                                        }
                                    )
                            ) {
                                Text(
                                    text = "Editar",
                                    color = colores.textoPrincipal,
                                    fontSize = 16.sp.escalar(escala),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        if (ocularActivo) {
                            OutlinedButton(
                                onClick = {
                                    alVibrarToque()
                                    alDescartarDictado()
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 50.dp)
                                    .blancoOcular(
                                        id = "entrada_dictado_descartar",
                                        etiqueta = "Descartar dictado",
                                        radioEsquina = 12.dp,
                                        alActivar = {
                                            alVibrarToque()
                                            alDescartarDictado()
                                        }
                                    )
                            ) {
                                Text(
                                    text = "Descartar",
                                    color = colores.textoPrincipal,
                                    fontSize = 15.sp.escalar(escala),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                // Panel de acciones sugeridas cuando falla la carga anterior
                if (tipoErrorEntrada != TipoErrorEntrada.NINGUNO && !cargando) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(colores.superficie)
                            .then(
                                if (colores.esAltoContraste) {
                                    Modifier.border(1.5.dp, colores.bordeSuperficie, RoundedCornerShape(20.dp))
                                } else {
                                    Modifier
                                }
                            )
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Acciones sugeridas",
                            color = colores.primario,
                            fontSize = 16.sp.escalar(escala),
                            lineHeight = 22.sp.escalar(escala),
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.semantics { heading() }
                        )

                        if ((tipoErrorEntrada == TipoErrorEntrada.RED_O_SERVIDOR ||
                                tipoErrorEntrada == TipoErrorEntrada.CANCELADO) &&
                            textoEntrada.isNotBlank()
                        ) {
                            Button(
                                onClick = {
                                    alVibrarToque()
                                    alProcesarUrl(textoEntrada)
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colores.primario,
                                    contentColor = colores.textoSobreAcento
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .blancoOcular(
                                        id = "entrada_error_reintentar",
                                        etiqueta = "Reintentar descarga",
                                        requiereDobleConfirmacion = true,
                                        descripcionConfirmacion = "Se volverá a intentar cargar el enlace: $textoEntrada",
                                        radioEsquina = 12.dp,
                                        alActivar = {
                                            alVibrarToque()
                                            alProcesarUrl(textoEntrada)
                                        }
                                    )
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Reintentar", fontSize = 16.sp.escalar(escala), fontWeight = FontWeight.Bold)
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                alVibrarToque()
                                mostrarModalOpciones = true
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .blancoOcular(
                                    id = "entrada_error_editar",
                                    etiqueta = "Editar enlace",
                                    radioEsquina = 12.dp,
                                    alActivar = {
                                        alVibrarToque()
                                        mostrarModalOpciones = true
                                    }
                                )
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = null, tint = colores.textoPrincipal, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Editar enlace", color = colores.textoPrincipal, fontSize = 16.sp.escalar(escala), fontWeight = FontWeight.Bold)
                        }

                        if (tipoErrorEntrada == TipoErrorEntrada.BLOQUEO_O_JAVASCRIPT ||
                            tipoErrorEntrada == TipoErrorEntrada.URL_INVALIDA
                        ) {
                            Button(
                                onClick = {
                                    alVibrarToque()
                                    textoDirectoTemporal = leerPortapapeles()
                                    mostrarModalTextoDirecto = true
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colores.secundario,
                                    contentColor = colores.textoSobreAcento
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .blancoOcular(
                                        id = "entrada_error_pegar_texto",
                                        etiqueta = "Pegar texto directo",
                                        radioEsquina = 12.dp,
                                        alActivar = {
                                            alVibrarToque()
                                            textoDirectoTemporal = leerPortapapeles()
                                            mostrarModalTextoDirecto = true
                                        }
                                    )
                            ) {
                                Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Pegar texto", fontSize = 16.sp.escalar(escala), fontWeight = FontWeight.Bold)
                            }
                        }

                        if (hayArticuloGuardado) {
                            OutlinedButton(
                                onClick = {
                                    alVibrarToque()
                                    alAbrirArticuloGuardado()
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .blancoOcular(
                                        id = "entrada_error_abrir_guardado",
                                        etiqueta = "Abrir artículo guardado",
                                        radioEsquina = 12.dp,
                                        alActivar = {
                                            alVibrarToque()
                                            alAbrirArticuloGuardado()
                                        }
                                    )
                            ) {
                                Icon(Icons.Default.LibraryBooks, contentDescription = null, tint = colores.textoPrincipal, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Abrir artículo guardado", color = colores.textoPrincipal, fontSize = 16.sp.escalar(escala), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.weight(1f))
                Spacer(modifier = Modifier.height(16.dp))

                // Tarjeta principal amplia para abrir métodos de captura
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp)
                        .heightIn(min = 280.dp)
                        .clip(RoundedCornerShape(32.dp))
                        .background(colores.primario)
                        .blancoOcular(
                            id = "entrada_tarjeta_captura",
                            etiqueta = "Elegir método de entrada",
                            habilitado = !cargando,
                            radioEsquina = 32.dp,
                            alActivar = {
                                alVibrarToque()
                                mostrarModalOpciones = true
                            }
                        )
                        .clickable(
                            enabled = !cargando,
                            role = Role.Button,
                            onClickLabel = "Elegir cómo ingresar el enlace o texto",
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
                        Box(
                            modifier = Modifier
                                .size(80.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(colores.primarioResaltado.copy(alpha = 0.35f)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (cargando) {
                                CircularProgressIndicator(
                                    color = colores.textoSobreAcento,
                                    modifier = Modifier.size(44.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Mic,
                                    contentDescription = null,
                                    tint = colores.textoSobreAcento,
                                    modifier = Modifier.size(46.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(24.dp))

                        Text(
                            text = when {
                                cargando -> textoIndicador
                                ocularActivo -> "Toca o mira aquí para\ndictar o pegar enlace"
                                else -> "Toca para dictar\no pegar enlace"
                            },
                            color = colores.textoSobreAcento,
                            fontSize = 26.sp.escalar(escala),
                            fontWeight = FontWeight.Bold,
                            lineHeight = 34.sp.escalar(escala),
                            textAlign = TextAlign.Center
                        )
                    }
                }

                // Botón accesible para interrumpir la descarga activa
                if (cargando) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = {
                            alVibrarToque()
                            alCancelarCarga()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colores.varianteSuperficie,
                            contentColor = colores.textoPrincipal
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp)
                            .heightIn(min = 56.dp)
                            .blancoOcular(
                                id = "entrada_cancelar_carga",
                                etiqueta = "Cancelar carga",
                                radioEsquina = 14.dp,
                                alActivar = {
                                    alVibrarToque()
                                    alCancelarCarga()
                                }
                            )
                            .then(
                                if (colores.esAltoContraste) {
                                    Modifier.border(1.5.dp, colores.bordeSuperficie, RoundedCornerShape(14.dp))
                                } else {
                                    Modifier
                                }
                            )
                    ) {
                        Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Cancelar carga",
                            fontSize = 18.sp.escalar(escala),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                // Indicador visual del estado de preparación o carga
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
                        text = textoIndicador,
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

    // Hoja inferior con los métodos disponibles para ingresar contenido
    if (mostrarModalOpciones) {
        ModalBottomSheet(
            onDismissRequest = { mostrarModalOpciones = false },
            containerColor = colores.superficie,
            contentColor = colores.textoPrincipal
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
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

                    // Opción para cargar el enlace copiado en el portapapeles
                    Button(
                        onClick = {
                            alVibrarToque()
                            val textoPegado = leerPortapapeles()
                            mostrarModalOpciones = false
                            alProcesarUrl(textoPegado)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = colores.primario),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 60.dp)
                            .blancoOcular(
                                id = "modal_entrada_pegar_enlace",
                                etiqueta = "Cargar enlace del portapapeles",
                                capa = ControladorFijacionOcular.CAPA_MODAL,
                                requiereDobleConfirmacion = true,
                                descripcionConfirmacion = "Se descargará y abrirá un enlace nuevo desde tu portapapeles.",
                                radioEsquina = 12.dp,
                                alActivar = {
                                    alVibrarToque()
                                    val textoPegado = leerPortapapeles()
                                    mostrarModalOpciones = false
                                    alProcesarUrl(textoPegado)
                                }
                            )
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentPaste,
                            contentDescription = null,
                            tint = colores.textoSobreAcento,
                            modifier = Modifier.size(26.dp)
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

                    // Opción para dictar una dirección web por voz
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
                            .heightIn(min = 60.dp)
                            .blancoOcular(
                                id = "modal_entrada_dictar",
                                etiqueta = "Dictar enlace por voz",
                                capa = ControladorFijacionOcular.CAPA_MODAL,
                                radioEsquina = 12.dp,
                                alActivar = {
                                    alVibrarToque()
                                    mostrarModalOpciones = false
                                    alIniciarDictado()
                                }
                            )
                    ) {
                        Icon(
                            imageVector = Icons.Default.Mic,
                            contentDescription = null,
                            tint = colores.textoSobreAcento,
                            modifier = Modifier.size(26.dp)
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

                    // Opción para pegar y escuchar texto sin descarga web
                    OutlinedButton(
                        onClick = {
                            alVibrarToque()
                            mostrarModalOpciones = false
                            textoDirectoTemporal = leerPortapapeles()
                            mostrarModalTextoDirecto = true
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 60.dp)
                            .blancoOcular(
                                id = "modal_entrada_texto_directo",
                                etiqueta = "Pegar y leer texto directo",
                                capa = ControladorFijacionOcular.CAPA_MODAL,
                                radioEsquina = 12.dp,
                                alActivar = {
                                    alVibrarToque()
                                    mostrarModalOpciones = false
                                    textoDirectoTemporal = leerPortapapeles()
                                    mostrarModalTextoDirecto = true
                                }
                            )
                    ) {
                        Icon(
                            imageVector = Icons.Default.Description,
                            contentDescription = null,
                            tint = colores.textoPrincipal,
                            modifier = Modifier.size(26.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "Pegar y leer texto directo",
                            color = colores.textoPrincipal,
                            fontSize = 17.sp.escalar(escala),
                            lineHeight = 22.sp.escalar(escala),
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // Campo editable para ingresar o corregir un enlace manualmente
                    OutlinedTextField(
                        value = textoEntrada,
                        onValueChange = alCambiarTextoEntrada,
                        textStyle = TextStyle(
                            fontSize = 16.sp.escalar(escala),
                            color = colores.textoPrincipal
                        ),
                        label = {
                            Text(
                                text = "O escribir / editar enlace web:",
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
                                    if (textoEntrada.isNotBlank()) {
                                        alVibrarToque()
                                        mostrarModalOpciones = false
                                        alProcesarUrl(textoEntrada)
                                    }
                                },
                                modifier = Modifier.blancoOcular(
                                    id = "modal_entrada_enviar_escrito",
                                    etiqueta = "Cargar enlace escrito",
                                    capa = ControladorFijacionOcular.CAPA_MODAL,
                                    habilitado = textoEntrada.isNotBlank(),
                                    requiereDobleConfirmacion = true,
                                    descripcionConfirmacion = "Se cargará el enlace: $textoEntrada",
                                    radioEsquina = 12.dp,
                                    alActivar = {
                                        if (textoEntrada.isNotBlank()) {
                                            alVibrarToque()
                                            mostrarModalOpciones = false
                                            alProcesarUrl(textoEntrada)
                                        }
                                    }
                                )
                            ) {
                                Icon(Icons.Default.Send, contentDescription = "Cargar enlace", tint = colores.primario)
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (ocularActivo) {
                        OutlinedButton(
                            onClick = {
                                alVibrarToque()
                                mostrarModalOpciones = false
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .blancoOcular(
                                    id = "modal_entrada_cerrar",
                                    etiqueta = "Cerrar opciones",
                                    capa = ControladorFijacionOcular.CAPA_MODAL,
                                    radioEsquina = 12.dp,
                                    alActivar = {
                                        alVibrarToque()
                                        mostrarModalOpciones = false
                                    }
                                )
                        ) {
                            Icon(Icons.Default.Close, contentDescription = null, tint = colores.textoPrincipal)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Cerrar",
                                color = colores.textoPrincipal,
                                fontSize = 16.sp.escalar(escala),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                }

                CapaCursorOcular(modificador = Modifier.matchParentSize())
            }
        }
    }

    // Hoja inferior para pegar y escuchar texto sin conexión web
    if (mostrarModalTextoDirecto) {
        ModalBottomSheet(
            onDismissRequest = { mostrarModalTextoDirecto = false },
            containerColor = colores.superficie,
            contentColor = colores.textoPrincipal
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 24.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        text = "Pegar y leer texto directo",
                        fontSize = 20.sp.escalar(escala),
                        lineHeight = 26.sp.escalar(escala),
                        fontWeight = FontWeight.Bold,
                        color = colores.textoPrincipal,
                        modifier = Modifier.semantics { heading() }
                    )
                    Text(
                        text = "Útil para páginas que dependen de JavaScript o restringen la descarga automática.",
                        fontSize = 14.sp.escalar(escala),
                        lineHeight = 20.sp.escalar(escala),
                        color = colores.textoSecundario
                    )

                    if (ocularActivo) {
                        OutlinedButton(
                            onClick = {
                                alVibrarToque()
                                textoDirectoTemporal = leerPortapapeles()
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .blancoOcular(
                                    id = "modal_texto_actualizar_portapapeles",
                                    etiqueta = "Pegar desde portapapeles",
                                    capa = ControladorFijacionOcular.CAPA_MODAL,
                                    radioEsquina = 12.dp,
                                    alActivar = {
                                        alVibrarToque()
                                        textoDirectoTemporal = leerPortapapeles()
                                    }
                                )
                        ) {
                            Icon(Icons.Default.ContentPaste, contentDescription = null, tint = colores.primario)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Actualizar desde portapapeles",
                                color = colores.textoPrincipal,
                                fontSize = 15.sp.escalar(escala),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    OutlinedTextField(
                        value = textoDirectoTemporal,
                        onValueChange = { textoDirectoTemporal = it },
                        textStyle = TextStyle(
                            fontSize = 16.sp.escalar(escala),
                            color = colores.textoPrincipal
                        ),
                        label = {
                            Text("Contenido del artículo", fontSize = 14.sp.escalar(escala))
                        },
                        minLines = 5,
                        maxLines = 10,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colores.primario,
                            unfocusedBorderColor = if (colores.esAltoContraste) colores.bordeSuperficie else colores.varianteSuperficie,
                            focusedTextColor = colores.textoPrincipal,
                            unfocusedTextColor = colores.textoPrincipal,
                            focusedLabelColor = colores.primario,
                            unfocusedLabelColor = colores.textoSecundario,
                            cursorColor = colores.primario
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = {
                            if (textoDirectoTemporal.isNotBlank()) {
                                alVibrarToque()
                                mostrarModalTextoDirecto = false
                                alProcesarTextoDirecto(textoDirectoTemporal)
                            }
                        },
                        enabled = textoDirectoTemporal.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colores.primario,
                            contentColor = colores.textoSobreAcento
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .blancoOcular(
                                id = "modal_texto_leer_ahora",
                                etiqueta = "Leer texto ahora",
                                capa = ControladorFijacionOcular.CAPA_MODAL,
                                habilitado = textoDirectoTemporal.isNotBlank(),
                                requiereDobleConfirmacion = hayArticuloGuardado,
                                descripcionConfirmacion = "Se cargará el texto pegado y reemplazará el artículo abierto.",
                                radioEsquina = 12.dp,
                                alActivar = {
                                    if (textoDirectoTemporal.isNotBlank()) {
                                        alVibrarToque()
                                        mostrarModalTextoDirecto = false
                                        alProcesarTextoDirecto(textoDirectoTemporal)
                                    }
                                }
                            )
                    ) {
                        Text(
                            text = "Leer texto ahora",
                            fontSize = 17.sp.escalar(escala),
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (ocularActivo) {
                        OutlinedButton(
                            onClick = {
                                alVibrarToque()
                                mostrarModalTextoDirecto = false
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .blancoOcular(
                                    id = "modal_texto_cerrar",
                                    etiqueta = "Cerrar texto directo",
                                    capa = ControladorFijacionOcular.CAPA_MODAL,
                                    radioEsquina = 12.dp,
                                    alActivar = {
                                        alVibrarToque()
                                        mostrarModalTextoDirecto = false
                                    }
                                )
                        ) {
                            Icon(Icons.Default.Close, contentDescription = null, tint = colores.textoPrincipal)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Cerrar",
                                color = colores.textoPrincipal,
                                fontSize = 16.sp.escalar(escala),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                }

                CapaCursorOcular(modificador = Modifier.matchParentSize())
            }
        }
    }
}
