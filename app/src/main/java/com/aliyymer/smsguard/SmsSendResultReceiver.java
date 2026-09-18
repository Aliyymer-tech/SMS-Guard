package com.aliyymer.smsguard;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.telephony.SmsManager;

public class SmsSendResultReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (!"com.aliyymer.smsguard.SMS_SENT".equals(intent.getAction())) return;

        SharedPreferences prefs =
                context.getSharedPreferences("sms_guard", Context.MODE_PRIVATE);

        String event;
        switch (getResultCode()) {
            case Activity.RESULT_OK:
                event = "STATUS accepted ✓ SMS sent successfully.";
                break;
            case SmsManager.RESULT_ERROR_GENERIC_FAILURE:
                event = "STATUS accepted, but SMS send failed: generic failure.";
                break;
            case SmsManager.RESULT_ERROR_NO_SERVICE:
                event = "STATUS accepted, but SMS send failed: no cellular service.";
                break;
            case SmsManager.RESULT_ERROR_NULL_PDU:
                event = "STATUS accepted, but SMS send failed: null PDU.";
                break;
            case SmsManager.RESULT_ERROR_RADIO_OFF:
                event = "STATUS accepted, but SMS send failed: radio is off.";
                break;
            default:
                event = "STATUS accepted, but SMS send failed. Code: " + getResultCode();
                break;
        }
        prefs.edit().putString("last_event", event).apply();
    }
}