package au.h6gt.audiotuner;

import android.car.Car;
import android.car.hardware.CarSensorEvent;
import android.car.hardware.CarSensorManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.ServiceConnection;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import java.util.function.Consumer;

final class GearCheck implements ServiceConnection {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable timeout = () -> finish("Car service timed out");
    private final String trigger;
    private final Consumer<String> report;
    private Car car;
    private boolean completed;

    private GearCheck(String trigger, Consumer<String> report) {
        this.trigger = trigger;
        this.report = report;
    }

    static void run(Context context, String trigger, Consumer<String> report) {
        GearCheck check = new GearCheck(trigger, report);
        check.handler.postDelayed(check.timeout, 5000);
        try {
            check.car = Car.createCar(context.getApplicationContext(), check);
            if (check.car == null) check.finish("Car service unavailable");
            else check.car.connect();
        } catch (Exception e) {
            check.finish(e.toString());
        }
    }

    @Override public void onServiceConnected(ComponentName name, IBinder binder) {
        if (completed) return;
        try {
            CarSensorManager sensors = (CarSensorManager) car.getCarManager(Car.SENSOR_SERVICE);
            CarSensorEvent event = sensors.getLatestSensorEvent(CarSensorManager.SENSOR_TYPE_GEAR);
            if (event == null || event.intValues == null || event.intValues.length == 0) {
                finish("No gear observation available");
                return;
            }
            int gear = event.intValues[0];
            finish("Reported gear " + gear + ", PARK=" + (gear == CarSensorEvent.GEAR_PARK)
                    + ", event time ns=" + event.timestamp
                    + ", elapsed time ns=" + SystemClock.elapsedRealtimeNanos());
        } catch (Exception e) {
            finish(e.toString());
        }
    }

    @Override public void onServiceDisconnected(ComponentName name) {
        finish("Car service disconnected");
    }

    private void finish(String message) {
        if (completed) return;
        completed = true;
        handler.removeCallbacks(timeout);
        try {
            if (car != null) car.disconnect();
        } finally {
            Log.i("H6GTAudioTuner", trigger + " " + message);
            report.accept(message);
        }
    }
}
