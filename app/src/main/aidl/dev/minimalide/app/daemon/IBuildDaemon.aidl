package dev.minimalide.app.daemon;

import dev.minimalide.app.daemon.IBuildCallback;

interface IBuildDaemon {
    int getPid();
    void registerCallback(IBuildCallback callback);
    void unregisterCallback();
    void runBuild(String projectRootPath);
    void stopBuild();
}