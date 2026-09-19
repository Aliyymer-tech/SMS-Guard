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
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {
    private static final int SMS_PERMISSION_REQUEST = 100;
    private static final int LOCATION_PERMISSION_REQUEST = 101;
    private static final String PREFS = "sms_guard";

    private TextView status;
    private TextView diagnostic;

    private TextView securityPinStatus;
    private TextView receiveSmsStatus;
    private TextView sendSmsStatus;
    private TextView phoneStateStatus;
    private TextView locationStatus;
    private TextView backgroundLocationStatus;
    private TextView lastEventText;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        EditText pinInput = findViewById(R.id.pin_input);
        EditText trustedNumberInput = findViewById(R.id.trusted_number_input);
        Button saveSettings = findViewById(R.id.save_settings);
        Button permissionButton = findViewById(R.id.sms_permissions);

        status = new TextView(this);
        diagnostic = new TextView(this);

        securityPinStatus = findViewById(R.id.status_security_pin);
        receiveSmsStatus = findViewById(R.id.status_receive_sms);
        sendSmsStatus = findViewById(R.id.status_send_sms);
        phoneStateStatus = findViewById(R.id.status_phone_state);
        locationStatus = findViewById(R.id.status_location);
        backgroundLocationStatus = findViewById(R.id.status_bg_location);
        lastEventText = findViewById(R.id.last_event_text);

        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        trustedNumberInput.setText(prefs.getString("trusted_number", ""));

        saveSettings.setOnClickListener(v -> {
            String pin = pinInput.getText().toString().trim();
            String number = trustedNumberInput.getText().toString().trim();

            if (!pin.isEmpty()) {
                if (!pin.matches("\\d{4,}")) {
                    pinInput.setError("Use at least 4 digits");
                    return;
                }
                prefs.edit().putString("security_pin", pin).apply();
                pinInput.setText("");
            }

            if (!number.isEmpty()) {
                if (number.length() < 5) {
                    trustedNumberInput.setError("Enter a valid phone number");
                    return;
                }
                prefs.edit().putString("trusted_number", number).apply();
            }

            Toast.makeText(this, "Settings saved", Toast.LENGTH_SHORT).show();
            SimChangeReceiver.checkAndInitialize(this);
            refreshDiagnostics();
        });

        permissionButton.setOnClickListener(v -> requestOrOpenSmsPermissions());

        requestOrOpenSmsPermissions();
        requestLocationPermissions();
        SimChangeReceiver.checkAndInitialize(this);
        refreshDiagnostics();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshDiagnostics();
        SimChangeReceiver.checkAndInitialize(this);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            refreshDiagnostics();
        }
    }

    private void requestOrOpenSmsPermissions() {
        boolean receiveGranted =
                checkSelfPermission(Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED;
        boolean sendGranted =
                checkSelfPermission(Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED;
        boolean phoneStateGranted =
                checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED;
        boolean phoneNumberGranted =
                Build.VERSION.SDK_INT < Build.VERSION_CODES.O
                        || checkSelfPermission(Manifest.permission.READ_PHONE_NUMBERS) == PackageManager.PERMISSION_GRANTED;

        if (receiveGranted && sendGranted && phoneStateGranted && phoneNumberGranted) {
            refreshDiagnostics();
            return;
        }

        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        boolean requestedBefore = prefs.getBoolean("permissions_requested", false);

        if (requestedBefore && !receiveGranted && !sendGranted) {
            openAppSettings();
            return;
        }

        prefs.edit().putBoolean("permissions_requested", true).apply();

        try {
            requestPermissions(
                    new String[]{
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
    }

    private void requestLocationPermissions() {
        boolean fineGranted =
                checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        boolean coarseGranted =
                checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;

        if (!fineGranted && !coarseGranted) {
            requestPermissions(
                    new String[]{
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                    },
                    LOCATION_PERMISSION_REQUEST
            );
        }
    }

    @Override
    public void onRequestPermissionsResult(
            int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        refreshDiagnostics();

        if (requestCode == SMS_PERMISSION_REQUEST) {
            boolean receiveGranted =
                    checkSelfPermission(Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED;
            boolean sendGranted =
                    checkSelfPermission(Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED;
            boolean phoneStateGranted =
                    checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED;

            Toast.makeText(
                    this,
                    receiveGranted && sendGranted && phoneStateGranted
                            ? "SMS/phone permissions granted ✓"
                            : "Some SMS/phone permissions are still not granted.",
                    Toast.LENGTH_LONG
            ).show();
        } else if (requestCode == LOCATION_PERMISSION_REQUEST) {
            boolean locationGranted =
                    checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                            || checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;

            Toast.makeText(
                    this,
                    locationGranted
                            ? "Location permission granted ✓"
                            : "Location permission is required for GPS.",
                    Toast.LENGTH_LONG
            ).show();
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
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);

        boolean receiveGranted =
                checkSelfPermission(Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED;
        boolean sendGranted =
                checkSelfPermission(Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED;
        boolean phoneStateGranted =
                checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED;
        boolean locationGranted =
                checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                        || checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        boolean backgroundLocationGranted =
                Build.VERSION.SDK_INT < Build.VERSION_CODES.Q
                        || checkSelfPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED;

        String savedPin = prefs.getString("security_pin", "");
        String trustedNumber = prefs.getString("trusted_number", "").trim();
        String lastEvent = prefs.getString(
                "last_event",
                "No SMS has reached SMS Guard yet."
        );
        lastEventText.setText("LAST EVENT: " + lastEvent);

        setStatus(securityPinStatus, savedPin.isEmpty(), "CONFIGURED", "NOT CONFIGURED");
        setStatus(receiveSmsStatus, receiveGranted, "GRANTED", "NOT GRANTED");
        setStatus(sendSmsStatus, sendGranted, "GRANTED", "NOT GRANTED");
        setStatus(phoneStateStatus, phoneStateGranted, "GRANTED", "NOT GRANTED");
        setStatus(locationStatus, locationGranted, "GRANTED", "NOT GRANTED");
        setStatus(
                backgroundLocationStatus,
                backgroundLocationGranted,
                "GRANTED",
                locationGranted ? "ALLOW IN SETTINGS" : "WAITING FOR LOCATION"
        );

        diagnostic.setText(
                "RECEIVE_SMS: " + (receiveGranted ? "GRANTED ✓" : "NOT GRANTED ✗") +
                "\nSEND_SMS: " + (sendGranted ? "GRANTED ✓" : "NOT GRANTED ✗") +
                "\nREAD_PHONE_STATE: " + (phoneStateGranted ? "GRANTED ✓" : "NOT GRANTED ✗") +
                "\nTrusted alert number: " + (trustedNumber.isEmpty() ? "NOT SET ✗" : "SET ✓") +
                "\nLocation: " + (locationGranted ? "GRANTED ✓" : "NOT GRANTED ✗") +
                "\nBackground location: " + (backgroundLocationGranted ? "GRANTED ✓" : "NOT GRANTED ✗") +
                "\n\nBackground receiver: READY ✓" +
                "\nSMS_RECEIVED is handled by SmsReceiver." +
                "\nSIM_STATE_CHANGED is handled by SimChangeReceiver." +
                "\n\nLast event:\n" + lastEvent
        );
    }

    private void setStatus(TextView view, boolean notConfigured, String good, String bad) {
        if (notConfigured) {
            view.setText("✗ " + bad);
            view.setTextColor(0xFF888888);
        } else {
            view.setText("✓ " + good);
            view.setTextColor(0xFF00E676);
        }
    }
}