package app.replayclips

import android.Manifest
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.media.ImageReader
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.provider.Settings
import android.util.Log
import android.view.Surface
import android.widget.Toast
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.FileDescriptor
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.file.Files
import java.util.concurrent.Executors

class CaptureService : Service() {
    data class Status(val message: String, val active: Boolean = false, val saving: Boolean = false)

    private val main = Handler(Looper.getMainLooper())
    private var pendingPrint: Runnable? = null
    private val writer = Executors.newSingleThreadExecutor()
    private var history: ReplayBuffer? = null
    private var overlay: FloatingSave? = null
    private var playback: PlaybackAudio? = null
    private var projection: MediaProjection? = null
    private var display: VirtualDisplay? = null
    private var contentSize: Pair<Int, Int>? = null
    private var printReader: ImageReader? = null
    private var captureOptions: CaptureOptions? = null
    private var encodedSize: Pair<Int, Int>? = null
    private var surface: Surface? = null
    private var encoder: MediaCodec? = null
    private var videoFormat: MediaFormat? = null
    private var audioFormat: MediaFormat? = null
    private var videoTimeOffset: Long? = null
    private var recording = false
    private var saving = false
    private var destroyed = false
    private var sessionMessage = ""

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() = finish("Captura encerrada")

        override fun onCapturedContentResize(width: Int, height: Int) {
            resizeCapture(width, height)
        }
    }

    private val capturePreferences by lazy { CaptureOptions.preferences(this) }
    private val appearanceListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "iconPalette" || key == "iconSizeDp" || key == "movingIcon" || key == "screenColors") {
            val options = CaptureOptions.read(this)
            runCatching { overlay?.updateAppearance(activePalette(options), options.iconSizeDp, options.movingIcon) }
                .onFailure { Log.w(TAG, "Não foi possível atualizar o botão flutuante", it) }
        }
    }

    override fun onCreate() {
        super.onCreate()
        capturePreferences.registerOnSharedPreferenceChangeListener(appearanceListener)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            START -> if (!recording) startCapture(intent)
            SAVE -> if (recording && !saving && pendingPrint == null) save()
            PRINT -> schedulePrint(fromOverlay = false)
            STOP -> finish("Captura encerrada")
        }
        if (!recording && !saving) stopSelf(startId)
        return START_NOT_STICKY
    }

    private fun startCapture(intent: Intent) {
        val consent = if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(CONSENT, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra<Intent>(CONSENT)
        } ?: return

        val options = CaptureOptions.read(this)
        val quality = options.quality
        try {
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel(CHANNEL, "Captura de jogadas", NotificationManager.IMPORTANCE_LOW))
            startForeground(NOTIFICATION_ID, notification("Preparando captura…"), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)

            val screen = getSystemService(MediaProjectionManager::class.java)
                .getMediaProjection(Activity.RESULT_OK, consent) ?: error("Consentimento inválido")
            projection = screen
            screen.registerCallback(projectionCallback, main)

            captureOptions = options
            val (width, height) = displaySize()
            contentSize = width to height
            val dimensions = encoderSize(width, height, quality)
            startEncoder(dimensions, options)
            display = screen.createVirtualDisplay("Replay Clips", dimensions.first, dimensions.second,
                resources.displayMetrics.densityDpi, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, surface, null, main)
                ?: error("Tela virtual indisponível")
            recording = true
            sessionMessage = "Capturando até ${options.seconds} s em ${dimensions.first} × ${dimensions.second}"
            if (options.audio) {
                if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                    startAudio(screen)
                } else {
                    sessionMessage += " • sem permissão de áudio"
                }
            }
            if (Build.VERSION.SDK_INT >= 34 &&
                intent.getBooleanExtra(SESSION_OVERLAY, false) && Settings.canDrawOverlays(this)
            ) {
                runCatching {
                    val view = FloatingSave(this, activePalette(options), options.iconSizeDp, options.movingIcon, hide = {
                        overlay?.close()
                        overlay = null
                        if (!saving) update(sessionMessage)
                    }) { print ->
                        if (print) schedulePrint(fromOverlay = true)
                        else if (recording && !saving && pendingPrint == null) save(fromOverlay = true)
                    }
                    overlay = view
                    view.show()
                }.onFailure { Log.w(TAG, "Sobreposição indisponível", it) }
            }
            update(sessionMessage)
        } catch (failure: Exception) {
            Log.e(TAG, "Falha ao iniciar a captura", failure)
            finish("Não foi possível iniciar. Tente uma qualidade menor e confira o espaço disponível.")
        }
    }

    @Suppress("DEPRECATION")
    private fun displaySize(): Pair<Int, Int> {
        val metrics = android.util.DisplayMetrics()
        val device = getSystemService(DisplayManager::class.java).getDisplay(android.view.Display.DEFAULT_DISPLAY)
        device?.getRealMetrics(metrics)
        return if (metrics.widthPixels > 0 && metrics.heightPixels > 0) {
            metrics.widthPixels to metrics.heightPixels
        } else resources.displayMetrics.let { it.widthPixels to it.heightPixels }
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        if (Build.VERSION.SDK_INT < 34) {
            val (width, height) = displaySize()
            resizeCapture(width, height)
        }
    }

    private fun encoderSize(width: Int, height: Int, quality: VideoQuality): Pair<Int, Int> {
        val scale = if (quality == VideoQuality.NATIVE) 1.0 else minOf(
            1.0, maxOf(quality.width, quality.height).toDouble() / maxOf(width, height),
            minOf(quality.width, quality.height).toDouble() / minOf(width, height)
        )
        val capabilities = android.media.MediaCodecList(android.media.MediaCodecList.REGULAR_CODECS).codecInfos
            .firstOrNull { it.isEncoder && it.supportedTypes.contains(MediaFormat.MIMETYPE_VIDEO_AVC) }
            ?.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC)?.videoCapabilities
        var factor = scale
        repeat(16) {
            fun aligned(value: Int, alignment: Int): Int =
                (value * factor / alignment).toInt().coerceAtLeast(1) * alignment
            val w = aligned(width, capabilities?.widthAlignment ?: 2)
            val h = aligned(height, capabilities?.heightAlignment ?: 2)
            if (capabilities == null || capabilities.areSizeAndRateSupported(w, h, 30.0)) return w to h
            factor *= 0.9
        }
        error("Dimensões de captura não suportadas")
    }

    private fun startEncoder(dimensions: Pair<Int, Int>, options: CaptureOptions) {
        val (width, height) = dimensions
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, options.quality.bitrate)
            setInteger(MediaFormat.KEY_FRAME_RATE, 30)
            setFloat(MediaFormat.KEY_MAX_FPS_TO_ENCODER, 30f)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            setInteger(MediaFormat.KEY_MAX_B_FRAMES, 0)
        }
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        encoder = codec
        codec.setCallback(codecCallback, main)
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        surface = codec.createInputSurface()
        history = ReplayBuffer(Files.createTempDirectory(cacheDir.toPath(), "replay-buffer-").toFile(),
            options.seconds * 1_000_000L)
        codec.start()
        encodedSize = dimensions
    }

    private fun resizeCapture(width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        if (printReader != null && contentSize != (width to height)) {
            cancelNativePrint()
            if (!recording) return
        }
        contentSize = width to height
        val target = display ?: return
        val options = captureOptions ?: return
        try {
            val next = encoderSize(width, height, options.quality)
            if (next == encodedSize) return
            target.surface = null
            val old = encoder
            encoder = null
            old?.release()
            surface?.release()
            surface = null
            history?.close()
            history = null
            videoFormat = null
            videoTimeOffset = null
            startEncoder(next, options)
            target.resize(next.first, next.second, resources.displayMetrics.densityDpi)
            target.surface = surface
            sessionMessage = "Capturando até ${options.seconds} s em ${next.first} × ${next.second}"
            if (!saving) update(sessionMessage)
        } catch (failure: Exception) {
            Log.e(TAG, "Falha ao redimensionar a captura", failure)
            finish("Não foi possível ajustar a captura à tela.")
        }
    }

    private fun startAudio(screen: MediaProjection) {
        playback = PlaybackAudio(
            screen,
            formatReady = { format -> main.post { if (projection === screen) audioFormat = format } },
            sampleReady = { data, time ->
                main.post {
                    if (projection === screen) {
                        runCatching { history?.add(ByteBuffer.wrap(data), data.size, time, 0, true) }
                            .onFailure { storageFailure(it) }
                    }
                }
            },
            failed = { failure ->
                main.post {
                    if (projection === screen) {
                        Log.w(TAG, "Áudio interno indisponível", failure)
                        sessionMessage += " • áudio interno indisponível"
                        if (!saving) update(sessionMessage)
                    }
                }
            }
        ).also { it.start() }
    }

    private val codecCallback = object : MediaCodec.Callback() {
        override fun onInputBufferAvailable(codec: MediaCodec, index: Int) = Unit

        override fun onOutputFormatChanged(codec: MediaCodec, newFormat: MediaFormat) {
            if (codec == encoder) videoFormat = newFormat
        }

        override fun onError(codec: MediaCodec, error: MediaCodec.CodecException) {
            if (codec == encoder) finish("O codificador interrompeu a captura.")
        }

        override fun onOutputBufferAvailable(codec: MediaCodec, index: Int, info: MediaCodec.BufferInfo) {
            if (codec != encoder) return
            try {
                if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                    codec.getOutputBuffer(index)?.let { data ->
                        data.position(info.offset)
                        data.limit(info.offset + info.size)
                        val now = System.nanoTime() / 1000
                        val offset = videoTimeOffset ?: (now - info.presentationTimeUs).let { difference ->
                            (if (kotlin.math.abs(difference) < 1_000_000L) 0L else difference)
                                .also { videoTimeOffset = it }
                        }
                        history?.add(data, info.size, info.presentationTimeUs + offset, info.flags, false)
                    }
                }
                codec.releaseOutputBuffer(index, false)
            } catch (failure: Exception) {
                storageFailure(failure)
            }
        }
    }

    private fun storageFailure(failure: Throwable) {
        Log.e(TAG, "Falha no histórico de captura", failure)
        finish("A captura parou. Confira o espaço disponível no aparelho.")
    }

    private fun activePalette(options: CaptureOptions): Palette =
        if (options.screenColors) sampledPalette.value ?: options.iconPalette else options.iconPalette

    private fun schedulePrint(fromOverlay: Boolean) {
        val options = CaptureOptions.read(this)
        if (!recording || saving || pendingPrint != null || !options.printsEnabled) return
        val wait = options.printDelaySeconds * 1000L
        val prepare = Runnable {
            overlay?.setPrintObscured(true)
            val take = Runnable {
                if (recording) readNativePrint(fromOverlay)
            }
            pendingPrint = take
            // Allow the compositor to hide the overlay before attaching the reader.
            main.postDelayed(take, if (overlay != null) 300L else 0L)
        }
        pendingPrint = prepare
        if (wait > 0) update("Print em ${options.printDelaySeconds} s…")
        main.postDelayed(prepare, (wait - if (overlay != null) 300L else 0L).coerceAtLeast(0L))
    }

    // Android 14+ permits only one virtual display per projection. Swap the
    // output briefly, keeping the codec, replay history and audio session alive.
    private fun readNativePrint(fromOverlay: Boolean) {
        fun complete(bitmap: Bitmap?) {
            cancelNativePrint()
            if (recording) save(fromOverlay, print = true, nativeFrame = bitmap)
        }
        try {
            val target = checkNotNull(display)
            val (width, height) = checkNotNull(contentSize)
            val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
            printReader = reader
            reader.setOnImageAvailableListener({
                if (printReader !== reader) return@setOnImageAvailableListener
                val bitmap = runCatching { reader.acquireLatestImage()?.use { it.toPrint() } }
                    .onFailure { Log.w(TAG, "Falha na leitura do print", it) }.getOrNull()
                complete(bitmap)
            }, main)
            target.surface = null
            target.resize(width, height, resources.displayMetrics.densityDpi)
            target.surface = reader.surface
            val timeout = Runnable { if (printReader === reader) complete(null) }
            pendingPrint = timeout
            main.postDelayed(timeout, 800L)
        } catch (failure: Exception) {
            Log.w(TAG, "Usando quadro do vídeo para o print", failure)
            complete(null)
        }
    }

    private fun cancelNativePrint() {
        pendingPrint?.let(main::removeCallbacks)
        pendingPrint = null
        overlay?.setPrintObscured(false)
        val reader = printReader ?: return
        printReader = null
        try {
            val target = checkNotNull(display)
            val (width, height) = checkNotNull(encodedSize)
            target.surface = null
            target.resize(width, height, resources.displayMetrics.densityDpi)
            target.surface = surface
        } catch (failure: Exception) {
            Log.e(TAG, "Falha ao retomar o vídeo", failure)
            finish("Não foi possível retomar a captura.")
        } finally {
            reader.close()
        }
    }

    private fun save(fromOverlay: Boolean = false, print: Boolean = false, nativeFrame: Bitmap? = null) {
        val options = CaptureOptions.read(this)
        if (print && !options.printsEnabled || !print && !options.clipsEnabled) return
        val feedbackOverlay = overlay
        val video = videoFormat
        if (nativeFrame == null && video == null) return waitForVideo()
        val audio = audioFormat
        val buffer = history ?: return
        val snapshot = if (nativeFrame == null) buffer.snapshot(audio != null) else emptyList()
        if (nativeFrame == null && snapshot.isEmpty()) return waitForVideo()
        saving = true
        runCatching { feedbackOverlay?.startSaving(showGoldenWave = fromOverlay && options.gravityRipple) }
        val rippleOrigin = if (fromOverlay && options.gravityRipple) feedbackOverlay?.gravityOrigin() else null
        update(if (print) "Salvando print…" else "Salvando clipe…")
        val sourceAspect = contentSize?.let { it.first.toFloat() / it.second }
        val printSize = encodedSize
        writer.execute {
            val sampleColors = fromOverlay && options.screenColors
            val frame = nativeFrame ?: if (rippleOrigin != null || sampleColors || print) {
                runCatching { readRippleFrame(snapshot, checkNotNull(video), if (print) printSize?.first ?: 640 else 640,
                    if (print) printSize?.second ?: 360 else 360) }.getOrNull()
            } else null
            val extracted = if (sampleColors && frame != null) colorsFromFrame(frame) else null
            if (rippleOrigin != null || extracted != null) {
                main.post {
                    if (extracted != null && recording && overlay === feedbackOverlay) {
                        sampledPalette.value = extracted
                        val current = CaptureOptions.read(this)
                        overlay?.updateAppearance(activePalette(current), current.iconSizeDp, current.movingIcon)
                    }
                    if (rippleOrigin != null && recording && overlay === feedbackOverlay && CaptureOptions.read(this).gravityRipple) {
                        runCatching { feedbackOverlay?.showGravityRipple(rippleOrigin, frame) }
                            .onFailure { Log.w(TAG, "Ondulação indisponível", it) }
                    }
                }
            }
            val printResult = if (print) runCatching {
                val original = checkNotNull(frame)
                val trimmed = trimCaptureMargins(original, sourceAspect)
                try { ScreenPrints.save(this, trimmed) } finally { if (trimmed !== original) trimmed.recycle() }
            } else null
            val result = if (!print) runCatching { export(snapshot, checkNotNull(video), audio) } else null
            val failure = printResult?.exceptionOrNull() ?: result?.exceptionOrNull()
            val success = printResult?.isSuccess ?: (result?.isSuccess == true)
            val coverUri = if (fromOverlay) result?.getOrNull()?.takeIf { uri ->
                val lastVideoTime = snapshot.last { !it.audio }.time
                val positionMs = (lastVideoTime - snapshot.first().time).coerceAtLeast(0L) / 1000
                runCatching { writeClipCover(this, uri, positionMs) }
                    .onFailure { Log.w(TAG, "Capa automática indisponível", it) }
                    .isSuccess
            } else null
            main.post {
                if (nativeFrame == null) buffer.releaseSnapshot()
                saving = false
                if (success) {
                    coverUri?.let(::notifyCoverChanged)
                    clipCount.value++
                    runCatching {
                        feedbackOverlay?.finishSaving(saved = true, print = print)
                    }
                } else {
                    runCatching { feedbackOverlay?.finishSaving(saved = false) }
                    Log.e(TAG, "Falha ao exportar clipe", failure)
                }
                val media = if (print) "print" else "clipe"
                val message = when {
                    !success -> "Não foi possível salvar o $media."
                    nativeFrame != null -> "Print salvo • ${nativeFrame.width} × ${nativeFrame.height}"
                    print -> "Print salvo usando a qualidade do vídeo"
                    else -> "Clipe salvo na galeria"
                }
                Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show()
                if (!destroyed && recording) update("$message • $sessionMessage")
                if (!destroyed && !recording) {
                    currentStatus.value = Status(message)
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }
        }
    }

    private fun waitForVideo() {
        Toast.makeText(this, "Aguarde o início da captura.", Toast.LENGTH_SHORT).show()
    }

    private fun trimCaptureMargins(image: Bitmap, sourceAspect: Float?): Bitmap {
        val aspect = sourceAspect ?: return image
        val encodedAspect = image.width.toFloat() / image.height
        if (kotlin.math.abs(encodedAspect - aspect) < 0.035f) return image
        val width = minOf(image.width, (image.height * aspect).toInt().coerceAtLeast(1))
        val height = minOf(image.height, (image.width / aspect).toInt().coerceAtLeast(1))
        return Bitmap.createBitmap(image, (image.width - width) / 2, (image.height - height) / 2, width, height)
    }

    private fun readRippleFrame(snapshot: List<ReplayBuffer.Sample>, video: MediaFormat, width: Int, height: Int): Bitmap? {
        val samples = snapshot.filterNot { it.audio }
        val key = samples.dropLast(1).indexOfLast { it.key }.coerceAtLeast(0)
        val recent = samples.subList(key, samples.size)
        val file = File.createTempFile("replay-ripple-", ".mp4", cacheDir)
        try {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_WRITE).use { descriptor ->
                mux(recent, video, null, descriptor.fileDescriptor)
            }

            val decoder = MediaMetadataRetriever()
            try {
                decoder.setDataSource(file.absolutePath)
                return decoder.getScaledFrameAtTime(recent.last().time - recent.first().time,
                    MediaMetadataRetriever.OPTION_CLOSEST, width, height)
            } finally {
                decoder.release()
            }
        } finally {
            file.delete()
        }
    }

    private fun export(snapshot: List<ReplayBuffer.Sample>, video: MediaFormat, audio: MediaFormat?): android.net.Uri =
        ClipStorage.write(this, "Clipe") { descriptor -> mux(snapshot, video, audio, descriptor) }

    private fun mux(snapshot: List<ReplayBuffer.Sample>, video: MediaFormat, audio: MediaFormat?, descriptor: FileDescriptor) {
        val muxer = MediaMuxer(descriptor, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var reader: RandomAccessFile? = null
        var opened: java.io.File? = null
        try {
            val videoTrack = muxer.addTrack(video)
            val audioTrack = if (audio != null && snapshot.any { it.audio }) muxer.addTrack(audio) else -1
            muxer.start()
            val firstTime = snapshot.first().time
            val info = MediaCodec.BufferInfo()
            val data = ByteArray(snapshot.maxOf { it.size })
            val bytes = ByteBuffer.wrap(data)
            for (sample in snapshot) {
                if (sample.file != opened) {
                    reader?.close()
                    reader = RandomAccessFile(sample.file, "r")
                    opened = sample.file
                }
                val input = checkNotNull(reader)
                input.seek(sample.offset)
                input.readFully(data, 0, sample.size)
                bytes.clear()
                bytes.limit(sample.size)
                info.set(0, sample.size, sample.time - firstTime, if (sample.key) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
                muxer.writeSampleData(if (sample.audio) audioTrack else videoTrack, bytes, info)
            }
            muxer.stop()
        } finally {
            try { reader?.close() } finally { muxer.release() }
        }
    }

    private fun notification(message: String): Notification {
        val pendingFlags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), pendingFlags)
        val saveClip = PendingIntent.getService(this, 1, Intent(this, CaptureService::class.java).setAction(SAVE), pendingFlags)
        val print = PendingIntent.getService(this, 3, Intent(this, CaptureService::class.java).setAction(PRINT), pendingFlags)
        val stop = PendingIntent.getService(this, 2, Intent(this, CaptureService::class.java).setAction(STOP), pendingFlags)
        val builder = Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.presence_video_online)
            .setContentTitle("Replay Clips").setContentText(message).setContentIntent(open)
            .setOnlyAlertOnce(true).setOngoing(true)
        if (!saving) {
            val options = CaptureOptions.read(this)
            if (options.clipsEnabled) builder.addAction(Notification.Action.Builder(null, "Salvar clipe", saveClip).build())
            if (options.printsEnabled) builder.addAction(Notification.Action.Builder(null, "Tirar print", print).build())
            builder.addAction(Notification.Action.Builder(null, "Parar", stop).build())
        }
        return builder.build()
    }

    private fun update(message: String) {
        currentStatus.value = Status(message, recording, saving)
        if (Build.VERSION.SDK_INT < 33 ||
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        ) {
            getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification(message))
        }
    }

    private fun finish(message: String) {
        releaseCapture()
        if (saving) {
            update("Captura encerrada • salvando clipe…")
        } else {
            currentStatus.value = Status(message)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun releaseCapture() {
        contentSize = null
        printReader?.close()
        printReader = null
        captureOptions = null
        encodedSize = null
        pendingPrint?.let(main::removeCallbacks)
        pendingPrint = null
        recording = false
        val screen = projection
        val codec = encoder
        projection = null
        encoder = null
        playback?.stop()
        playback = null
        runCatching { overlay?.close() }
        overlay = null
        runCatching { screen?.unregisterCallback(projectionCallback) }
        runCatching { display?.release() }
        runCatching { screen?.stop() }
        runCatching { codec?.release() }
        runCatching { surface?.release() }
        display = null
        surface = null
        runCatching { history?.close() }
        history = null
        videoFormat = null
        videoTimeOffset = null
        audioFormat = null
    }

    override fun onDestroy() {
        capturePreferences.unregisterOnSharedPreferenceChangeListener(appearanceListener)
        if (recording || saving) currentStatus.value = Status("Captura encerrada")
        destroyed = true
        releaseCapture()
        writer.shutdown()
        super.onDestroy()
    }

    companion object {
        const val START = "app.replayclips.START"
        const val SAVE = "app.replayclips.SAVE"
        const val STOP = "app.replayclips.STOP"
        const val CONSENT = "consent"
        const val SESSION_OVERLAY = "sessionOverlay"
        private const val TAG = "ReplayClips"
        private const val CHANNEL = "capture"
        private const val NOTIFICATION_ID = 1
        private val currentStatus = MutableStateFlow(Status("Captura desligada"))
        val status = currentStatus.asStateFlow()
        const val PRINT = "app.replayclips.PRINT"
        private val sampledPalette = MutableStateFlow<Palette?>(null)
        internal val screenPalette = sampledPalette.asStateFlow()
        private val clipCount = MutableStateFlow(0)
        val saved = clipCount.asStateFlow()
    }
}
