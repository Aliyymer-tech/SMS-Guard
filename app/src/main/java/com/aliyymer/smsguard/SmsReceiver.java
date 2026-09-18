package com.aliyymer.smsguard;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.BatteryManager;
import android.telephony.SmsManager;
import android.telephony.SmsMessage;

public class SmsReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (!"android.provider.Telephony.SMS_RECEIVED".equals(intent.getAction())) return;

        Object[] pdus = (Object[]) intent.getExtras().get("pdus");
        if (pdus == null || pdus.length == 0) return;

        String format = intent.getStringExtra("format");
        SmsMessage sms = SmsMessage.createFromPdu((byte[]) pdus[0], format);
        if (sms == null) return;

        String body = sms.getMessageBody() == null ? "" : sms.getMessageBody().trim();
        String sender = sms.getOriginatingAddress();
        if (sender == null) return;

        String[] parts = body.split("\\s+");
        if (parts.length != 2 || !"STATUS".equalsIgnoreCase(parts[0])) return;

        SharedPreferences prefs = context.getSharedPreferences("sms_guard", Context.MODE_PRIVATE);
        String pin = prefs.getString("security_pin", "");
        if (pin.isEmpty() || !pin.equals(parts[1])) return;

        BatteryManager battery = (BatteryManager) context.getSystemService(Context.BATTERY_SERVICE);
        int level = battery == null ? -1 :
                battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);

        String reply = "SMS Guard STATUS\\nBattery: " +
                (level >= 0 ? level + "%" : "Unknown") +
                "\\nDevice: Online";

        SmsManager.getDefault().sendTextMessage(sender, null, reply, null, null);
    }
}
