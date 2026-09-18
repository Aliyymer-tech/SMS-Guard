package com.aliyymer.smsguard;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.telephony.SmsManager;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import java.util.List;

public class SimChangeReceiver extends BroadcastReceiver {
    private static final String PREFS = "sms_guard";
    private static final String ACTION_SIM_STATE = "android.intent.action.SIM_STATE_CHANGED";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (!ACTION_SIM_STATE.equals(intent.getAction())) return;
        checkAndInitialize(context);
    }

    public static void checkAndInitialize(Context context) {
        SharedPreferences prefs =
                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);

        if (context.checkSelfPermission(Manifest.permission.READ_PHONE_STATE)
                != PackageManager.PERMISSION_GRANTED) {
            save(prefs, "SIM monitoring needs READ_PHONE_STATE permission.");
            return;
        }

        String fingerprint = getSimFingerprint(context);
        if (fingerprint.isEmpty()) {
            save(prefs, "SIM detected, but SIM identity is unavailable.");
            return;
        }

        String oldFingerprint = prefs.getString("sim_fingerprint", "");
        prefs.edit().putString("sim_fingerprint", fingerprint).apply();

        // First setup: establish the baseline, but do not send an alert.
        if (oldFingerprint.isEmpty()) return;

        if (!oldFingerprint.equals(fingerprint)) {
            String newNumber = getPhoneNumber(context);
            String trustedNumber = prefs.getString("trusted_number", "").trim();

            String alert =
                    "SMS Guard ALERT\n"
                    + "SIM card changed.\n"
                    + "New phone number: " + newNumber;

            save(prefs, "SIM CHANGE DETECTED. " + alert.replace("\n", " "));

            if (!trustedNumber.isEmpty()
                    && context.checkSelfPermission(Manifest.permission.SEND_SMS)
                    == PackageManager.PERMISSION_GRANTED) {
                try {
                    SmsManager sms = SmsManager.getDefault();
                    java.util.ArrayList<String> parts = sms.divideMessage(alert);
                    java.util.ArrayList<android.app.PendingIntent> sent =
                            new java.util.ArrayList<>();
                    for (int i = 0; i < parts.size(); i++) {
                        Intent sentIntent =
                                new Intent(context, SmsSendResultReceiver.class)
                                        .setAction("com.aliyymer.smsguard.SMS_SENT");
                        int flags = android.app.PendingIntent.FLAG_UPDATE_CURRENT;
                        if (android.os.Build.VERSION.SDK_INT >= 31) {
                            flags |= android.app.PendingIntent.FLAG_IMMUTABLE;
                        }
                        sent.add(android.app.PendingIntent.getBroadcast(
                                context, (int) (System.currentTimeMillis() + i),
                                sentIntent, flags));
                    }
                    sms.sendMultipartTextMessage(trustedNumber, null, parts, sent, null);
                    save(prefs, "SIM CHANGE DETECTED ✓ Alert SMS requested.");
                } catch (Exception e) {
                    save(prefs, "SIM CHANGE DETECTED, but alert SMS failed: "
                            + e.getClass().getSimpleName());
                }
            } else {
                save(prefs, "SIM CHANGE DETECTED, but no trusted number or SEND_SMS permission.");
            }
        }
    }

    private static String getSimFingerprint(Context context) {
        try {
            SubscriptionManager sm =
                    (SubscriptionManager) context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE);
            if (sm == null) return "";

            List<SubscriptionInfo> list = sm.getActiveSubscriptionInfoList();
            if (list == null || list.isEmpty()) return "";

            StringBuilder b = new StringBuilder();
            for (SubscriptionInfo info : list) {
                b.append(info.getSubscriptionId()).append("|");
                String icc = info.getIccId();
                if (icc != null) b.append(icc);
                b.append(";").append(info.getCarrierName()).append(";");
            }
            return b.toString();
        } catch (SecurityException e) {
            return "";
        } catch (Exception e) {
            return "";
        }
    }

    private static String getPhoneNumber(Context context) {
        if (context.checkSelfPermission(Manifest.permission.READ_PHONE_NUMBERS)
                != PackageManager.PERMISSION_GRANTED
                && context.checkSelfPermission(Manifest.permission.READ_PHONE_STATE)
                != PackageManager.PERMISSION_GRANTED) {
            return "Unavailable (permission required)";
        }

        try {
            SubscriptionManager sm =
                    (SubscriptionManager) context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE);
            if (sm == null) return "Unavailable";

            List<SubscriptionInfo> list = sm.getActiveSubscriptionInfoList();
            if (list != null && !list.isEmpty()) {
                String number = list.get(0).getNumber();
                if (number != null && !number.trim().isEmpty()) return number;
            }
        } catch (Exception ignored) {
        }
        return "Unavailable (SIM/network did not provide the number)";
    }

    private static void save(SharedPreferences prefs, String value) {
        prefs.edit().putString("last_event", value).apply();
    }
}
