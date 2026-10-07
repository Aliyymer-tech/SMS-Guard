package com.aliyymer.smsguard;

import android.Manifest;
import android.annotation.SuppressLint;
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
        if (parts.length != 2) {
            saveEvent(prefs, "SMS received, but command was not recognized.");
            return;
        }

        String command = parts[0].toUpperCase(java.util.Locale.US);
        String pin = prefs.getString("security_pin", "");

        if (pin.isEmpty()) {
            saveEvent(prefs, command + " received, but no security PIN is configured.");
            return;
        }

        if (!pin.equals(parts[1])) {
            saveEvent(prefs, command + " received, but PIN was incorrect.");
            return;
        }

        String sender = messages[0].getOriginatingAddress();
        if (sender == null || sender.isEmpty()) {
            saveEvent(prefs, command + " accepted, but sender number was unavailable.");
            return;
        }

        switch (command) {
            case "STATUS":
                sendReply(context, intent, prefs, sender, buildStatusReply(context));
                break;

            case "LOCATION":
                sendReply(context, intent, prefs, sender, buildLocationReply(context));
                break;

            case "ALERT":
                if (prefs.getBoolean("anti_theft_enabled", true)) {
                    String message = prefs.getString(
                            "anti_theft_message",
                            "THIS PHONE IS PROTECTED.\nPlease return this phone to its owner."
                    );
                    SecurityAlertActivity.showAntiTheftNotification(context, message);
                    saveEvent(prefs, "ANTI-THEFT ALERT triggered ✓");
                    sendReply(context, intent, prefs, sender,
                            "SMS Guard: Anti-theft alert activated.");
                } else {
                    saveEvent(prefs, "ALERT ignored because Anti-Theft Alert is OFF.");
                }
                break;

            case "ALARM":
                SecurityAlertActivity.showAlarmNotification(
                        context,
                        "Remote alarm activated by SMS Guard."
                );
                saveEvent(prefs, "REMOTE ALARM triggered ✓");
                sendReply(context, intent, prefs, sender,
                        "SMS Guard: Remote alarm activated.");
                break;

            case "LOST":
                prefs.edit().putBoolean("lost_mode", true).apply();
                String lostMessage = prefs.getString(
                        "anti_theft_message",
                        "THIS PHONE IS PROTECTED.\nPlease return this phone to its owner."
                );
                SecurityAlertActivity.showAntiTheftNotification(context, lostMessage);
                saveEvent(prefs, "LOST MODE enabled ✓");
                sendReply(context, intent, prefs, sender,
                        "SMS Guard: LOST MODE enabled.");
                break;

            case "FOUND":
                prefs.edit().putBoolean("lost_mode", false).apply();
                saveEvent(prefs, "LOST MODE disabled ✓");
                sendReply(context, intent, prefs, sender,
                        "SMS Guard: LOST MODE disabled.");
                break;

            default:
                saveEvent(prefs, "Unknown command received: " + command);
                break;
        }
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

        reply.append("\nLost mode: ")
                .append(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                        .getBoolean("lost_mode", false) ? "ON" : "OFF");

        Location location = getSavedLocation(context);
        if (location == null) location = getLastKnownLocation(context);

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

    private String buildLocationReply(Context context) {
        Location location = getSavedLocation(context);
        if (location == null) location = getLastKnownLocation(context);

        if (location == null) return "SMS Guard LOCATION\nLocation: Unavailable";

        String lat = String.format(
                java.util.Locale.US, "%.6f", location.getLatitude());
        String lon = String.format(
                java.util.Locale.US, "%.6f", location.getLongitude());

        return "SMS Guard LOCATION"
                + "\nLat " + lat
                + ", Lon " + lon
                + "\nMaps: " + MAPS_BASE + lat + "%2C" + lon;
    }

    private Location getSavedLocation(Context context) {
        SharedPreferences prefs =
                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);

        String latText = prefs.getString("last_location_lat", "");
        String lonText = prefs.getString("last_location_lon", "");

        if (latText.isEmpty() || lonText.isEmpty()) return null;

        try {
            Location location = new Location("SMS Guard");
            location.setLatitude(Double.parseDouble(latText));
            location.setLongitude(Double.parseDouble(lonText));
            location.setTime(prefs.getLong("last_location_time", 0L));
            return location;
        } catch (Exception ignored) {
            return null;
        }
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
                    "Command accepted, but Android blocked SMS sending.");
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
                    "Command accepted ✓ Reply requested; waiting for SMS send confirmation.");
        } catch (SecurityException e) {
            saveEvent(prefs,
                    "Command accepted, but Android blocked SMS sending.");
        } catch (Exception e) {
            saveEvent(prefs,
                    "Command accepted, but reply could not be sent: " +
                            e.getClass().getSimpleName());
        }
    }

    private void saveEvent(SharedPreferences prefs, String event) {
        prefs.edit().putString("last_event", event).apply();
    }
}
