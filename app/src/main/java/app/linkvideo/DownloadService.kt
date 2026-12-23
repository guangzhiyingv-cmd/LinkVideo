package app.linkvideo

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.annotation.StringRes
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.UUID

internal enum class Phase { PREPARING, DOWNLOADING, SAVING, CANCELLING }

internal sealed interface DownloadState {
    data object Idle : DownloadState
    data class Working(val id: String, val platform: Platform, val phase: Phase, val percent: Int? = null) : DownloadState
    data class Done(val video: SavedVideo) : DownloadState
    data class Message(@StringRes val text: Int, val error: Boolean) : DownloadState
}

internal fun DownloadState.Working.description(context: Context): String = when (phase) {
    Phase.PREPARING -> context.getString(R.string.preparing)
    Phase.DOWNLOADING -> percent?.let { context.getString(R.string.download_percent, it) }
        ?: context.getString(R.string.downloading)
    Phase.SAVING -> context.getString(R.string.saving)
    Phase.CANCELLING -> context.getString(R.string.cancelling)
}

class DownloadService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var task: Job? = null
    private val manager get() = getSystemService(NotificationManager::class.java)

    override fun onCreate() {
        super.onCreate()
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.channel), NotificationManager.IMPORTANCE_LOW)
        )
        scope.launch {
            state.collect { current ->
                if (task != null && current is DownloadState.Working) {
                    if (Build.VERSION.SDK_INT < 33 ||
                        ContextCompat.checkSelfPermission(this@DownloadService, Manifest.permission.POST_NOTIFICATIONS) ==
                        PackageManager.PERMISSION_GRANTED
                    ) manager.notify(NOTIFICATION, notification(current))
                }
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == CANCEL) {
            val current = mutableState.value as? DownloadState.Working
            if (task == null) {
                stopSelf()
            } else if (current != null && (current.phase == Phase.PREPARING || current.phase == Phase.DOWNLOADING)) {
                mutableState.value = current.copy(phase = Phase.CANCELLING, percent = null)
                task?.cancel()
            }
            return START_NOT_STICKY
        }
        if (task != null) return START_NOT_STICKY

        val link = intent?.getStringExtra(LINK)?.let(LinkInput::parse)
        val quality = Quality.entries.find { it.name == intent?.getStringExtra(QUALITY) }
        if (intent?.action != START || link == null || quality == null) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        val id = UUID.randomUUID().toString()
        val preparing = DownloadState.Working(id, link.platform, Phase.PREPARING)
        ServiceCompat.startForeground(this, NOTIFICATION, notification(preparing), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        mutableState.value = preparing
        task = scope.launch { runDownload(id, link, quality) }
        return START_NOT_STICKY
    }

    private suspend fun runDownload(id: String, link: VideoLink, quality: Quality) {
        val storage = File(cacheDir, "Temp/downloads")
        val directory = File(storage, id)
        var saving = false
        var outcome: DownloadState = DownloadState.Message(R.string.cancelled, false)
        try {
            withContext(Dispatchers.IO) {
                if (!directory.mkdirs()) throw IOException("Cannot prepare download folder")
                val olderThan = System.currentTimeMillis() - 86_400_000
                storage.listFiles()?.filter {
                    it != directory && UUID_PATTERN.matches(it.name) && it.lastModified() < olderThan
                }?.forEach { it.deleteRecursively() }
                VideoEngine.initialize(applicationContext)
            }
            val file = runInterruptible(Dispatchers.IO) {
                VideoEngine.download(link, quality, directory, id) { percent ->
                    mutableState.update { current ->
                        if (current is DownloadState.Working && current.id == id &&
                            (current.phase == Phase.PREPARING || current.phase == Phase.DOWNLOADING)
                        ) current.copy(phase = Phase.DOWNLOADING, percent = percent) else current
                    }
                }
            }
            saving = true
            mutableState.value = DownloadState.Working(id, link.platform, Phase.SAVING)
            val video = withContext(Dispatchers.IO) { MediaLibrary(applicationContext).save(file) { ensureActive() } }
            outcome = DownloadState.Done(video)
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            val error = if (saving) R.string.storage_error else when (exception) {
                is NoVideoException -> R.string.unexpected_format
                else -> diagnostic(exception)
            }
            outcome = DownloadState.Message(error, true)
        } finally {
            withContext(kotlinx.coroutines.NonCancellable + Dispatchers.IO) { directory.deleteRecursively() }
            task = null
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
            if ((mutableState.value as? DownloadState.Working)?.id == id) mutableState.value = outcome
        }
    }

    private fun diagnostic(exception: Exception): Int {
        val message = exception.message.orEmpty().lowercase(Locale.ROOT)
        return when {
            "drm" in message || "private video" in message || "sign in" in message ||
                "login required" in message || "not available in your country" in message -> R.string.restricted
            "http error" in message || "timed out" in message || "connection" in message ||
                "unable to download webpage" in message -> R.string.network_error
            "no space" in message || "enospc" in message -> R.string.storage_error
            else -> R.string.failed
        }
    }

    private fun notification(current: DownloadState.Working): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val cancel = PendingIntent.getService(
            this, 0, Intent(this, DownloadService::class.java).setAction(CANCEL),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_download_notification)
            .setContentTitle(current.platform.label)
            .setContentText(current.description(this))
            .setContentIntent(open)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setProgress(100, current.percent ?: 0, current.percent == null)
            .apply {
                if (current.phase == Phase.PREPARING || current.phase == Phase.DOWNLOADING) {
                    addAction(0, getString(R.string.cancel), cancel)
                }
            }.build()
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        mutableState.value = DownloadState.Message(R.string.timed_out, true)
        task?.cancel()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "download_progress"
        private const val NOTIFICATION = 1
        private const val START = "app.linkvideo.START"
        private const val CANCEL = "app.linkvideo.CANCEL"
        private const val LINK = "link"
        private const val QUALITY = "quality"
        private val UUID_PATTERN = Regex("[0-9a-f-]{36}")
        private val mutableState = MutableStateFlow<DownloadState>(DownloadState.Idle)
        internal val state = mutableState.asStateFlow()

        internal fun start(context: Context, link: VideoLink, quality: Quality) {
            ContextCompat.startForegroundService(
                context, Intent(context, DownloadService::class.java).setAction(START)
                    .putExtra(LINK, link.url).putExtra(QUALITY, quality.name)
            )
        }

        internal fun cancel(context: Context) {
            context.startService(Intent(context, DownloadService::class.java).setAction(CANCEL))
        }
    }
}
