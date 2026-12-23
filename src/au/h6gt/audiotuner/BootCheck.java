package au.h6gt.audiotuner;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.util.Log;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public final class BootCheck extends BroadcastReceiver {
    private static final String TAG = "H6GTDtsPersist";
    static final String PREFS = "dts_prefs";
    static final String KEY_ENABLED = "boot_enabled";
    static final String KEY_BOOT_MODE = "boot_mode";
    static final String KEY_BOOT_PROFILE = "boot_profile";
    static final String KEY_ARGS = "dts_args";
    static final String KEY_CUSTOM_ARGS = "custom_args";
    static final String KEY_LABEL = "profile_label";
    static final String KEY_STATUS = "last_status";

    // Initial editor values, not a factory DSP snapshot.
    static final String DEFAULT_ARGS = "2 20 0.1 0 200 0.1 0 1000 0.1 0 0 0 0 0 0 0 1 -3 1";

    enum Mode {
        OFF("Off"), MUSIC("MUSIC only"), PROFILE("Saved profile");

        final String label;

        Mode(String label) {
            this.label = label;
        }

        static Mode read(SharedPreferences prefs) {
            String saved = prefs.getString(KEY_BOOT_MODE, null);
            if (MUSIC.name().equals(saved)) return MUSIC;
            if (PROFILE.name().equals(saved)) return PROFILE;
            if (saved != null) return OFF;
            return prefs.getBoolean(KEY_ENABLED, false) ? PROFILE : OFF;
        }

        String arguments(SharedPreferences prefs) {
            switch (this) {
                case MUSIC:
                    return DEFAULT_ARGS + " MODE";
                case PROFILE:
                    return prefs.getString(KEY_BOOT_PROFILE, prefs.getString(KEY_ARGS, DEFAULT_ARGS));
                default:
                    return null;
            }
        }
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        final Context app = context.getApplicationContext();
        final SharedPreferences prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        final Mode mode = Mode.read(prefs);
        final String args = mode.arguments(prefs);
        if (args == null) {
            prefs.edit().putString(KEY_STATUS, "Boot skipped (disabled)").apply();
            Log.i(TAG, "Boot skipped (disabled)");
            return;
        }
        try {
            app.startForegroundService(new Intent(app, BootService.class));
        } catch (Exception e) {
            String ts = new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date());
            prefs.edit().putString(KEY_STATUS, ts + " Boot: ERR: " + e.getMessage()).apply();
            Log.e(TAG, "Failed to start BootService", e);
        }
    }

    static String applyWithRetry(Context ctx, String args, int attempts, int delayMs, boolean waitAudioHal) {
        String apkPath = ctx.getApplicationInfo().sourceDir;
        String switchCmd = "CLASSPATH=" + apkPath + ":/system/framework/aptiv.support.car.jar "
                + "app_process /system/bin au.h6gt.audiotuner.DtsSwitch " + args + " 2>&1";
        String cmd = waitAudioHal
                ? "if [ \"$(getprop init.svc.aptiv-audiocontrol-1-0)\" = \"running\" ]; then sleep 2; "
                        + switchCmd + "; else echo HAL_NOT_READY; fi"
                : switchCmd;
        String lastErr = "not run";
        for (int i = 0; i < attempts; i++) {
            try {
                String out = LocalAdbShell.exec(cmd, 10000);
                android.util.Log.i("DtsSend", out);
                if (out.contains("Sent DTS config:")) {
                    return "OK";
                }
                lastErr = out.isEmpty() ? "empty output" : out;
            } catch (Exception e) {
                lastErr = e.getClass().getSimpleName() + ": " + e.getMessage();
            }
            if (i + 1 < attempts) {
                try { Thread.sleep(delayMs); } catch (InterruptedException ignored) { break; }
            }
        }
        return "ERR: " + lastErr;
    }
}
