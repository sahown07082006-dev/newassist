package dev.minimalide.app.daemon

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import dev.minimalide.engine.build.BuildDiagnostic
import dev.minimalide.engine.build.BuildSeverity
import dev.minimalide.engine.build.BuildStep
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File

data class BuildConsoleState(
    val isBuilding: Boolean = false,
    val currentStep: BuildStep = BuildStep.INITIALIZING,
    val logs: List<String> = emptyList(),
    val diagnostics: List<BuildDiagnostic> = emptyList(),
    val lastApkPath: String? = null,
    val isSuccess: Boolean? = null,
    val durationMs: Long = 0L,
)

class BuildDaemonClient(private val context: Context) {

    private var daemonService: IBuildDaemon? = null
    private var isBound = false
    private var pendingProjectPath: String? = null

    private val _consoleState = MutableStateFlow(BuildConsoleState())
    val consoleState: StateFlow<BuildConsoleState> = _consoleState.asStateFlow()

    private val _onNavigateToFile = MutableSharedFlow<Pair<File, Int>>()
    val onNavigateToFile: SharedFlow<Pair<File, Int>> = _onNavigateToFile.asSharedFlow()

    private val callback = object : IBuildCallback.Stub() {
        override fun onStatusChanged(status: String?, elapsedMs: Long) {
            // Optional telemetry hook
        }

        override fun onStepChanged(stepLabel: String?) {
            val step = BuildStep.entries.firstOrNull { it.label == stepLabel } ?: BuildStep.INITIALIZING
            _consoleState.update { it.copy(currentStep = step) }
        }

        override fun onLogLine(message: String?, level: Int) {
            message?.let { line ->
                _consoleState.update { it.copy(logs = it.logs + line) }
            }
        }

        override fun onDiagnostic(severity: String?, message: String?, filePath: String?, line: Int, column: Int) {
            val diag = BuildDiagnostic(
                severity = BuildSeverity.entries.firstOrNull { it.name == severity } ?: BuildSeverity.INFO,
                message = message.orEmpty(),
                sourceTool = "build",
                file = filePath?.let { File(it) },
                line = line,
                column = column,
            )
            _consoleState.update { it.copy(diagnostics = it.diagnostics + diag) }
        }

        override fun onBuildFinished(success: Boolean, apkPath: String?, durationMs: Long) {
            _consoleState.update {
                it.copy(
                    isBuilding = false,
                    isSuccess = success,
                    lastApkPath = apkPath,
                    durationMs = durationMs,
                    currentStep = if (success) BuildStep.COMPLETED else BuildStep.FAILED,
                )
            }
        }
    }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            daemonService = IBuildDaemon.Stub.asInterface(service)
            runCatching {
                daemonService?.registerCallback(callback)
                val pending = pendingProjectPath
                if (pending != null) {
                    pendingProjectPath = null
                    daemonService?.runBuild(pending)
                }
            }.onFailure { e ->
                _consoleState.update {
                    it.copy(
                        isBuilding = false,
                        isSuccess = false,
                        logs = it.logs + "Failed to start build: ${e.message}",
                    )
                }
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            daemonService = null
            _consoleState.update {
                it.copy(
                    isBuilding = false,
                    isSuccess = false,
                    logs = it.logs + "Build process was terminated unexpectedly (Likely out of memory).",
                )
            }
        }
    }

    fun bind() {
        if (!isBound) {
            val intent = Intent(context, BuildDaemonService::class.java)
            isBound = context.bindService(intent, serviceConnection, Context.BIND_AUTO_CREATE)
        }
    }

    fun unbind() {
        if (isBound) {
            runCatching { daemonService?.unregisterCallback() }
            context.unbindService(serviceConnection)
            daemonService = null
            isBound = false
        }
    }

    fun startBuild(projectPath: String) {
        _consoleState.value = BuildConsoleState(isBuilding = true)
        val service = daemonService
        if (service == null) {
            pendingProjectPath = projectPath
            bind()
            return
        }
        runCatching {
            service.runBuild(projectPath)
        }.onFailure { e ->
            _consoleState.update {
                it.copy(
                    isBuilding = false,
                    isSuccess = false,
                    logs = listOf("Failed to connect to build daemon: ${e.message}"),
                )
            }
        }
    }

    fun stopBuild() {
        pendingProjectPath = null
        runCatching { daemonService?.stopBuild() }
        _consoleState.update { it.copy(isBuilding = false) }
    }

    suspend fun emitNavigateToFile(file: File, line: Int) {
        _onNavigateToFile.emit(file to line)
    }
}