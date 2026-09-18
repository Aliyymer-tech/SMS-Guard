package com.aliyymer.smsguard;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.BroadcastReceiver;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationManager;
import android.os.BatteryManager;
import android.provider.Telephony;
import android.telephony.SmsManager;
import android.telephony.SmsMessage;
import android.telephony.SubscriptionManager;

public class SmsReceiver extends BroadcastReceiver {
    private static final String PREFS = "sms_guard";
    private static final String MAPS_BASE =
            "https://www.google.com/maps/search/?api=1&query=";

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

        String[] parts = bodyBuilder.toString().trim().split("\\s+");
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

        String sender = messages[0].getOriginatingAddress();
        if (sender == null || sender.isEmpty()) {
            saveEvent(prefs, "STATUS accepted, but sender number was unavailable.");
            return;
        }

        String reply = buildStatusReply(context);
        sendReply(context, intent, prefs, sender, reply);
    }

    @SuppressLint("MissingPermission")
    private String buildStatusReply(Context context) {
        BatteryManager battery =
                (BatteryManager) context.getSystemService(Context.BATTERY_SERVICE);

        int level = battery == null ? -1 :
                battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);

        StringBuilder reply = new StringBuilder("SMS Guard STATUS");
        reply.append("\nBattery: ")
                .append(level >= 0 ? level + "%" : "Unknown");
        reply.append("\nDevice: Online");

        Location location = getLastKnownLocation(context);
        if (location != null) {
            String lat = String.format(
                    java.util.Locale.US, "%.6f", location.getLatitude());
            String lon = String.format(
                    java.util.Locale.US, "%.6f", location.getLongitude());

            reply.append("\nLocation: Lat ")
                    .append(lat)
                    .append(", Lon ")
                    .append(lon)
                    .append("\n(Last known location)");

            reply.append("\nMaps: ")
                    .append(MAPS_BASE)
                    .append(lat)
                    .append("%2C")
                    .append(lon);
        } else {
            reply.append("\nLocation: Unavailable");
        }

        return reply.toString();
    }

    @SuppressLint("MissingPermission")
    private Location getLastKnownLocation(Context context) {
        boolean fine =
                context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                        == PackageManager.PERMISSION_GRANTED;
        boolean coarse =
                context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
                        == PackageManager.PERMISSION_GRANTED;

        if (!fine && !coarse) return null;

        LocationManager manager =
                (LocationManager) context.getSystemService(Context.LOCATION_SERVICE);
        if (manager == null) return null;

        Location best = null;
        String[] providers = {
                LocationManager.GPS_PROVIDER,
                LocationManager.NETWORK_PROVIDER,
                LocationManager.PASSIVE_PROVIDER
        };

        for (String provider : providers) {
            try {
                Location location = manager.getLastKnownLocation(provider);
                if (location != null &&
                        (best == null || location.getTime() > best.getTime())) {
                    best = location;
                }
            } catch (Exception ignored) {
            }
        }

        return best;
    }

    private void sendReply(
            Context context,
            Intent intent,
            SharedPreferences prefs,
            String sender,
            String reply) {
        if (context.checkSelfPermission(Manifest.permission.SEND_SMS)
                != PackageManager.PERMISSION_GRANTED) {
            saveEvent(prefs,
                    "STATUS accepted, but Android blocked SMS sending. Grant SEND_SMS permission.");
            return;
        }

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

            java.util.ArrayList<String> messageParts = smsManager.divideMessage(reply);
            java.util.ArrayList<PendingIntent> sentIntents =
                    new java.util.ArrayList<>();

            for (int i = 0; i < messageParts.size(); i++) {
                Intent sentIntent = new Intent(context, SmsSendResultReceiver.class);
                sentIntent.setAction("com.aliyymer.smsguard.SMS_SENT");
                sentIntent.putExtra("recipient", sender);
                sentIntent.putExtra("part_index", i);
                sentIntent.putExtra("part_count", messageParts.size());

                int flags = PendingIntent.FLAG_UPDATE_CURRENT;
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                    flags |= PendingIntent.FLAG_IMMUTABLE;
                }

                sentIntents.add(PendingIntent.getBroadcast(
                        context,
                        (int) (System.currentTimeMillis() + i),
                        sentIntent,
                        flags
                ));
            }

            smsManager.sendMultipartTextMessage(
                    sender, null, messageParts, sentIntents, null);

            saveEvent(prefs,
                    "STATUS accepted ✓ Reply requested; waiting for SMS send confirmation.");
        } catch (SecurityException e) {
            saveEvent(prefs,
                    "STATUS accepted, but Android blocked SMS sending (SEND_SMS permission).");
        } catch (Exception e) {
            saveEvent(prefs,
                    "STATUS accepted, but reply could not be sent: " +
                            e.getClass().getSimpleName());
        }
    }

    private void saveEvent(SharedPreferences prefs, String event) {
        prefs.edit().putString("last_event", event).apply();
    }
}
