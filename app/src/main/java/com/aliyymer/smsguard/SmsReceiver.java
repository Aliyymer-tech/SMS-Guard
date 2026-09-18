package com.aliyymer.smsguard;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.BatteryManager;
import android.telephony.SmsManager;
import android.telephony.SmsMessage;
import android.provider.Telephony;

public class SmsReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (!Telephony.Sms.Intents.SMS_RECEIVED_ACTION.equals(intent.getAction())) return;

        SmsMessage[] messages = Telephony.Sms.Intents.getMessagesFromIntent(intent);
        if (messages == null || messages.length == 0) return;

        StringBuilder bodyBuilder = new StringBuilder();
        String sender = messages[0].getOriginatingAddress();

        for (SmsMessage message : messages) {
            if (message != null && message.getMessageBody() != null) {
                bodyBuilder.append(message.getMessageBody());
            }
        }

        if (sender == null) return;

        String body = bodyBuilder.toString().trim();
        String[] parts = body.split("\\s+");

        if (parts.length != 2 || !"STATUS".equalsIgnoreCase(parts[0])) return;

        SharedPreferences prefs =
                context.getSharedPreferences("sms_guard", Context.MODE_PRIVATE);

        String pin = prefs.getString("security_pin", "");
        if (pin.isEmpty() || !pin.equals(parts[1])) return;

        BatteryManager battery =
                (BatteryManager) context.getSystemService(Context.BATTERY_SERVICE);

        int level = battery == null ? -1 :
                battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);

        String reply = "SMS Guard STATUS\nBattery: " +
                (level >= 0 ? level + "%" : "Unknown") +
                "\nDevice: Online";

        SmsManager.getDefault().sendTextMessage(
                sender, null, reply, null, null);
    }
}
