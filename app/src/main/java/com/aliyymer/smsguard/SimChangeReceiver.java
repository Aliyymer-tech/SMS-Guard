package com.aliyymer.smsguard;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import java.util.List;

public class SimChangeReceiver extends BroadcastReceiver {
    private static final String PREFS = "sms_guard";
    private static final String ACTION_SIM_STATE =
            "android.intent.action.SIM_STATE_CHANGED";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (!ACTION_SIM_STATE.equals(intent.getAction())) return;

        String state = intent.getStringExtra("ss");
        if (state != null
                && !"ABSENT".equalsIgnoreCase(state)
                && !"LOADED".equalsIgnoreCase(state)
                && !"READY".equalsIgnoreCase(state)) {
            return;
        }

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
        boolean simPresent = !fingerprint.isEmpty();
        boolean wasPresent = prefs.getBoolean("sim_present", true);

        if (!simPresent) {
            prefs.edit().putBoolean("sim_present", false).apply();

            boolean enabled = prefs.getBoolean("sim_removal_alert_enabled", true);
            boolean alreadyNotified =
                    prefs.getBoolean("sim_removed_notified", false);

            if (wasPresent && enabled && !alreadyNotified) {
                SecurityAlertActivity.showSimRemovalNotification(
                        context,
                        "SIM card was removed from this phone."
                );
                prefs.edit().putBoolean("sim_removed_notified", true).apply();
                save(prefs, "SIM REMOVAL DETECTED ✓ Notification shown.");
            } else if (!alreadyNotified) {
                save(prefs, "No active SIM detected.");
            }
            return;
        }

        // A SIM is present again. Store the new baseline silently.
        prefs.edit()
                .putBoolean("sim_present", true)
                .putBoolean("sim_removed_notified", false)
                .putString("sim_fingerprint", fingerprint)
                .apply();
    }

    private static String getSimFingerprint(Context context) {
        try {
            SubscriptionManager sm =
                    (SubscriptionManager) context.getSystemService(
                            Context.TELEPHONY_SUBSCRIPTION_SERVICE);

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

    private static void save(SharedPreferences prefs, String value) {
        prefs.edit().putString("last_event", value).apply();
    }
}
