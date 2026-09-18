package com.aliyymer.smsguard;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Telephony;
import android.telephony.SmsManager;
import android.telephony.SmsMessage;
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

        String sender = messages[0].getOriginatingAddress();
        if (sender == null || sender.isEmpty()) {
            saveEvent(prefs, "STATUS accepted, but sender number was unavailable.");
            return;
        }

        String replyBase = buildBatteryReply(context);
        fetchLocationAndReply(context, intent, prefs, sender, replyBase);
    }

    private String buildBatteryReply(Context context) {
        android.os.BatteryManager battery =
                (android.os.BatteryManager) context.getSystemService(Context.BATTERY_SERVICE);

        int level = battery == null ? -1 :
                battery.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY);

        return "SMS Guard STATUS\nBattery: " +
                (level >= 0 ? level + "%" : "Unknown") +
                "\nDevice: Online";
    }

    @SuppressLint("MissingPermission")
    private void fetchLocationAndReply(
            Context context,
            Intent intent,
            SharedPreferences prefs,
            String sender,
            String replyBase) {

        boolean locationGranted =
                context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                        == PackageManager.PERMISSION_GRANTED
                        || context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
                        == PackageManager.PERMISSION_GRANTED;

        if (!locationGranted) {
            sendReply(context, intent, prefs, sender,
                    replyBase + "\nLocation: Permission not granted.");
            return;
        }

        LocationManager locationManager =
                (LocationManager) context.getSystemService(Context.LOCATION_SERVICE);

        if (locationManager == null) {
            sendReply(context, intent, prefs, sender,
                    replyBase + "\nLocation: Location service unavailable.");
            return;
        }

        final Location lastKnown = getLastKnownLocation(locationManager, context);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                LocationManager.CancellationSignal signal = null;
                locationManager.getCurrentLocation(
                        LocationManager.GPS_PROVIDER,
                        null,
                        context.getMainExecutor(),
                        location -> {
                            if (location != null) {
                                sendReply(context, intent, prefs, sender,
                                        replyBase + "\nLocation: " +
                                                formatLocation(location));
                            } else if (lastKnown != null) {
                                sendReply(context, intent, prefs, sender,
                                        replyBase + "\nLocation: " +
                                                formatLocation(lastKnown) +
                                                "\n(Last known location)");
                            } else {
                                sendReply(context, intent, prefs, sender,
                                        replyBase + "\nLocation: Unable to get GPS fix.");
                            }
                        }
                );
                return;
            } catch (SecurityException e) {
                sendReply(context, intent, prefs, sender,
                        replyBase + "\nLocation: Android blocked location access.");
                return;
            } catch (Exception e) {
                // Fall through to last-known location.
            }
        }

        if (lastKnown != null) {
            sendReply(context, intent, prefs, sender,
                    replyBase + "\nLocation: " + formatLocation(lastKnown) +
                            "\n(Last known location)");
        } else {
            sendReply(context, intent, prefs, sender,
                    replyBase + "\nLocation: GPS fix unavailable.");
        }
    }

    @SuppressLint("MissingPermission")
    private Location getLastKnownLocation(LocationManager manager, Context context) {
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

    private String formatLocation(Location location) {
        return "Lat: " + String.format(java.util.Locale.US, "%.6f", location.getLatitude()) +
                "\nLon: " + String.format(java.util.Locale.US, "%.6f", location.getLongitude());
    }

    private void sendReply(
            Context context,
            Intent intent,
            SharedPreferences prefs,
            String sender,
            String reply) {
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

            smsManager.sendTextMessage(sender, null, reply, null, null);
            saveEvent(prefs, "STATUS accepted ✓ Reply with battery + location sent.");
        } catch (SecurityException e) {
            saveEvent(prefs, "STATUS accepted, but Android blocked SMS sending (SEND_SMS permission).");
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
