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

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        EditText pinInput = findViewById(R.id.pin_input);
        Button saveButton = findViewById(R.id.save_pin);
        Button permissionButton = findViewById(R.id.sms_permissions);\n        EditText trustedNumberInput = findViewById(R.id.trusted_number_input);\n        Button saveTrustedNumber = findViewById(R.id.save_trusted_number);
        status = findViewById(R.id.status_text);
        diagnostic = findViewById(R.id.diagnostic_text);

        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);\n\n        trustedNumberInput.setText(prefs.getString("trusted_number", ""));\n        saveTrustedNumber.setOnClickListener(v -> {\n            String number = trustedNumberInput.getText().toString().trim();\n            if (number.length() < 5) {\n                trustedNumberInput.setError("Enter a valid phone number");\n                return;\n            }\n            prefs.edit().putString("trusted_number", number).apply();\n            status.setText("Trusted alert number saved ✓");\n            Toast.makeText(this, "Alert number saved", Toast.LENGTH_SHORT).show();\n            SimChangeReceiver.checkAndInitialize(this);\n            refreshDiagnostics();\n        });

        saveButton.setOnClickListener(v -> {
            String pin = pinInput.getText().toString().trim();
            if (!pin.matches("\\d{4,}")) {
                pinInput.setError("Use at least 4 digits");
                return;
            }
            prefs.edit().putString("security_pin", pin).apply();
            pinInput.setText("");
            status.setText("Security PIN saved ✓");
            Toast.makeText(this, "PIN saved", Toast.LENGTH_SHORT).show();
            refreshDiagnostics();
        });

        permissionButton.setOnClickListener(v -> requestOrOpenSmsPermissions());

        requestOrOpenSmsPermissions();
        requestLocationPermissions();
        refreshDiagnostics();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshDiagnostics();
    }

    private void requestOrOpenSmsPermissions() {
        boolean receiveGranted =
                checkSelfPermission(Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED;
        boolean sendGranted =
                checkSelfPermission(Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED;

        boolean phoneStateGranted = checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED;
        boolean phoneNumberGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.O
                || checkSelfPermission(Manifest.permission.READ_PHONE_NUMBERS) == PackageManager.PERMISSION_GRANTED;

        if (receiveGranted && sendGranted && phoneStateGranted && phoneNumberGranted) {
            refreshDiagnostics();
            return;
        }

        try {
            requestPermissions(
                    new String[]{
                            Manifest.permission.RECEIVE_SMS,
                            Manifest.permission.SEND_SMS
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
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                && checkSelfPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            // Background location is requested separately by Android on newer versions.
            // The app can still show its current permission state in diagnostics.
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

            Toast.makeText(
                    this,
                    receiveGranted && sendGranted
                            ? "SMS permissions granted ✓"
                            : "SMS permissions are still required.",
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
        boolean locationGranted =
                checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                        || checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        boolean backgroundLocationGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q
                || checkSelfPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED;

        String savedPin = prefs.getString("security_pin", "");
        status.setText(savedPin.isEmpty()
                ? "Security PIN is not configured"
                : "Security PIN is configured ✓");

        String lastEvent = prefs.getString(
                "last_event",
                "No SMS has reached SMS Guard yet."
        );

        diagnostic.setText(
                "RECEIVE_SMS: " + (receiveGranted ? "GRANTED ✓" : "NOT GRANTED ✗") +
                "\nSEND_SMS: " + (sendGranted ? "GRANTED ✓" : "NOT GRANTED ✗") +
                "\nREAD_PHONE_STATE: " + (phoneStateGranted ? "GRANTED ✓" : "NOT GRANTED ✗") +
                "\nLocation: " + (locationGranted ? "GRANTED ✓" : "NOT GRANTED ✗") +
                "\nBackground location: " + (backgroundLocationGranted ? "GRANTED ✓" : "NOT GRANTED ✗") +
                "\n\nBackground receiver: READY ✓" +
                "\nSMS_RECEIVED is handled by SmsReceiver." +
                "\n\nLast event:\n" + lastEvent
        );
    }
}
