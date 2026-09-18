package com.aliyymer.smsguard;

import android.Manifest;
import android.app.Activity;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {
    private static final int SMS_PERMISSION_REQUEST = 100;
    private static final String PREFS = "sms_guard";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        EditText pinInput = findViewById(R.id.pin_input);
        Button saveButton = findViewById(R.id.save_pin);
        TextView status = findViewById(R.id.status_text);

        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        String savedPin = prefs.getString("security_pin", "");
        if (!savedPin.isEmpty()) {
            status.setText("Security PIN is configured ✓");
        }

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
        });

        if (checkSelfPermission(Manifest.permission.RECEIVE_SMS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] {
                    Manifest.permission.RECEIVE_SMS,
                    Manifest.permission.READ_SMS,
                    Manifest.permission.SEND_SMS
            }, SMS_PERMISSION_REQUEST);
        }
    }
}
