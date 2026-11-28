package android.media.audiopolicy;

import android.media.AudioAttributes;

public class AudioMixingRule {
    public static final int MIX_ROLE_PLAYERS = 0;
    public static final int RULE_MATCH_ATTRIBUTE_USAGE = 1;
    public static final int RULE_MATCH_UID = 4;
    public static final int RULE_EXCLUDE_UID = 32772;

    public static class Builder {
        public Builder() {
            throw new RuntimeException("Stub!");
        }

        public Builder setTargetMixRole(int mixRole) {
            throw new RuntimeException("Stub!");
        }

        public Builder addRule(AudioAttributes attrToMatch, int rule) {
            throw new RuntimeException("Stub!");
        }

        public Builder addMixRule(int rule, Object property) {
            throw new RuntimeException("Stub!");
        }

        public Builder excludeMixRule(int rule, Object property) {
            throw new RuntimeException("Stub!");
        }

        public AudioMixingRule build() {
            throw new RuntimeException("Stub!");
        }
    }
}
