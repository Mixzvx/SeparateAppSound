package android.media.audiopolicy;

import android.content.Context;
import android.os.Looper;
import android.util.Pair;

import java.util.List;

public class AudioPolicy {
    public static final int POLICY_STATUS_UNREGISTERED = 1;
    public static final int POLICY_STATUS_REGISTERED = 2;

    public int getStatus() {
        throw new RuntimeException("Stub!");
    }

    public int updateMixingRules(List<Pair<AudioMix, AudioMixingRule>> mixingRuleUpdates) {
        throw new RuntimeException("Stub!");
    }

    public static class Builder {
        public Builder(Context context) {
            throw new RuntimeException("Stub!");
        }

        public Builder addMix(AudioMix mix) {
            throw new RuntimeException("Stub!");
        }

        public Builder setLooper(Looper looper) {
            throw new RuntimeException("Stub!");
        }

        public AudioPolicy build() {
            throw new RuntimeException("Stub!");
        }
    }
}
