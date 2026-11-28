package com.separatesound.shizuku;

import com.separatesound.shizuku.ISeparateSoundEngineCallback;

interface ISeparateSoundEngine {
    void destroy() = 16777114;
    void registerCallback(ISeparateSoundEngineCallback callback) = 1;
    void sendCommand(String jsonLine) = 2;
}
