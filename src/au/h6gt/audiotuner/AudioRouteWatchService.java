package au.h6gt.audiotuner;

import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.AudioDeviceCallback;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Re-asserts the saved startup DTS profile whenever the audio route changes
 * (e.g. Bluetooth/headphone connect or disconnect). The DSP adaptive level
 * engine (ALE/auto-leveler) can settle at a wrong gain after such a change,
 * which reads as a sudden volume drop; re-writing the profile re-anchors it.
 */
public final class AudioRouteWatchService extends Service {
    private static final String TAG = "H6GTDtsRoute";
    private static final long DEBOUNCE_MS = 1500L;

    private AudioManager audioManager;
    private Handler handler;
    private AudioDeviceCallback callback;
    private HandlerThread thread;
    private final Runnable reassert = this::reassertProfile;

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (handler == null) {
            // LocalAdbShell.exec does socket I/O, so the callback and the re-apply must
            // run off the main thread.
            thread = new HandlerThread("dts-route-watch");
            thread.start();
            handler = new Handler(thread.getLooper());
            audioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
            callback = new AudioDeviceCallback() {
                @Override
                public void onAudioDevicesAdded(AudioDeviceInfo[] added) {
                    schedule();
                }

                @Override
                public void onAudioDevicesRemoved(AudioDeviceInfo[] removed) {
                    schedule();
                }
            };
            try {
                audioManager.registerAudioDeviceCallback(callback, handler);
                Log.i(TAG, "Audio route watch registered");
            } catch (Throwable t) {
                Log.w(TAG, "registerAudioDeviceCallback err: " + t);
            }
        }
        return START_STICKY;
    }

    private void schedule() {
        handler.removeCallbacks(reassert);
        handler.postDelayed(reassert, DEBOUNCE_MS);
    }

    private void reassertProfile() {
        try {
            SharedPreferences prefs = getSharedPreferences(BootCheck.PREFS, Context.MODE_PRIVATE);
            BootCheck.Mode mode = BootCheck.Mode.read(prefs);
            String args = mode.arguments(prefs);
            if (args == null) return;
            String res = BootCheck.applyWithRetry(getApplicationContext(), args, 2, 500, false);
            String ts = new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date());
            prefs.edit().putString(BootCheck.KEY_STATUS, ts + " Route re-assert: " + res).apply();
            Log.i(TAG, "Route change re-assert: " + res);
        } catch (Throwable t) {
            Log.w(TAG, "re-assert err: " + t);
        }
    }

    @Override
    public void onDestroy() {
        if (audioManager != null && callback != null) {
            try { audioManager.unregisterAudioDeviceCallback(callback); } catch (Throwable ignored) {}
        }
        if (handler != null) handler.removeCallbacks(reassert);
        if (thread != null) thread.quitSafely();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}