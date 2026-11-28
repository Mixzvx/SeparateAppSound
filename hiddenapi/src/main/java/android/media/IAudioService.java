package android.media;

import android.os.Binder;
import android.os.IBinder;
import android.os.IInterface;
import android.os.RemoteException;

public interface IAudioService extends IInterface {
    void setMultiAudioFocusEnabled(boolean enabled) throws RemoteException;

    abstract class Stub extends Binder implements IAudioService {
        public static IAudioService asInterface(IBinder obj) {
            throw new RuntimeException("Stub!");
        }
    }
}
