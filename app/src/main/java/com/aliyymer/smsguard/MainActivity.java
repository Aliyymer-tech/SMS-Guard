package com.aliyymer.smsguard;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {
    private static final int SMS_PERMISSION_REQUEST = 100;
    private static final int LOCATION_PERMISSION_REQUEST = 101;
    private static final int NOTIFICATION_PERMISSION_REQUEST = 102;
    private static final String PREFS = "sms_guard";

    private TextView securityPinStatus, receiveSmsStatus, sendSmsStatus;
    private TextView phoneStateStatus, locationStatus, backgroundLocationStatus;
    private TextView trustedNumberStatus, lastEventText, securityFeaturesStatus;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        EditText pinInput = findViewById(R.id.pin_input);
        EditText trustedNumberInput = findViewById(R.id.trusted_number_input);
        Button saveSettings = findViewById(R.id.save_settings);
        Button saveAlertNumber = findViewById(R.id.save_alert_number);
        Button permissionButton = findViewById(R.id.sms_permissions);

        Switch locationMonitorToggle = findViewById(R.id.location_monitor_toggle);
        Switch simRemovalToggle = findViewById(R.id.sim_removal_toggle);
        Switch antiTheftToggle = findViewById(R.id.anti_theft_toggle);
        EditText antiTheftMessage = findViewById(R.id.anti_theft_message);
        Button saveSecurityFeatures = findViewById(R.id.save_security_features);

        securityPinStatus = findViewById(R.id.status_security_pin);
        receiveSmsStatus = findViewById(R.id.status_receive_sms);
        sendSmsStatus = findViewById(R.id.status_send_sms);
        phoneStateStatus = findViewById(R.id.status_phone_state);
        locationStatus = findViewById(R.id.status_location);
        backgroundLocationStatus = findViewById(R.id.status_bg_location);
        trustedNumberStatus = findViewById(R.id.status_trusted_number);
        lastEventText = findViewById(R.id.last_event_text);
        securityFeaturesStatus = findViewById(R.id.status_security_features);

        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);

        trustedNumberInput.setText(prefs.getString("trusted_number", ""));
        locationMonitorToggle.setChecked(
                prefs.getBoolean("location_monitor_enabled", true));
        simRemovalToggle.setChecked(
                prefs.getBoolean("sim_removal_alert_enabled", true));
        antiTheftToggle.setChecked(
                prefs.getBoolean("anti_theft_enabled", true));
        antiTheftMessage.setText(
                prefs.getString(
                        "anti_theft_message",
                        "THIS PHONE IS PROTECTED.\nPlease return this phone to its owner."
                ));

        saveSettings.setOnClickListener(v -> {
            String pin = pinInput.getText().toString().trim();

            if (pin.isEmpty()) {
                pinInput.setError("Enter a PIN");
                return;
            }

            if (!pin.matches("\\d{4,}")) {
                pinInput.setError("Use at least 4 digits");
                return;
            }

            prefs.edit().putString("security_pin", pin).apply();
            pinInput.setText("");

            Toast.makeText(this, "Security PIN saved ✓", Toast.LENGTH_SHORT).show();
            refreshDiagnostics();
        });

        saveAlertNumber.setOnClickListener(v -> {
            String number = trustedNumberInput.getText().toString().trim();

            if (number.length() < 5) {
                trustedNumberInput.setError("Enter a valid phone number");
                return;
            }

            prefs.edit().putString("trusted_number", number).apply();

            Toast.makeText(this,
                    "Trusted alert number saved ✓",
                    Toast.LENGTH_SHORT).show();

            SimChangeReceiver.checkAndInitialize(this);
            refreshDiagnostics();
        });

        saveSecurityFeatures.setOnClickListener(v -> {
            prefs.edit()
                    .putBoolean(
                            "location_monitor_enabled",
                            locationMonitorToggle.isChecked())
                    .putBoolean(
                            "sim_removal_alert_enabled",
                            simRemovalToggle.isChecked())
                    .putBoolean(
                            "anti_theft_enabled",
                            antiTheftToggle.isChecked())
                    .putString(
                            "anti_theft_message",
                            antiTheftMessage.getText().toString().trim())
                    .apply();

            if (locationMonitorToggle.isChecked()) {
                startLocationMonitorIfAllowed();
            } else {
                stopService(new Intent(this, LocationMonitorService.class));
            }

            Toast.makeText(
                    this,
                    "Security settings saved ✓",
                    Toast.LENGTH_SHORT
            ).show();

            SimChangeReceiver.checkAndInitialize(this);
            refreshDiagnostics();
        });

        permissionButton.setOnClickListener(v -> requestOrOpenPermissions());

        requestOrOpenPermissions();
        startLocationMonitorIfAllowed();
        SimChangeReceiver.checkAndInitialize(this);
        refreshDiagnostics();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshDiagnostics();
        startLocationMonitorIfAllowed();
        SimChangeReceiver.checkAndInitialize(this);
    }

    private void startLocationMonitorIfAllowed() {
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        if (!prefs.getBoolean("location_monitor_enabled", true)) return;
        if (!locationGranted()) return;

        try {
            Intent intent = new Intent(this, LocationMonitorService.class);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(intent);
            } else {
                startService(intent);
            }
        } catch (Exception ignored) {
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) refreshDiagnostics();
    }

    private boolean granted(String permission) {
        return checkSelfPermission(permission)
                == PackageManager.PERMISSION_GRANTED;
    }

    private boolean smsPermissionsGranted() {
        boolean phoneNumber = Build.VERSION.SDK_INT < Build.VERSION_CODES.O
                || granted(Manifest.permission.READ_PHONE_NUMBERS);

        return granted(Manifest.permission.RECEIVE_SMS)
                && granted(Manifest.permission.SEND_SMS)
                && granted(Manifest.permission.READ_PHONE_STATE)
                && phoneNumber;
    }

    private boolean locationGranted() {
        return granted(Manifest.permission.ACCESS_FINE_LOCATION)
                || granted(Manifest.permission.ACCESS_COARSE_LOCATION);
    }

    private boolean backgroundLocationGranted() {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.Q
                || granted(Manifest.permission.ACCESS_BACKGROUND_LOCATION);
    }

    private boolean notificationGranted() {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
                || granted(Manifest.permission.POST_NOTIFICATIONS);
    }

    private void requestOrOpenPermissions() {
        if (!smsPermissionsGranted()) {
            SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
            boolean requestedBefore =
                    prefs.getBoolean("permissions_requested", false);

            boolean receive = granted(Manifest.permission.RECEIVE_SMS);
            boolean send = granted(Manifest.permission.SEND_SMS);

            if (requestedBefore && !receive && !send) {
                openAppSettings();
                return;
            }

            prefs.edit()
                    .putBoolean("permissions_requested", true)
                    .apply();

            try {
                requestPermissions(
                        new String[] {
                                Manifest.permission.RECEIVE_SMS,
                                Manifest.permission.SEND_SMS,
                                Manifest.permission.READ_PHONE_STATE,
                                Manifest.permission.READ_PHONE_NUMBERS
                        },
                        SMS_PERMISSION_REQUEST
                );
            } catch (Exception e) {
                openAppSettings();
            }
            return;
        }

        if (!locationGranted()) {
            requestLocationPermission();
        } else {
            requestNotificationPermission();
        }
        refreshDiagnostics();
    }

    private void requestLocationPermission() {
        if (locationGranted()) {
            refreshDiagnostics();
            return;
        }

        try {
            requestPermissions(
                    new String[] {
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                    },
                    LOCATION_PERMISSION_REQUEST
            );
        } catch (Exception e) {
            openAppSettings();
        }
    }

    private void requestNotificationPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return;
        if (notificationGranted()) return;

        try {
            requestPermissions(
                    new String[] { Manifest.permission.POST_NOTIFICATIONS },
                    NOTIFICATION_PERMISSION_REQUEST
            );
        } catch (Exception ignored) {
        }
    }

    @Override
    public void onRequestPermissionsResult(
            int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(
                requestCode, permissions, grantResults);

        refreshDiagnostics();

        if (requestCode == SMS_PERMISSION_REQUEST) {
            if (smsPermissionsGranted()) {
                Toast.makeText(
                        this,
                        "SMS/phone permissions granted ✓",
                        Toast.LENGTH_SHORT
                ).show();

                if (locationGranted()) {
                    requestNotificationPermission();
                    startLocationMonitorIfAllowed();
                } else {
                    requestLocationPermission();
                }
            } else {
                Toast.makeText(
                        this,
                        "Some SMS/phone permissions are still restricted.",
                        Toast.LENGTH_LONG
                ).show();
            }
        } else if (requestCode == LOCATION_PERMISSION_REQUEST) {
            Toast.makeText(
                    this,
                    locationGranted()
                            ? "Location permission granted ✓"
                            : "Location permission is still not granted.",
                    Toast.LENGTH_SHORT
            ).show();

            requestNotificationPermission();
            refreshDiagnostics();
            startLocationMonitorIfAllowed();
        }
    }

    private void openAppSettings() {
        Intent intent = new Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + getPackageName())
        );
        startActivity(intent);
    }

    private void refreshDiagnostics() {
        SharedPreferences prefs =
                getSharedPreferences(PREFS, MODE_PRIVATE);

        boolean receive = granted(Manifest.permission.RECEIVE_SMS);
        boolean send = granted(Manifest.permission.SEND_SMS);
        boolean phoneState = granted(Manifest.permission.READ_PHONE_STATE);
        boolean location = locationGranted();
        boolean background = backgroundLocationGranted();

        String savedPin = prefs.getString("security_pin", "");
        String lastEvent = prefs.getString(
                "last_event",
                "No SMS has reached SMS Guard yet."
        );

        lastEventText.setText("LAST EVENT: " + lastEvent);

        setStatusLine(
                securityPinStatus,
                !savedPin.isEmpty(),
                "Security PIN is configured ✓",
                "Security PIN is not configured ✗"
        );
        setStatusLine(
                receiveSmsStatus,
                receive,
                "RECEIVE_SMS: GRANTED ✓",
                "RECEIVE_SMS: NOT GRANTED ✗"
        );
        setStatusLine(
                sendSmsStatus,
                send,
                "SEND_SMS: GRANTED ✓",
                "SEND_SMS: NOT GRANTED ✗"
        );
        setStatusLine(
                phoneStateStatus,
                phoneState,
                "READ_PHONE_STATE: GRANTED ✓",
                "READ_PHONE_STATE: NOT GRANTED ✗"
        );

        String trustedNumber = prefs.getString("trusted_number", "");
        setStatusLine(
                trustedNumberStatus,
                !trustedNumber.isEmpty(),
                "Trusted alert number: SET ✓",
                "Trusted alert number: NOT SET ✗"
        );

        setStatusLine(
                locationStatus,
                location,
                "Location: GRANTED ✓",
                "Location: NOT GRANTED ✗"
        );

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                && location
                && !background) {
            backgroundLocationStatus.setText(
                    "Background location: ALLOW IN SETTINGS");
            backgroundLocationStatus.setTextColor(0xFFFFC107);
        } else {
            setStatusLine(
                    backgroundLocationStatus,
                    background,
                    "Background location: GRANTED ✓",
                    "Background location: NOT GRANTED ✗"
            );
        }

        boolean locationMonitor =
                prefs.getBoolean("location_monitor_enabled", true);
        boolean simAlert =
                prefs.getBoolean("sim_removal_alert_enabled", true);
        boolean antiTheft =
                prefs.getBoolean("anti_theft_enabled", true);

        securityFeaturesStatus.setText(
                "Location monitor: "
                        + (locationMonitor ? "10 minutes ✓" : "OFF")
                        + "\nSIM removal notification: "
                        + (simAlert ? "ON ✓" : "OFF")
                        + "\nAnti-theft alert: "
                        + (antiTheft ? "ON ✓" : "OFF")
                        + "\nRemote commands: STATUS • LOCATION • ALERT • ALARM • LOST • FOUND"
        );

        if (notificationGranted()) {
            securityFeaturesStatus.setTextColor(0xFFD8DBE6);
        } else {
            securityFeaturesStatus.setTextColor(0xFFFFC107);
        }
    }

    private void setStatusLine(
            TextView view,
            boolean granted,
            String good,
            String bad) {

        view.setText(granted ? good : bad);
        view.setTextColor(
                granted ? 0xFFD8DBE6 : 0xFFFF6B6B
        );
    }
}
