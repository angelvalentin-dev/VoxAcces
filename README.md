# VoxAccess

VoxAccess es una app de Android que convierte artículos web en audio. Le pasas un enlace, limpia el menú, los banners y el resto del ruido de la página, y te lee el texto oración por oración usando la voz del teléfono.

Complementa a TalkBack cuando quieres escuchar un texto largo con calma. Todo pasa en tu dispositivo: no pide cuenta ni manda tu historial, tus artículos o el video de la cámara a ningún servidor.

## Descargar (v2.0)

[Descargar VoxAccess v2.0 (APK)](https://github.com/angelvalentin-dev/VoxAcces/releases/download/v2.0/app-release.apk)

También puedes ver las notas completas en la [página del lanzamiento v2.0](https://github.com/angelvalentin-dev/VoxAcces/releases/tag/v2.0).

Requiere Android 8.0 o superior. Como se instala fuera de Google Play, Android te pedirá permitir la instalación desde fuentes externas para este archivo.

## Qué hace la app

### Captura de artículos
Puedes pegar una dirección desde el portapapeles, compartir un enlace directo desde Chrome o Firefox, o dictarlo por voz y revisarlo antes de descargarlo. Si una página depende de JavaScript o bloquea descargas automáticas, puedes copiar el texto y pegarlo directo en la app para escucharlo igual.

Antes de leer, VoxAccess busca el contenido principal usando metadatos JSON-LD y limpieza tipo Readability. Cuando encuentra tablas de datos (incluso con celdas combinadas), las convierte en texto secuencial que tiene sentido al escucharse. También respeta `robots.txt`, exige HTTPS y bloquea redirecciones hacia direcciones privadas o locales.

### Reproductor y lectura por oraciones
El texto se divide en oraciones cuidando abreviaturas, fechas, decimales y siglas para no cortar frases a la mitad. Desde la pantalla, la notificación o tus audífonos (gracias a Media3) puedes pausar, cambiar de oración, abrir la lista completa del artículo para saltar a un punto específico o mover la velocidad entre 0.75x y 2.5x. Si cierras la app, recuerda en qué oración te quedaste.

### Accesibilidad visual y TalkBack
La interfaz está armada con botones grandes, acciones personalizadas para TalkBack y vibración controlada (si TalkBack ya está vibrando al explorar, VoxAccess evita duplicarlo). Desde Ajustes puedes activar el modo de alto contraste sobre fondo negro puro, subir el tamaño de letra hasta el 200% y escuchar una muestra de cada voz instalada antes de cambiarla.

### Seguimiento ocular local (sin manos)
Si activas el seguimiento ocular en Ajustes, puedes manejar toda la aplicación con la mirada usando la cámara frontal. El reconocimiento corre 100% en el teléfono con CameraX y MediaPipe Face Landmarker; nunca se graba ni se transmite video.

Funciona con un puntero y un anillo de progreso que activa botones al mantener la mirada fija entre 600 y 800 ms. En el reproductor, mirar hacia los costados cambia de oración mientras el centro queda libre para leer sin activar nada por accidente, y si apartas la vista de la pantalla el audio se pausa solo hasta que vuelves a mirar. Para evitar clics accidentales en acciones delicadas (como borrar artículos guardados o cargar un enlace nuevo), pide una segunda señal: un parpadeo largo de medio segundo, decir "Confirmar" o usar un pulsador externo. Incluye calibración rápida de 5 puntos y un tutorial con práctica en vivo.

## Cómo empezar

1. Abre VoxAccess o comparte un artículo desde tu navegador.
2. Espera a que termine de extraer el texto; la lectura arranca en el reproductor.
3. Controla la lectura desde los botones en pantalla, los gestos táctiles, tus audífonos, TalkBack o la mirada.
4. Entra a **Ajustes** si quieres cambiar la voz, la velocidad inicial, el contraste, el tamaño de texto o encender el seguimiento ocular.

## Requisitos

- Android 8.0 (API 26) o superior.
- Motor de texto a voz de Android (viene preinstalado en el sistema).
- Conexión a internet para descargar enlaces (los artículos guardados y el audio funcionan sin conexión).
- Cámara frontal opcional, solo si activas el seguimiento ocular.

## Compilar desde el código fuente

```bash
git clone https://github.com/angelvalentin-dev/VoxAcces.git
cd VoxAcces
./gradlew :app:assembleDebug
```

Para correr las pruebas unitarias de ambos módulos:

```bash
./gradlew :core:test :app:testDebugUnitTest
```
