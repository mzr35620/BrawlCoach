
package com.example.brawlcoach

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.util.DisplayMetrics
import android.view.WindowManager
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.util.concurrent.Executors

class BrawlCaptureService : Service() {

    companion object {
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_DATA = "capture_data"

        const val ACTION_STATUS =
            "com.example.brawlcoach.CAPTURE_STATUS"

        const val EXTRA_STATUS = "status"
        const val EXTRA_MODE = "detected_mode"
        const val EXTRA_MAP = "detected_map"
        const val EXTRA_DETECTED_TEXT = "detected_text"
        const val EXTRA_GRID_IMAGE_PATH = "grid_image_path"
        const val EXTRA_CLEAN_IMAGE_PATH = "clean_image_path"

        private const val CHANNEL_ID = "brawl_capture"
        private const val NOTIFICATION_ID = 2002
        private const val OCR_INTERVAL_MS = 1000L
    }

    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null

    @Volatile
    private var captureActive = false

    @Volatile
    private var frameReceived = false

    @Volatile
    private var gridDiagnosticSent = false

    private var ocrInProgress = false
    private var lastOcrTime = 0L
    private var captureStartTime = 0L

    private val frameLock = Any()

    private val analysisExecutor =
        Executors.newSingleThreadExecutor()

    override fun onBind(intent: Intent?): IBinder? = null

    private fun sendStatus(
        message: String,
        mode: String? = null,
        map: String? = null,
        detectedText: String? = null,
        gridImagePath: String? = null,
        cleanImagePath: String? = null
    ) {
        val intent = Intent(ACTION_STATUS).apply {
            setPackage(packageName)
            putExtra(EXTRA_STATUS, message)
            putExtra(EXTRA_MODE, mode ?: "")
            putExtra(EXTRA_MAP, map ?: "")
            putExtra(EXTRA_DETECTED_TEXT, detectedText ?: "")
            putExtra(EXTRA_GRID_IMAGE_PATH, gridImagePath ?: "")
            putExtra(EXTRA_CLEAN_IMAGE_PATH, cleanImagePath ?: "")
        }

        sendBroadcast(intent)
    }

    private fun tryStartAnalysis(): Boolean {
        synchronized(frameLock) {
            val now = SystemClock.elapsedRealtime()

            if (!captureActive ||
                ocrInProgress ||
                now - lastOcrTime < OCR_INTERVAL_MS
            ) {
                return false
            }

            ocrInProgress = true
            lastOcrTime = now
            return true
        }
    }

    private fun finishAnalysis(bitmap: Bitmap?) {
        if (bitmap != null && !bitmap.isRecycled) {
            bitmap.recycle()
        }

        synchronized(frameLock) {
            ocrInProgress = false
        }
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int
    ): Int {

        if (intent == null) {
            stopSelf()
            return START_NOT_STICKY
        }

        val resultCode = intent.getIntExtra(
            EXTRA_RESULT_CODE,
            Activity.RESULT_CANCELED
        )

        @Suppress("DEPRECATION")
        val data = intent.getParcelableExtra<Intent>(EXTRA_DATA)

        if (resultCode != Activity.RESULT_OK || data == null) {
            sendStatus("Autorisation de capture invalide.")
            stopSelf()
            return START_NOT_STICKY
        }

        createNotificationChannel()

        val notification = Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("Brawl Coach")
            .setContentText("Analyse visuelle de Brawl Stars")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        try {
            val manager = getSystemService(
                Context.MEDIA_PROJECTION_SERVICE
            ) as MediaProjectionManager

            projection = manager.getMediaProjection(resultCode, data)

            projection?.registerCallback(
                object : MediaProjection.Callback() {
                    override fun onStop() {
                        releaseResources()
                        sendStatus("Capture arrêtée.")
                        stopSelf()
                    }
                },
                null
            )

            startCapture()

        } catch (e: Exception) {
            sendStatus("Erreur de capture : ${e.message}")
            stopCapture()
            stopSelf()
        }

        return START_NOT_STICKY
    }

    private fun startCapture() {

        val metrics = DisplayMetrics()

        @Suppress("DEPRECATION")
        val windowManager =
            getSystemService(Context.WINDOW_SERVICE) as WindowManager

        @Suppress("DEPRECATION")
        windowManager.defaultDisplay.getRealMetrics(metrics)

        if (metrics.widthPixels <= 0 ||
            metrics.heightPixels <= 0
        ) {
            sendStatus("Dimensions de l'écran invalides.")
            stopSelf()
            return
        }

        frameReceived = false
        gridDiagnosticSent = false
        captureStartTime = SystemClock.elapsedRealtime()
        captureActive = true

        synchronized(frameLock) {
            ocrInProgress = false
            lastOcrTime = 0L
        }

        imageReader = ImageReader.newInstance(
            metrics.widthPixels,
            metrics.heightPixels,
            PixelFormat.RGBA_8888,
            2
        )

        imageReader?.setOnImageAvailableListener({ reader ->

            var image: Image? = null

            try {
                image = reader.acquireLatestImage()

                if (image != null && captureActive) {

                    if (tryStartAnalysis()) {

                        val bitmap = imageToBitmap(image)

                        if (bitmap != null) {

                            if (!frameReceived) {
                                frameReceived = true

                                sendStatus(
                                    "Image reçue. Analyse visuelle active."
                                )
                            }

                            analyzeFrame(bitmap)

                        } else {
                            finishAnalysis(null)

                            sendStatus(
                                "Image reçue mais conversion impossible."
                            )
                        }
                    }
                }

            } catch (e: Exception) {

                finishAnalysis(null)

                if (captureActive) {
                    sendStatus("Erreur de lecture de l'image.")
                }

            } finally {
                image?.close()
            }

        }, null)

        virtualDisplay = projection?.createVirtualDisplay(
            "BrawlCoachCapture",
            metrics.widthPixels,
            metrics.heightPixels,
            metrics.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            imageReader?.surface,
            null,
            null
        )

        if (virtualDisplay != null) {
            sendStatus(
                "Capture démarrée. En attente de Brawl Stars."
            )
        } else {
            sendStatus("Impossible de démarrer la capture.")
            stopCapture()
            stopSelf()
        }
    }

    private fun saveGridDebugImage(bitmap: Bitmap): String? {

        var overlay: Bitmap? = null

        return try {
            overlay = DraftGridDetector.drawDebugOverlay(bitmap)

            val file = File(cacheDir, "draft_grid_debug.png")

            FileOutputStream(file).use { output ->
                overlay.compress(
                    Bitmap.CompressFormat.PNG,
                    100,
                    output
                )
            }

            file.absolutePath

        } catch (e: Exception) {
            null

        } finally {
            if (overlay != null &&
                overlay !== bitmap &&
                !overlay.isRecycled
            ) {
                overlay.recycle()
            }
        }
    }

    
private fun saveCleanGridImage(bitmap: Bitmap): String? {
    return try {
        val file = File(
            cacheDir,
            "draft_frame_${SystemClock.elapsedRealtime()}.png"
        )

        FileOutputStream(file).use { output ->
            bitmap.compress(
                Bitmap.CompressFormat.PNG,
                100,
                output
            )
        }

        file.absolutePath

    } catch (e: Exception) {
        null
    }
}


    private fun analyzeFrame(bitmap: Bitmap) {

        try {
            analysisExecutor.execute {

                try {
                    if (!captureActive) {
                        finishAnalysis(bitmap)
                        return@execute
                    }

                    val cleanImagePath: String?
                    val gridImagePath: String?

                    if (
                        !gridDiagnosticSent &&
                        SystemClock.elapsedRealtime() - captureStartTime >= 3000L &&
                        hasVisualContent(bitmap)
                    ) {
                        cleanImagePath = saveCleanGridImage(bitmap)
                        gridImagePath = saveGridDebugImage(bitmap)

                        if (cleanImagePath != null &&
                            gridImagePath != null
                        ) {
                            gridDiagnosticSent = true
                        }
                    } else {
                        cleanImagePath = null
                        gridImagePath = null
                    }

                    val gridReport =
                        if (gridImagePath != null) {
                            DraftGridDetector.debugReport(bitmap)
                        } else {
                            ""
                        }

                    BrawlVisualAnalyzer.analyze(bitmap) { detection ->

                        try {
                            if (captureActive) {

                                val mode = detection.modeName
                                val map = detection.mapName

                                val message = when {
                                    mode != null && map != null ->
                                        "Mode : $mode | Carte : $map"

                                    mode != null ->
                                        "Mode détecté : $mode | Carte non reconnue"

                                    map != null ->
                                        "Carte détectée : $map | Mode non reconnu"

                                    else ->
                                        "Analyse effectuée. Mode et carte non reconnus."
                                }

                                val diagnosticText =
                                    if (gridReport.isNotBlank()) {
                                        "\n\n$gridReport"
                                    } else {
                                        ""
                                    }

                                sendStatus(
                                    message = message + diagnosticText,
                                    mode = mode,
                                    map = map,
                                    detectedText =
                                        detection.detectedText + diagnosticText,
                                    gridImagePath = gridImagePath,
                                    cleanImagePath = cleanImagePath
                                )
                            }

                        } finally {
                            finishAnalysis(bitmap)
                        }
                    }

                } catch (e: Exception) {

                    finishAnalysis(bitmap)

                    if (captureActive) {
                        sendStatus(
                            "Erreur pendant l'analyse de l'écran : ${e.message}"
                        )
                    }
                }
            }

        } catch (e: Exception) {

            finishAnalysis(bitmap)

            if (captureActive) {
                sendStatus("Impossible de lancer l'analyse.")
            }
        }
    }

    private fun hasVisualContent(bitmap: Bitmap): Boolean {

        val colors = HashSet<Int>()

        val stepX = (bitmap.width / 20).coerceAtLeast(1)
        val stepY = (bitmap.height / 12).coerceAtLeast(1)

        var y = 0

        while (y < bitmap.height) {
            var x = 0

            while (x < bitmap.width) {
                val pixel = bitmap.getPixel(x, y)

                val r = (pixel shr 16) and 0xFF
                val g = (pixel shr 8) and 0xFF
                val b = pixel and 0xFF

                val colorKey =
                    ((r / 32) shl 8) or
                    ((g / 32) shl 4) or
                    (b / 32)

                colors.add(colorKey)

                if (colors.size >= 12) return true

                x += stepX
            }

            y += stepY
        }

        return false
    }

    private fun imageToBitmap(image: Image): Bitmap? {

        if (image.planes.isEmpty()) return null

        val plane = image.planes[0]
        val buffer: ByteBuffer = plane.buffer.duplicate()

        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride

        val width = image.width
        val height = image.height

        if (width <= 0 ||
            height <= 0 ||
            pixelStride < 4 ||
            rowStride < width * pixelStride
        ) {
            return null
        }

        val requiredBytes =
            (height - 1) * rowStride +
                (width - 1) * pixelStride + 4

        if (buffer.remaining() < requiredBytes) {
            return null
        }

        val pixels = IntArray(width * height)
        val rowBuffer = ByteArray(buffer.remaining())

        buffer.get(rowBuffer)

        for (y in 0 until height) {
            for (x in 0 until width) {

                val offset = y * rowStride + x * pixelStride

                if (offset + 3 >= rowBuffer.size) {
                    return null
                }

                val r = rowBuffer[offset].toInt() and 0xFF
                val g = rowBuffer[offset + 1].toInt() and 0xFF
                val b = rowBuffer[offset + 2].toInt() and 0xFF
                val a = rowBuffer[offset + 3].toInt() and 0xFF

                pixels[y * width + x] =
                    (a shl 24) or
                    (r shl 16) or
                    (g shl 8) or b
            }
        }

        return Bitmap.createBitmap(
            pixels,
            width,
            height,
            Bitmap.Config.ARGB_8888
        )
    }

    private fun releaseResources() {

        captureActive = false

        virtualDisplay?.release()
        virtualDisplay = null

        imageReader?.setOnImageAvailableListener(null, null)
        imageReader?.close()
        imageReader = null

        synchronized(frameLock) {
            ocrInProgress = false
        }
    }

    private fun stopCapture() {

        releaseResources()

        val currentProjection = projection
        projection = null

        currentProjection?.stop()
    }

    private fun createNotificationChannel() {

        if (Build.VERSION.SDK_INT >= 26) {

            val channel = NotificationChannel(
                CHANNEL_ID,
                "Capture Brawl Coach",
                NotificationManager.IMPORTANCE_LOW
            )

            getSystemService(
                NotificationManager::class.java
            ).createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {

        stopCapture()
        analysisExecutor.shutdown()

        super.onDestroy()
    }
}
