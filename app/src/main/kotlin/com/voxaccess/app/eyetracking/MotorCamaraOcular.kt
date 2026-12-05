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

// Motor local de visión con cámara frontal y detección facial MediaPipe
class MotorCamaraOcular(
    private val contexto: Context,
    private val alRecibirMuestra: (MuestraFacial) -> Unit,
    private val alCambiarEstadoMotor: (EstadoMotorOcular, String?) -> Unit
) {

    // Recursos activos del hilo de análisis, proveedor de cámara y detector
    private var ejecutorAnalisis: ExecutorService? = null
    private var proveedorCamara: ProcessCameraProvider? = null
    private var detectorFacial: FaceLandmarker? = null

    // Banderas atómicas para controlar ejecución y evitar solapamiento de fotogramas
    private val activo = AtomicBoolean(false)
    private val fotogramaEnCurso = AtomicBoolean(false)

    // Comprueba si la aplicación dispone del permiso de cámara frontal
    fun tienePermisoCamara(): Boolean {
        return ContextCompat.checkSelfPermission(
            contexto,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
    }

    // Inicializa el detector facial y enlaza la cámara al ciclo de vida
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

    // Libera la cámara, cierra el detector facial y detiene el hilo auxiliar
    fun detener() {
        if (!activo.getAndSet(false)) return
        fotogramaEnCurso.set(false)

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

    // Carga el modelo local de puntos faciales en modo de flujo continuo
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
                    fotogramaEnCurso.set(false)
                    if (!activo.get()) return@setResultListener
                    procesarResultadoMediaPipe(resultado)
                }
                .setErrorListener { error ->
                    fotogramaEnCurso.set(false)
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

    // Configura CameraX para analizar fotogramas de la cámara frontal en memoria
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

                analisis.setAnalyzer(ejecutor) { imagenCamara ->
                    analizarFotograma(imagenCamara)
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

    // Convierte cada fotograma entrante, lo orienta y lo envía al detector
    private fun analizarFotograma(imagenCamara: ImageProxy) {
        val detector = detectorFacial
        if (!activo.get() || detector == null || !fotogramaEnCurso.compareAndSet(false, true)) {
            imagenCamara.close()
            return
        }

        try {
            val mapaBitsBase = imagenCamara.toBitmap()
            val rotacion = imagenCamara.imageInfo.rotationDegrees
            val mapaBitsOrientado = orientarYEspejearFrontal(mapaBitsBase, rotacion)
            if (mapaBitsOrientado !== mapaBitsBase) {
                mapaBitsBase.recycle()
            }

            val imagenMediaPipe = BitmapImageBuilder(mapaBitsOrientado).build()
            val marcaTiempo = SystemClock.uptimeMillis()
            detector.detectAsync(imagenMediaPipe, marcaTiempo)
        } catch (_: Exception) {
            fotogramaEnCurso.set(false)
        } finally {
            imagenCamara.close()
        }
    }

    // Rota, espejea horizontalmente y reduce el mapa de bits para inferencia ágil
    private fun orientarYEspejearFrontal(origen: Bitmap, rotacionGrados: Int): Bitmap {
        val matriz = Matrix().apply {
            if (rotacionGrados != 0) {
                postRotate(rotacionGrados.toFloat())
            }
            // Espejea horizontalmente para alinear el movimiento ocular con la pantalla
            postScale(-1f, 1f)
        }
        // Reduce la resolución para agilizar la detección y ahorrar batería
        val anchoMaximo = 320f
        val escala = (anchoMaximo / maxOf(origen.width, origen.height).coerceAtLeast(1)).coerceAtMost(1f)
        if (escala < 1f) {
            matriz.postScale(escala, escala)
        }
        return Bitmap.createBitmap(origen, 0, 0, origen.width, origen.height, matriz, true)
    }

    // Extrae iris, gestos oculares, orientación de cabeza y cierre de párpados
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

        // Extrae las puntuaciones de gestos faciales entregadas por MediaPipe
        val mapaGestos = HashMap<String, Float>(64)
        resultado.faceBlendshapes().ifPresent { listas ->
            if (listas.isNotEmpty()) {
                listas[0].forEach { categoria ->
                    mapaGestos[categoria.categoryName()] = categoria.score()
                }
            }
        }

        val cierreIzq = mapaGestos["eyeBlinkLeft"] ?: calcularCierrePorPuntosFaciales(puntos, esIzquierdo = true)
        val cierreDer = mapaGestos["eyeBlinkRight"] ?: calcularCierrePorPuntosFaciales(puntos, esIzquierdo = false)

        // Combina los gestos de dirección ocular sobre la imagen espejeada
        val mirarIzq = ((mapaGestos["eyeLookOutLeft"] ?: 0f) + (mapaGestos["eyeLookInRight"] ?: 0f)) * 0.5f
        val mirarDer = ((mapaGestos["eyeLookInLeft"] ?: 0f) + (mapaGestos["eyeLookOutRight"] ?: 0f)) * 0.5f
        val mirarArriba = ((mapaGestos["eyeLookUpLeft"] ?: 0f) + (mapaGestos["eyeLookUpRight"] ?: 0f)) * 0.5f
        val mirarAbajo = ((mapaGestos["eyeLookDownLeft"] ?: 0f) + (mapaGestos["eyeLookDownRight"] ?: 0f)) * 0.5f

        val gestoMiradaX = (mirarDer - mirarIzq).coerceIn(-1f, 1f)
        val gestoMiradaY = (mirarAbajo - mirarArriba).coerceIn(-1f, 1f)

        // Calcula la posición relativa del iris dentro de cada órbita ocular
        var irisX = 0f
        var irisY = 0f
        if (puntos.size >= 478) {
            val izq = calcularProporcionIris(
                irisX = puntos[468].x(),
                irisY = puntos[468].y(),
                externoX = puntos[33].x(),
                internoX = puntos[133].x(),
                superiorY = puntos[159].y(),
                inferiorY = puntos[145].y()
            )
            val der = calcularProporcionIris(
                irisX = puntos[473].x(),
                irisY = puntos[473].y(),
                externoX = puntos[362].x(),
                internoX = puntos[263].x(),
                superiorY = puntos[386].y(),
                inferiorY = puntos[374].y()
            )
            irisX = ((izq.first + der.first) * 0.5f).coerceIn(-1f, 1f)
            irisY = ((izq.second + der.second) * 0.5f).coerceIn(-1f, 1f)
        }

        // Estima giro horizontal e inclinación vertical de la cabeza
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
        // Compensa el ligero desplazamiento vertical natural de la nariz
        val giroCabezaY = ((((nariz.y() - centroCaraY) / (altoRostro * 0.5f)) - 0.04f) * 1.65f).coerceIn(-1f, 1f)

        alRecibirMuestra(
            MuestraFacial(
                marcaTiempoMs = ahora,
                rostroDetectado = true,
                irisX = irisX,
                irisY = irisY,
                gestoMiradaX = gestoMiradaX,
                gestoMiradaY = gestoMiradaY,
                giroCabezaX = giroCabezaX,
                giroCabezaY = giroCabezaY,
                cierreOjoIzquierdo = cierreIzq.coerceIn(0f, 1f),
                cierreOjoDerecho = cierreDer.coerceIn(0f, 1f)
            )
        )
    }

    // Normaliza la posición del iris entre las comisuras y párpados del ojo
    private fun calcularProporcionIris(
        irisX: Float,
        irisY: Float,
        externoX: Float,
        internoX: Float,
        superiorY: Float,
        inferiorY: Float
    ): Pair<Float, Float> {
        val minimoX = minOf(externoX, internoX)
        val maximoX = maxOf(externoX, internoX)
        val anchoOjo = (maximoX - minimoX).coerceAtLeast(0.005f)
        val proporcionX = (((irisX - minimoX) / anchoOjo) - 0.5f) * 2.4f

        val minimoY = minOf(superiorY, inferiorY)
        val maximoY = maxOf(superiorY, inferiorY)
        val altoOjo = (maximoY - minimoY).coerceAtLeast(0.004f)
        val proporcionY = (((irisY - minimoY) / altoOjo) - 0.5f) * 2.0f

        return proporcionX.coerceIn(-1f, 1f) to proporcionY.coerceIn(-1f, 1f)
    }

    // Calcula el grado de cierre ocular mediante la geometría de puntos faciales
    private fun calcularCierrePorPuntosFaciales(
        puntos: List<com.google.mediapipe.tasks.components.containers.NormalizedLandmark>,
        esIzquierdo: Boolean
    ): Float {
        if (puntos.size < 400) return 0f
        val (superior, inferior, izquierdo, derecho) = if (esIzquierdo) {
            listOf(puntos[159], puntos[145], puntos[33], puntos[133])
        } else {
            listOf(puntos[386], puntos[374], puntos[362], puntos[263])
        }
        val apertura = kotlin.math.abs(inferior.y() - superior.y())
        val ancho = kotlin.math.abs(derecho.x() - izquierdo.x()).coerceAtLeast(0.01f)
        val relacionApertura = apertura / ancho
        // Convierte la relación de apertura en un cierre normalizado
        return (1f - ((relacionApertura - 0.10f) / 0.16f)).coerceIn(0f, 1f)
    }

    companion object {
        // Ruta del modelo local de puntos faciales empaquetado en recursos
        const val RUTA_MODELO_LOCAL = "face_landmarker.task"
    }
}
