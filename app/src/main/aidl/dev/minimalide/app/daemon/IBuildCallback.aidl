package dev.minimalide.app.daemon;

oneway interface IBuildCallback {
    void onStatusChanged(String status, long elapsedMs);
    void onStepChanged(String stepLabel);
    void onLogLine(String message, int level);
    void onDiagnostic(String severity, String message, String filePath, int line, int column);
    void onBuildFinished(boolean success, String apkPath, long durationMs);
}