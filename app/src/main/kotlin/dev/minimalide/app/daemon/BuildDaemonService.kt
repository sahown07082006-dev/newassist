package dev.minimalide.app.daemon

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Process
import dev.minimalide.app.MainActivity
import dev.minimalide.app.MinimalIdeApplication
import dev.minimalide.engine.build.AndroidBuildPipeline
import dev.minimalide.engine.build.BuildDiagnostic
import dev.minimalide.engine.build.BuildSeverity
import dev.minimalide.engine.build.BuildStep
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

class BuildDaemonService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val buildMutex = Mutex()
    private var activeBuildJob: Job? = null

    @Volatile
    private var clientCallback: IBuildCallback? = null

    private val binder = object : IBuildDaemon.Stub() {
        override fun getPid(): Int = Process.myPid()

        override fun registerCallback(callback: IBuildCallback?) {
            clientCallback = callback
        }

        override fun unregisterCallback() {
            clientCallback = null
        }

        override fun runBuild(projectRootPath: String?) {
            projectRootPath ?: return
            scope.launch {
                buildMutex.withLock {
                    executeBuild(File(projectRootPath))
                }
            }
        }

        override fun stopBuild() {
            activeBuildJob?.cancel()
            exitForeground()
        }
    }

    private fun executeBuild(projectDir: File) {
        enterForeground("Building ${projectDir.name}")
        val app = MinimalIdeApplication.instance
        val startTime = System.currentTimeMillis()

        activeBuildJob = scope.launch {
            val pipeline = AndroidBuildPipeline(
                appHomeDir = app.appHomeDir,
                aapt2Binary = resolveAapt2Binary(),
                onStepChanged = { step ->
                    updateNotification("Building ${projectDir.name}", step.label)
                    runCatching { clientCallback?.onStepChanged(step.label) }
                },
                onLogEmitted = { log ->
                    parseAndForwardDiagnostic(log)
                    runCatching { clientCallback?.onLogLine(log, 0) }
                },
            )

            val projectConfig = app.projectManager.detectProjectConfig(projectDir)
            val result = pipeline.build(projectConfig)
            val duration = System.currentTimeMillis() - startTime

            runCatching {
                clientCallback?.onBuildFinished(
                    result.isSuccess,
                    result.apkFile?.absolutePath,
                    duration,
                )
            }
            exitForeground()
        }
    }

    private fun parseAndForwardDiagnostic(logLine: String) {
        val errorPattern = Regex("""^(.+?):(\d+):(?:\d+)?:?\s*(error|warning):\s*(.+)$""", RegexOption.IGNORE_CASE)
        val match = errorPattern.find(logLine.trim()) ?: return

        val filePath = match.groupValues[1]
        val line = match.groupValues[2].toIntOrNull() ?: 1
        val isError = match.groupValues[3].equals("error", ignoreCase = true)
        val message = match.groupValues[4]

        runCatching {
            clientCallback?.onDiagnostic(
                if (isError) BuildSeverity.ERROR.name else BuildSeverity.WARNING.name,
                message,
                filePath,
                line,
                1,
            )
        }
    }

    private fun resolveAapt2Binary(): File {
        val abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a"
        val nativeLibDir = File(applicationInfo.nativeLibraryDir)
        val directAapt2 = File(nativeLibDir, "libaapt2.so")
        if (directAapt2.exists() && directAapt2.canExecute()) {
            return directAapt2
        }
        val fallback = File(applicationInfo.dataDir, "lib/$abi/libaapt2.so")
        if (fallback.exists() && fallback.canExecute()) {
            return fallback
        }
        return directAapt2
    }

    private fun enterForeground(title: String) {
        createNotificationChannel()
        val notif = createNotification(title, "Starting build...")
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notif)
        }
    }

    private fun updateNotification(title: String, text: String) {
        val nm = getSystemService(NotificationManager::class.java)
        nm?.notify(NOTIF_ID, createNotification(title, text))
    }

    private fun exitForeground() {
        mainHandler.post {
            stopForeground(STOP_FOREGROUND_REMOVE)
        }
    }

    private fun createNotification(title: String, text: String): Notification {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this, 0, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        return Notification.Builder(this, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(text)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pendingIntent)
            .build()
    }

    private fun createNotificationChannel() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Build Daemon",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Shows on-device build progress"
            }
            nm.createNotificationChannel(channel)
        }
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onDestroy() {
        super.onDestroy()
        activeBuildJob?.cancel()
        scope.cancel()
    }

    private companion object {
        const val NOTIF_ID = 4040
        const val CHANNEL_ID = "build_daemon_channel"
    }
}