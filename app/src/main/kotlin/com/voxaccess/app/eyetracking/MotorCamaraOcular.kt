package com.voxaccess.app.eyetracking

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.SystemClock
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarkerResult
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Motor de visión por computadora 100% local con CameraX + MediaPipe Face Landmarker.
 * Procesa exclusivamente frames en memoria de la cámara frontal sin grabar ni transmitir video.
 */
class MotorCamaraOcular(
    private val contexto: Context,
    private val alRecibirMuestra: (MuestraFacial) -> Unit,
    private val alCambiarEstadoMotor: (EstadoMotorOcular, String?) -> Unit
) {

    private var ejecutorAnalisis: ExecutorService? = null
    private var proveedorCamara: ProcessCameraProvider? = null
    private var detectorFacial: FaceLandmarker? = null

    private val activo = AtomicBoolean(false)
    private val frameEnCurso = AtomicBoolean(false)

    fun tienePermisoCamara(): Boolean {
        return ContextCompat.checkSelfPermission(
            contexto,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun iniciar(propietarioCicloVida: LifecycleOwner) {
        if (!tienePermisoCamara()) {
            alCambiarEstadoMotor(
                EstadoMotorOcular.SIN_PERMISO,
                "Se necesita permiso de cámara frontal para el seguimiento ocular."
            )
            return
        }
        if (activo.getAndSet(true)) return

        alCambiarEstadoMotor(EstadoMotorOcular.INICIANDO, null)

        val ejecutor = Executors.newSingleThreadExecutor()
        ejecutorAnalisis = ejecutor

        ejecutor.execute {
            val inicializado = inicializarDetectorFacial()
            if (!inicializado || !activo.get()) {
                return@execute
            }

            ContextCompat.getMainExecutor(contexto).execute {
                if (!activo.get()) return@execute
                vincularCamaraFrontal(propietarioCicloVida, ejecutor)
            }
        }
    }

    fun detener() {
        if (!activo.getAndSet(false)) return
        frameEnCurso.set(false)

        ContextCompat.getMainExecutor(contexto).execute {
            runCatching { proveedorCamara?.unbindAll() }
            proveedorCamara = null
        }

        val ejecutorAnterior = ejecutorAnalisis
        ejecutorAnalisis = null
        ejecutorAnterior?.execute {
            runCatching { detectorFacial?.close() }
            detectorFacial = null
            ejecutorAnterior.shutdown()
        }

        alCambiarEstadoMotor(EstadoMotorOcular.INACTIVO, null)
    }

    private fun inicializarDetectorFacial(): Boolean {
        return try {
            val opcionesBase = BaseOptions.builder()
                .setModelAssetPath(RUTA_MODELO_LOCAL)
                .build()

            val opciones = FaceLandmarker.FaceLandmarkerOptions.builder()
                .setBaseOptions(opcionesBase)
                .setRunningMode(RunningMode.LIVE_STREAM)
                .setNumFaces(1)
                .setMinFaceDetectionConfidence(0.45f)
                .setMinFacePresenceConfidence(0.45f)
                .setMinTrackingConfidence(0.45f)
                .setOutputFaceBlendshapes(true)
                .setResultListener { resultado, _ ->
                    frameEnCurso.set(false)
                    if (!activo.get()) return@setResultListener
                    procesarResultadoMediaPipe(resultado)
                }
                .setErrorListener { error ->
                    frameEnCurso.set(false)
                    if (!activo.get()) return@setErrorListener
                    alCambiarEstadoMotor(
                        EstadoMotorOcular.ERROR,
                        error.message ?: "Error al analizar la cámara frontal."
                    )
                }
                .build()

            detectorFacial = FaceLandmarker.createFromOptions(contexto, opciones)
            true
        } catch (error: Exception) {
            activo.set(false)
            alCambiarEstadoMotor(
                EstadoMotorOcular.ERROR,
                "No se pudo iniciar MediaPipe Face Landmarker: ${error.message ?: "error desconocido"}"
            )
            false
        }
    }

    private fun vincularCamaraFrontal(
        propietarioCicloVida: LifecycleOwner,
        ejecutor: ExecutorService
    ) {
        val futuroProveedor = ProcessCameraProvider.getInstance(contexto)
        futuroProveedor.addListener({
            if (!activo.get()) return@addListener
            try {
                val proveedor = futuroProveedor.get()
                proveedorCamara = proveedor

                val analisis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                    .build()

                analisis.setAnalyzer(ejecutor) { imagenProxy ->
                    analizarFrame(imagenProxy)
                }

                val selectorFrontal = if (proveedor.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)) {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                } else {
                    CameraSelector.DEFAULT_BACK_CAMERA
                }

                proveedor.unbindAll()
                proveedor.bindToLifecycle(propietarioCicloVida, selectorFrontal, analisis)
                alCambiarEstadoMotor(EstadoMotorOcular.SIN_ROSTRO, null)
            } catch (error: Exception) {
                activo.set(false)
                alCambiarEstadoMotor(
                    EstadoMotorOcular.ERROR,
                    "No se pudo acceder a la cámara frontal: ${error.message ?: "dispositivo ocupado"}"
                )
            }
        }, ContextCompat.getMainExecutor(contexto))
    }

    private fun analizarFrame(imagenProxy: ImageProxy) {
        val detector = detectorFacial
        if (!activo.get() || detector == null || !frameEnCurso.compareAndSet(false, true)) {
            imagenProxy.close()
            return
        }

        try {
            val bitmapBase = imagenProxy.toBitmap()
            val rotacion = imagenProxy.imageInfo.rotationDegrees
            val bitmapOrientado = orientarYEspejearFrontal(bitmapBase, rotacion)
            if (bitmapOrientado !== bitmapBase) {
                bitmapBase.recycle()
            }

            val imagenMp = BitmapImageBuilder(bitmapOrientado).build()
            val marcaTiempo = SystemClock.uptimeMillis()
            detector.detectAsync(imagenMp, marcaTiempo)
        } catch (_: Exception) {
            frameEnCurso.set(false)
        } finally {
            imagenProxy.close()
        }
    }

    private fun orientarYEspejearFrontal(origen: Bitmap, rotacionGrados: Int): Bitmap {
        val matriz = Matrix().apply {
            if (rotacionGrados != 0) {
                postRotate(rotacionGrados.toFloat())
            }
            // Espejo horizontal natural de cámara frontal (mirar a la izquierda -> cursor a la izquierda)
            postScale(-1f, 1f)
        }
        // Reducir resolución para inferencia rápida (~25-30 FPS con bajo consumo de batería)
        val anchoMax = 320f
        val escala = (anchoMax / maxOf(origen.width, origen.height).coerceAtLeast(1)).coerceAtMost(1f)
        if (escala < 1f) {
            matriz.postScale(escala, escala)
        }
        return Bitmap.createBitmap(origen, 0, 0, origen.width, origen.height, matriz, true)
    }

    private fun procesarResultadoMediaPipe(resultado: FaceLandmarkerResult) {
        val ahora = SystemClock.uptimeMillis()
        val rostros = resultado.faceLandmarks()
        if (rostros.isEmpty()) {
            alCambiarEstadoMotor(EstadoMotorOcular.SIN_ROSTRO, null)
            alRecibirMuestra(MuestraFacial(marcaTiempoMs = ahora, rostroDetectado = false))
            return
        }

        alCambiarEstadoMotor(EstadoMotorOcular.ROSTRO_DETECTADO, null)
        val puntos = rostros[0]

        // 1. Extraer blendshapes de MediaPipe (ojos y parpadeo)
        val mapaBlend = HashMap<String, Float>(64)
        resultado.faceBlendshapes().ifPresent { listas ->
            if (listas.isNotEmpty()) {
                listas[0].forEach { categoria ->
                    mapaBlend[categoria.categoryName()] = categoria.score()
                }
            }
        }

        val cierreIzq = mapaBlend["eyeBlinkLeft"] ?: calcularCierrePorLandmarks(puntos, esIzquierdo = true)
        val cierreDer = mapaBlend["eyeBlinkRight"] ?: calcularCierrePorLandmarks(puntos, esIzquierdo = false)

        // Blendshapes de dirección de mirada (en imagen espejeada)
        val mirarIzq = ((mapaBlend["eyeLookOutLeft"] ?: 0f) + (mapaBlend["eyeLookInRight"] ?: 0f)) * 0.5f
        val mirarDer = ((mapaBlend["eyeLookInLeft"] ?: 0f) + (mapaBlend["eyeLookOutRight"] ?: 0f)) * 0.5f
        val mirarArriba = ((mapaBlend["eyeLookUpLeft"] ?: 0f) + (mapaBlend["eyeLookUpRight"] ?: 0f)) * 0.5f
        val mirarAbajo = ((mapaBlend["eyeLookDownLeft"] ?: 0f) + (mapaBlend["eyeLookDownRight"] ?: 0f)) * 0.5f

        val blendMiradaX = (mirarDer - mirarIzq).coerceIn(-1f, 1f)
        val blendMiradaY = (mirarAbajo - mirarArriba).coerceIn(-1f, 1f)

        // 2. Posición relativa del iris respecto a las comisuras y párpados (landmarks 468..477)
        var irisX = 0f
        var irisY = 0f
        if (puntos.size >= 478) {
            val izq = calcularRatioIris(
                irisX = puntos[468].x(),
                irisY = puntos[468].y(),
                extX = puntos[33].x(),
                intX = puntos[133].x(),
                supY = puntos[159].y(),
                infY = puntos[145].y()
            )
            val der = calcularRatioIris(
                irisX = puntos[473].x(),
                irisY = puntos[473].y(),
                extX = puntos[362].x(),
                intX = puntos[263].x(),
                supY = puntos[386].y(),
                infY = puntos[374].y()
            )
            irisX = ((izq.first + der.first) * 0.5f).coerceIn(-1f, 1f)
            irisY = ((izq.second + der.second) * 0.5f).coerceIn(-1f, 1f)
        }

        // 3. Estimación robusta de orientación de cabeza (yaw y pitch) usando nariz, mejillas, frente y mentón
        val nariz = puntos[1]
        val bordeIzq = puntos[234]
        val bordeDer = puntos[454]
        val frente = puntos[10]
        val menton = puntos[152]

        val anchoRostro = kotlin.math.abs(bordeDer.x() - bordeIzq.x()).coerceAtLeast(0.05f)
        val centroCaraX = (bordeIzq.x() + bordeDer.x()) * 0.5f
        val giroCabezaX = (((nariz.x() - centroCaraX) / (anchoRostro * 0.5f)) * 1.45f).coerceIn(-1f, 1f)

        val altoRostro = kotlin.math.abs(menton.y() - frente.y()).coerceAtLeast(0.05f)
        val centroCaraY = (frente.y() + menton.y()) * 0.5f
        // La nariz en postura neutra se ubica ligeramente abajo del centro geométrico (offset ~0.04)
        val giroCabezaY = ((((nariz.y() - centroCaraY) / (altoRostro * 0.5f)) - 0.04f) * 1.65f).coerceIn(-1f, 1f)

        alRecibirMuestra(
            MuestraFacial(
                marcaTiempoMs = ahora,
                rostroDetectado = true,
                irisX = irisX,
                irisY = irisY,
                blendMiradaX = blendMiradaX,
                blendMiradaY = blendMiradaY,
                giroCabezaX = giroCabezaX,
                giroCabezaY = giroCabezaY,
                cierreOjoIzquierdo = cierreIzq.coerceIn(0f, 1f),
                cierreOjoDerecho = cierreDer.coerceIn(0f, 1f)
            )
        )
    }

    private fun calcularRatioIris(
        irisX: Float,
        irisY: Float,
        extX: Float,
        intX: Float,
        supY: Float,
        infY: Float
    ): Pair<Float, Float> {
        val minX = minOf(extX, intX)
        val maxX = maxOf(extX, intX)
        val anchoOjo = (maxX - minX).coerceAtLeast(0.005f)
        val ratioX = (((irisX - minX) / anchoOjo) - 0.5f) * 2.4f

        val minY = minOf(supY, infY)
        val maxY = maxOf(supY, infY)
        val altoOjo = (maxY - minY).coerceAtLeast(0.004f)
        val ratioY = (((irisY - minY) / altoOjo) - 0.5f) * 2.0f

        return ratioX.coerceIn(-1f, 1f) to ratioY.coerceIn(-1f, 1f)
    }

    private fun calcularCierrePorLandmarks(
        puntos: List<com.google.mediapipe.tasks.components.containers.NormalizedLandmark>,
        esIzquierdo: Boolean
    ): Float {
        if (puntos.size < 400) return 0f
        val (sup, inf, izq, der) = if (esIzquierdo) {
            listOf(puntos[159], puntos[145], puntos[33], puntos[133])
        } else {
            listOf(puntos[386], puntos[374], puntos[362], puntos[263])
        }
        val apertura = kotlin.math.abs(inf.y() - sup.y())
        val ancho = kotlin.math.abs(der.x() - izq.x()).coerceAtLeast(0.01f)
        val ear = apertura / ancho
        // EAR típico abierto ~0.26+, cerrado < 0.14
        return (1f - ((ear - 0.10f) / 0.16f)).coerceIn(0f, 1f)
    }

    companion object {
        const val RUTA_MODELO_LOCAL = "face_landmarker.task"
    }
}
