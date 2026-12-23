package au.h6gt.audiotuner;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.IBinder;
import android.util.Log;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

public final class BootService extends Service {
    private static final String TAG = "H6GTDtsPersist";
    private static final String CHANNEL_ID = "dts_boot";
    private static final int NOTIF_ID = 1;
    private static final long REAPPLY_DELAY_MS = 8000L;
    private static final long BOOT_SETTLE_MS = 8000L;

    private final AtomicBoolean running = new AtomicBoolean(false);

    @Override
    public void onCreate() {
        super.onCreate();
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) {
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL_ID, "DTS Startup", NotificationManager.IMPORTANCE_LOW);
            nm.createNotificationChannel(ch);
        }
        Notification notif = new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher)
                .setContentTitle("Audio Tuner")
                .setContentText("Applying startup audio profile")
                .build();
        startForeground(NOTIF_ID, notif);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (!running.compareAndSet(false, true)) {
            return START_NOT_STICKY;
        }
        // This service is foreground (startForeground in onCreate), so starting the
        // route watch from here is allowed under Android 9's background-service limit.
        // BootCheck's receiver cannot do it: at BOOT_COMPLETED the app is in background.
        try {
            startService(new Intent(this, AudioRouteWatchService.class));
        } catch (Exception e) {
            Log.w(TAG, "Failed to start AudioRouteWatchService", e);
        }
        final Context app = getApplicationContext();
        new Thread(() -> {
            try {
                SharedPreferences prefs = app.getSharedPreferences(BootCheck.PREFS, Context.MODE_PRIVATE);
                BootCheck.Mode mode = BootCheck.Mode.read(prefs);
                String args = mode.arguments(prefs);
                if (args == null) {
                    prefs.edit().putString(BootCheck.KEY_STATUS, "Boot skipped (disabled)").apply();
                    Log.i(TAG, "Boot skipped (disabled)");
                    return;
                }

                String res1 = BootCheck.applyWithRetry(app, args, 15, 2000, true);
                String ts1 = now();
                prefs.edit().putString(BootCheck.KEY_STATUS, ts1 + " Boot (1/2): " + res1).apply();
                Log.i(TAG, "Boot pass 1/2 result: " + res1 + " (" + mode.label + ")");

                try {
                    Thread.sleep(REAPPLY_DELAY_MS);
                } catch (InterruptedException ignored) {
                    return;
                }

                BootCheck.Mode mode2 = BootCheck.Mode.read(prefs);
                String args2 = mode2.arguments(prefs);
                if (args2 == null) {
                    return;
                }
                boolean waitHal = !"OK".equals(res1);
                String res2 = BootCheck.applyWithRetry(app, args2, 3, 2000, waitHal);
                String ts2 = now();
                prefs.edit().putString(BootCheck.KEY_STATUS, ts2 + " Boot (2/2): " + res2).apply();
                Log.i(TAG, "Boot pass 2/2 result: " + res2 + " (" + mode2.label + ")");

                // Final automatic re-assert after the boot passes settle. The ALE
                // re-anchors on each write and re-converges; without this the boot
                // leaves the leveler at its anchor (loud) until a manual re-apply.
                try {
                    Thread.sleep(BOOT_SETTLE_MS);
                } catch (InterruptedException ignored) {
                    return;
                }
                BootCheck.Mode mode3 = BootCheck.Mode.read(prefs);
                String args3 = mode3.arguments(prefs);
                if (args3 != null) {
                    String res3 = BootCheck.applyWithRetry(app, args3, 2, 500, false);
                    String ts3 = now();
                    prefs.edit().putString(BootCheck.KEY_STATUS, ts3 + " Boot settle: " + res3).apply();
                    Log.i(TAG, "Boot settle re-assert: " + res3);
                }
            } finally {
                running.set(false);
                stopForeground(true);
                stopSelf();
            }
        }, "dts-boot-apply").start();
        return START_NOT_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private static String now() {
        return new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date());
    }
}
