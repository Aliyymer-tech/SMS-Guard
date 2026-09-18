package com.aliyymer.smsguard;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.BatteryManager;
import android.telephony.SmsManager;
import android.telephony.SmsMessage;
import android.provider.Telephony;
import android.telephony.SubscriptionManager;

public class SmsReceiver extends BroadcastReceiver {
    private static final String PREFS = "sms_guard";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (!Telephony.Sms.Intents.SMS_RECEIVED_ACTION.equals(intent.getAction())) return;

        SharedPreferences prefs =
                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);

        SmsMessage[] messages = Telephony.Sms.Intents.getMessagesFromIntent(intent);
        if (messages == null || messages.length == 0) {
            saveEvent(prefs, "SMS broadcast arrived, but no message parts were found.");
            return;
        }

        StringBuilder bodyBuilder = new StringBuilder();
        for (SmsMessage message : messages) {
            if (message != null && message.getMessageBody() != null) {
                bodyBuilder.append(message.getMessageBody());
            }
        }

        String body = bodyBuilder.toString().trim();
        String[] parts = body.split("\\s+");

        if (parts.length != 2 || !"STATUS".equalsIgnoreCase(parts[0])) {
            saveEvent(prefs, "SMS received, but command was not recognized.");
            return;
        }

        String pin = prefs.getString("security_pin", "");
        if (pin.isEmpty()) {
            saveEvent(prefs, "STATUS received, but no security PIN is configured.");
            return;
        }

        if (!pin.equals(parts[1])) {
            saveEvent(prefs, "STATUS received, but PIN was incorrect.");
            return;
        }

        BatteryManager battery =
                (BatteryManager) context.getSystemService(Context.BATTERY_SERVICE);

        int level = battery == null ? -1 :
                battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);

        String reply = "SMS Guard STATUS\nBattery: " +
                (level >= 0 ? level + "%" : "Unknown") +
                "\nDevice: Online";

        try {
            int subId = intent.getIntExtra(
                    SubscriptionManager.EXTRA_SUBSCRIPTION_INDEX,
                    SubscriptionManager.INVALID_SUBSCRIPTION_ID
            );

            SmsManager smsManager;
            if (subId != SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
                smsManager = SmsManager.getSmsManagerForSubscriptionId(subId);
            } else {
                smsManager = SmsManager.getDefault();
            }

            String sender = messages[0].getOriginatingAddress();
            if (sender == null || sender.isEmpty()) {
                saveEvent(prefs, "STATUS accepted, but sender number was unavailable.");
                return;
            }

            smsManager.sendTextMessage(sender, null, reply, null, null);
            saveEvent(prefs, "STATUS accepted ✓ Reply sent.");
        } catch (SecurityException e) {
            saveEvent(prefs, "STATUS accepted, but Android blocked SMS sending (SEND_SMS permission).");
        } catch (Exception e) {
            saveEvent(prefs, "STATUS accepted, but reply could not be sent: " + e.getClass().getSimpleName());
        }
    }

    private void saveEvent(SharedPreferences prefs, String event) {
        prefs.edit().putString("last_event", event).apply();
    }
}
