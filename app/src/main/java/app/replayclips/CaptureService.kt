package app.replayclips

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentValues
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.MediaStore
import android.view.Surface
import android.widget.Toast
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.ByteBuffer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

class CaptureService : Service() {
    data class Status(val message: String, val active: Boolean = false, val saving: Boolean = false)

    private val main = Handler(Looper.getMainLooper())
    private val writer = Executors.newSingleThreadExecutor()
    private val frames = ArrayDeque<Frame>()
    private var bytes = 0
    private var projection: MediaProjection? = null
    private var display: VirtualDisplay? = null
    private var surface: Surface? = null
    private var encoder: MediaCodec? = null
    private var format: MediaFormat? = null
    private var recording = false
    private var saving = false
    private var destroyed = false

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() = finish("Captura encerrada")
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            START -> if (!recording) startCapture(intent)
            SAVE -> if (recording && !saving) save()
            STOP -> finish("Captura encerrada")
        }
        if (!recording) stopSelf(startId)
        return START_NOT_STICKY
    }

    private fun startCapture(intent: Intent) {
        val consent = if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(CONSENT, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra<Intent>(CONSENT)
        } ?: return

        try {
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel(CHANNEL, "Captura de jogadas", NotificationManager.IMPORTANCE_LOW))
            startForeground(NOTIFICATION_ID, notification("Preparando captura…"), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)

            val screen = getSystemService(MediaProjectionManager::class.java)
                .getMediaProjection(Activity.RESULT_OK, consent) ?: error("Consentimento inválido")
            projection = screen
            screen.registerCallback(projectionCallback, main)

            val size = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, 960, 540).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, 4_000_000)
                setInteger(MediaFormat.KEY_FRAME_RATE, 30)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
                setInteger(MediaFormat.KEY_MAX_B_FRAMES, 0)
            }
            val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            encoder = codec
            codec.setCallback(codecCallback, main)
            codec.configure(size, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val input = codec.createInputSurface()
            surface = input
            codec.start()
            display = screen.createVirtualDisplay("Replay Clips", 960, 540, resources.displayMetrics.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, input, null, main)
                ?: error("Tela virtual indisponível")
            recording = true
            update("Capturando a tela")
        } catch (failure: Exception) {
            android.util.Log.e("ReplayClips", "Falha ao iniciar a captura", failure)
            finish("Não foi possível iniciar a captura neste aparelho.")
        }
    }

    private val codecCallback = object : MediaCodec.Callback() {
        override fun onInputBufferAvailable(codec: MediaCodec, index: Int) = Unit

        override fun onOutputFormatChanged(codec: MediaCodec, newFormat: MediaFormat) {
            if (codec == encoder) format = newFormat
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
                        val frame = Frame(ByteArray(info.size).also { data.get(it) }, info.presentationTimeUs, info.flags)
                        if (frames.isNotEmpty() || frame.key) {
                            frames.addLast(frame)
                            bytes += frame.data.size
                            trim(frame.time)
                        }
                    }
                }
                codec.releaseOutputBuffer(index, false)
            } catch (failure: Exception) {
                android.util.Log.e("ReplayClips", "Falha no codificador", failure)
                finish("O codificador interrompeu a captura.")
            }
        }
    }

    private fun trim(latest: Long) {
        while (frames.isNotEmpty() && (latest - frames.first().time > WINDOW_US || bytes > MAX_BYTES)) {
            bytes -= frames.removeFirst().data.size
            while (frames.isNotEmpty() && !frames.first().key) bytes -= frames.removeFirst().data.size
        }
    }

    private fun save() {
        val videoFormat = format
        if (videoFormat == null || frames.size < 2) {
            Toast.makeText(this, "Aguarde o início da captura.", Toast.LENGTH_SHORT).show()
            return
        }
        val snapshot = frames.toList()
        saving = true
        update("Salvando clipe…")
        writer.execute {
            val result = runCatching { export(snapshot, videoFormat) }
            main.post {
                saving = false
                if (result.isSuccess) {
                    clipCount.value++
                } else {
                    android.util.Log.e("ReplayClips", "Falha ao exportar clipe", result.exceptionOrNull())
                }
                val message = if (result.isSuccess) "Clipe salvo na galeria" else "Não foi possível salvar o clipe."
                Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show()
                if (!destroyed && recording) update(message)
            }
        }
    }

    private fun export(snapshot: List<Frame>, videoFormat: MediaFormat) {
        val resolver = contentResolver
        val video = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val label = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss-SSS", Locale.ROOT).format(Date())
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, "Replay_$label.mp4")
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, CLIPS_PATH)
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(video, values) ?: error("Não foi possível criar o arquivo")
        try {
            val descriptor = resolver.openFileDescriptor(uri, "rw") ?: error("Arquivo indisponível")
            descriptor.use {
                val muxer = MediaMuxer(it.fileDescriptor, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                try {
                    val track = muxer.addTrack(videoFormat)
                    muxer.start()
                    val firstTime = snapshot.first().time
                    val info = MediaCodec.BufferInfo()
                    for (frame in snapshot) {
                        info.set(0, frame.data.size, frame.time - firstTime,
                            frame.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME)
                        muxer.writeSampleData(track, ByteBuffer.wrap(frame.data), info)
                    }
                    muxer.stop()
                } finally {
                    muxer.release()
                }
            }
            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            check(resolver.update(uri, values, null, null) == 1)
        } catch (failure: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            throw failure
        }
    }

    private fun notification(message: String): Notification {
        val pendingFlags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), pendingFlags)
        val saveClip = PendingIntent.getService(this, 1, Intent(this, CaptureService::class.java).setAction(SAVE), pendingFlags)
        val stop = PendingIntent.getService(this, 2, Intent(this, CaptureService::class.java).setAction(STOP), pendingFlags)
        val builder = Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.presence_video_online)
            .setContentTitle("Replay Clips")
            .setContentText(message)
            .setContentIntent(open)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
        if (!saving) builder.addAction(Notification.Action.Builder(null, "Salvar clipe", saveClip).build())
        return builder.addAction(Notification.Action.Builder(null, "Parar", stop).build()).build()
    }

    private fun update(message: String) {
        currentStatus.value = Status(message, recording, saving)
        if (Build.VERSION.SDK_INT < 33 ||
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification(message))
        }
    }

    private fun finish(message: String) {
        currentStatus.value = Status(message)
        releaseCapture()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun releaseCapture() {
        recording = false
        val screen = projection
        val codec = encoder
        projection = null
        encoder = null
        runCatching { screen?.unregisterCallback(projectionCallback) }
        runCatching { display?.release() }
        runCatching { screen?.stop() }
        runCatching { codec?.release() }
        runCatching { surface?.release() }
        display = null
        surface = null
        frames.clear()
        format = null
        bytes = 0
    }

    override fun onDestroy() {
        if (recording) currentStatus.value = Status("Captura encerrada")
        destroyed = true
        releaseCapture()
        writer.shutdown()
        super.onDestroy()
    }

    private data class Frame(val data: ByteArray, val time: Long, val flags: Int) {
        val key get() = flags and MediaCodec.BUFFER_FLAG_KEY_FRAME != 0
    }

    companion object {
        const val START = "app.replayclips.START"
        const val SAVE = "app.replayclips.SAVE"
        const val STOP = "app.replayclips.STOP"
        const val CONSENT = "consent"
        val CLIPS_PATH = Environment.DIRECTORY_MOVIES + "/ReplayClips/"
        private const val CHANNEL = "capture"
        private const val NOTIFICATION_ID = 1
        private const val WINDOW_US = 30_000_000L
        private const val MAX_BYTES = 24 * 1024 * 1024
        private val currentStatus = MutableStateFlow(Status("Captura desligada"))
        val status = currentStatus.asStateFlow()
        private val clipCount = MutableStateFlow(0)
        val saved = clipCount.asStateFlow()
    }
}
