# Privileged root daemon started via app_process
-keep class com.separatesound.daemon.AudioRoutingDaemon {
    public static void main(java.lang.String[]);
}

# Shizuku UserService instantiated via reflection by Shizuku framework
-keep class com.separatesound.shizuku.ShizukuEngineService { *; }

# AIDL Binder interfaces
-keep class com.separatesound.shizuku.ISeparateSoundEngine { *; }
-keep class com.separatesound.shizuku.ISeparateSoundEngine$** { *; }
-keep class com.separatesound.shizuku.ISeparateSoundEngineCallback { *; }
-keep class com.separatesound.shizuku.ISeparateSoundEngineCallback$** { *; }
-keep class * implements android.os.IInterface {
    static final java.lang.String DESCRIPTOR;
}

# Shizuku runtime & Binder helpers
-keep class rikka.shizuku.** { *; }
-keep class moe.shizuku.** { *; }

# Framework hidden APIs provided at compile time by :hiddenapi (present in Android runtime)
-dontwarn android.app.ActivityThread
-dontwarn android.app.ContextImpl
-dontwarn android.os.ServiceManager
-dontwarn android.media.IAudioService
-dontwarn android.media.IAudioService$**
-dontwarn android.media.audiopolicy.**
