package android.media.audiopolicy;

import android.media.AudioDeviceInfo;
import android.media.AudioFormat;

public class AudioMix {
    public static final int ROUTE_FLAG_RENDER = 1;
    public static final int MIX_TYPE_PLAYERS = 0;

    public static class Builder {
        public Builder(AudioMixingRule rule) {
            throw new RuntimeException("Stub!");
        }

        public Builder setRouteFlags(int routeFlags) {
            throw new RuntimeException("Stub!");
        }

        public Builder setDevice(AudioDeviceInfo device) {
            throw new RuntimeException("Stub!");
        }

        public Builder setFormat(AudioFormat format) {
            throw new RuntimeException("Stub!");
        }

        public AudioMix build() {
            throw new RuntimeException("Stub!");
        }
    }
}
