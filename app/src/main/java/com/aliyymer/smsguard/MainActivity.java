package com.aliyymer.smsguard;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {
    private static final int SMS_PERMISSION_REQUEST = 100;
    private static final String PREFS = "sms_guard";

    private TextView status;
    private TextView diagnostic;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        EditText pinInput = findViewById(R.id.pin_input);
        Button saveButton = findViewById(R.id.save_pin);
        Button permissionButton = findViewById(R.id.sms_permissions);
        status = findViewById(R.id.status_text);
        diagnostic = findViewById(R.id.diagnostic_text);

        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);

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

        if (receiveGranted && sendGranted) {
            refreshDiagnostics();
            return;
        }

        if (!receiveGranted || !sendGranted) {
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

            if (receiveGranted && sendGranted) {
                Toast.makeText(this, "SMS permissions granted ✓", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(
                        this,
                        "SMS permissions are still required. Use SMS PERMISSIONS below.",
                        Toast.LENGTH_LONG
                ).show();
            }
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

        String savedPin = prefs.getString("security_pin", "");
        if (!savedPin.isEmpty()) {
            status.setText("Security PIN is configured ✓");
        } else {
            status.setText("Security PIN is not configured");
        }

        String lastEvent = prefs.getString(
                "last_event",
                "No SMS has reached SMS Guard yet."
        );

        diagnostic.setText(
                "RECEIVE_SMS: " + (receiveGranted ? "GRANTED ✓" : "NOT GRANTED ✗") +
                "\nSEND_SMS: " + (sendGranted ? "GRANTED ✓" : "NOT GRANTED ✗") +
                "\n\nBackground receiver: READY ✓" +
                "\nSMS_RECEIVED is handled by SmsReceiver." +
                "\n\nLast event:\n" + lastEvent
        );
    }
}
