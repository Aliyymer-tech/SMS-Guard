package com.aliyymer.smsguard;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.location.LocationManager;
import android.os.Build;
import android.os.IBinder;

public class LocationMonitorService extends Service {
    private static final String CHANNEL_ID = "sms_guard_location";
    private static final int NOTIFICATION_ID = 1001;
    private static final long LOCATION_INTERVAL_MS = 10 * 60 * 1000L;

    private LocationManager locationManager;

    private final android.location.LocationListener locationListener =
            location -> saveLocation(location);

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannel();
        startAsForeground();
        startLocationUpdates();
    }

    private void startAsForeground() {
        Notification notification = new Notification.Builder(this, CHANNEL_ID)
                .setContentTitle("SMS Guard")
                .setContentText("Location security monitoring is active")
                .setSmallIcon(com.aliyymer.smsguard.R.drawable.ic_sms_guard)
                .setOngoing(true)
                .build();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            );
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }
    }

    @android.annotation.SuppressLint("MissingPermission")
    private void startLocationUpdates() {
        boolean fine = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
        boolean coarse = checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;

        if (!fine && !coarse) {
            stopSelf();
            return;
        }

        locationManager =
                (LocationManager) getSystemService(Context.LOCATION_SERVICE);

        if (locationManager == null) {
            stopSelf();
            return;
        }

        try {
            if (locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                locationManager.requestLocationUpdates(
                        LocationManager.GPS_PROVIDER,
                        LOCATION_INTERVAL_MS,
                        0f,
                        locationListener
                );
            }

            if (locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                locationManager.requestLocationUpdates(
                        LocationManager.NETWORK_PROVIDER,
                        LOCATION_INTERVAL_MS,
                        0f,
                        locationListener
                );
            }

            saveLastKnownLocation();
        } catch (Exception ignored) {
        }
    }

    @android.annotation.SuppressLint("MissingPermission")
    private void saveLastKnownLocation() {
        if (locationManager == null) return;

        android.location.Location best = null;

        try {
            android.location.Location gps =
                    locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER);
            android.location.Location network =
                    locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER);

            if (gps != null) best = gps;
            if (network != null &&
                    (best == null || network.getTime() > best.getTime())) {
                best = network;
            }
        } catch (Exception ignored) {
        }

        if (best != null) saveLocation(best);
    }

    private void saveLocation(android.location.Location location) {
        getSharedPreferences("sms_guard", MODE_PRIVATE)
                .edit()
                .putString("last_location_lat",
                        String.format(java.util.Locale.US, "%.6f", location.getLatitude()))
                .putString("last_location_lon",
                        String.format(java.util.Locale.US, "%.6f", location.getLongitude()))
                .putLong("last_location_time", location.getTime())
                .apply();
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "SMS Guard Location Monitoring",
                    NotificationManager.IMPORTANCE_LOW
            );
            channel.setDescription("Keeps location monitoring active for SMS Guard security.");
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) manager.createNotificationChannel(channel);
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        if (locationManager != null) {
            try {
                locationManager.removeUpdates(locationListener);
            } catch (Exception ignored) {
            }
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
