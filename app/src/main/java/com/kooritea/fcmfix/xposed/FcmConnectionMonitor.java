package com.kooritea.fcmfix.xposed;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.PowerManager;
import android.os.SystemClock;
import android.system.Os;
import android.system.OsConstants;
import android.system.StructTimeval;

import com.kooritea.fcmfix.util.FcmSockets;
import com.kooritea.fcmfix.util.InetDiag;
import com.kooritea.fcmfix.util.LogRing;
import com.kooritea.fcmfix.util.SelfCheck;

import java.io.FileDescriptor;
import java.net.InetAddress;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Watches GMS's FCM socket (port 5228-5230, or 443 to mtalk) from system_server through sock_diag, and keeps a
 * short timeline of what usually explains a drop: screen, deep Doze, network changes, pushes.
 * A socket replaced by a new one between two samples is a reconnect; a sample that finds none
 * after one was up starts an outage, which ends at the first sample that finds one again.
 * Sampling uses an uptime Handler, so it never wakes the device; a reconnect made while the CPU
 * slept still shows up as a changed connection at the next sample. Because the uptime Handler
 * stops while the CPU sleeps in deep Doze, each retry also arms a one-shot idle-allowed alarm
 * (AlarmManager.setAndAllowWhileIdle) for the next retry time, so the retry still fires inside
 * a Doze maintenance window, when the network is open for GMS. The alarm only wakes the CPU,
 * never the screen.
 * When no FCM socket is found (including never connected since boot) or the socket is stalled,
 * it asks GMS to reconnect itself with the same GCM_RECONNECT broadcast as FCM Diagnostics'
 * RECONNECT button, with confirmation samples and exponential backoff so a dead network cannot
 * cause a reconnect storm. No force-stop: GMS keeps its alarms and registration.
 */
final class FcmConnectionMonitor {
    /** 20s while connected: sock_diag is cheap and the uptime Handler never wakes a sleeping CPU. */
    private static final long SAMPLE_INTERVAL_MS = 20_000;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("MM-dd HH:mm:ss");
    /** A reconnect after a longer unsampled gap (CPU asleep) also says when the old socket was last seen. */
    private static final long QUICK_RECONNECT_MS = 150_000;
    private static final LogRing EVENTS = new LogRing(300);
    private static final LogRing PUSHES = new LogRing(150);
    private static final String MTALK_HOST = "mtalk.google.com";
    private static final long MTALK_RESOLVE_INTERVAL_MS = 10 * 60_000;
    /** Faster sampling only while disconnected, so recovery is noticed (and retried) promptly. */
    private static final long DOWN_SAMPLE_INTERVAL_MS = 15_000;
    /** First down sample nudges immediately; stall/connecting/unknown-fallback keep their confirms. */
    private static final int DOWN_CONFIRM_SAMPLES = 1;
    /** Minimum gap between nudges, including wake-triggered ones, so screen toggles cannot spam GMS. */
    private static final long MIN_RECONNECT_GAP_MS = 60_000;
    /** Grace after monitor start (boot) for GMS to connect on its own first. */
    private static final long BOOT_GRACE_MS = 90_000;
    /** A 443 socket to an unknown address may already be MCS; wait longer before nudging GMS. */
    private static final long UNKNOWN_FALLBACK_CONFIRM_MS = 5 * 60_000;
    /** Stalled socket must stay stalled this long before a reconnect request. */
    private static final long STALL_CONFIRM_MS = 120_000;
    /** Awake retries are dense (30s, 1m, 2m, then 5m); asleep retries stay sparse to save battery. */
    private static final long[] RECONNECT_BACKOFF_AWAKE_MS = {30_000, 60_000, 120_000, 300_000};
    private static final long[] RECONNECT_BACKOFF_ASLEEP_MS = {120_000, 300_000, 600_000, 900_000};
    private static final long RECONNECT_MAX_MS = 15 * 60_000;
    /** Action of the one-shot retry alarm; its receiver just takes a fresh sample. */
    private static final String RETRY_ACTION = "com.kooritea.fcmfix.FCM_RETRY";

    private static Handler handler;
    private static Context appContext;
    private static int gmsUid = -1;
    private static int sequence;

    private static int state = SelfCheck.UNKNOWN;
    private static String connectionKey;
    private static String remote;
    private static long since;
    private static long lastSeen;
    private static int reconnects;
    private static int outages;
    private static long longestOutage;
    private static long startedAt;
    /** Addresses known to be mtalk: seen on 5228-5230, or resolved from MTALK_HOST. */
    private static final Set<String> mtalkAddresses = new HashSet<>();
    private static long mtalkResolvedAt;
    /** Why the current socket looks dead (FcmSockets.stall), and since when. */
    private static String stall;
    private static long stallSince;
    /** netId -> "Wi-Fi" / "Mobile data" ..., to say which network GMS's socket is on. */
    private static final Map<Integer, String> networkNames = new ConcurrentHashMap<>();
    private static volatile int defaultNetId = -1;
    private static volatile boolean networkCallbackOk;
    /** Auto-reconnect bookkeeping; reset whenever a healthy socket is seen. */
    private static long downSince;
    private static int downSamples;
    private static int reconnectAttempts;
    private static long nextReconnectAt;
    private static long lastReconnectAt;
    private static volatile boolean screenOn = true;
    private static volatile boolean deviceIdle;
    private static volatile boolean defaultValidated;
    /** Wake event (screen on / Doze exit / unlock / network change) asks for one immediate retry. */
    private static volatile boolean wakeRetryPending;
    private static volatile String wakeRetryTrigger = "";
    /** Master switch (ConfigSnapshot.ENABLED); default on until first config load. */
    private static volatile boolean enabled = true;
    /** Wall time the pending idle-retry alarm is armed for; 0 = none. */
    private static long armedRetryAt;

    private FcmConnectionMonitor() {
    }

    static synchronized void start(Context context) {
        if (handler != null || context == null) return;
        try {
            gmsUid = context.getPackageManager().getPackageUid("com.google.android.gms", 0);
        } catch (Throwable e) {
            XposedModule.printLog("FCM monitor: GMS not installed");
            return;
        }
        try {
        HandlerThread thread = new HandlerThread("FCMFix-monitor");
        thread.start();
        handler = new Handler(thread.getLooper());
        appContext = context;
        startedAt = System.currentTimeMillis();

        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_SCREEN_ON);
        filter.addAction(Intent.ACTION_SCREEN_OFF);
        filter.addAction(PowerManager.ACTION_DEVICE_IDLE_MODE_CHANGED);
        filter.addAction(Intent.ACTION_USER_PRESENT);
        context.registerReceiver(new BroadcastReceiver() {
            @Override
            public void onReceive(Context receiverContext, Intent intent) {
                String action = intent.getAction();
                if (Intent.ACTION_SCREEN_ON.equals(action)) {
                    screenOn = true;
                    event(SelfCheck.EVENT_SCREEN_ON);
                    requestWakeRetry("screen on");
                } else if (Intent.ACTION_SCREEN_OFF.equals(action)) {
                    screenOn = false;
                    event(SelfCheck.EVENT_SCREEN_OFF);
                } else if (Intent.ACTION_USER_PRESENT.equals(action)) {
                    screenOn = true;
                    requestWakeRetry("unlock");
                } else if (PowerManager.ACTION_DEVICE_IDLE_MODE_CHANGED.equals(action)) {
                    PowerManager power = receiverContext.getSystemService(PowerManager.class);
                    deviceIdle = power != null && power.isDeviceIdleMode();
                    event(deviceIdle ? SelfCheck.EVENT_DOZE_ENTER : SelfCheck.EVENT_DOZE_EXIT);
                    if (!deviceIdle) requestWakeRetry("left deep Doze");
                }
                sampleSoon();
            }
        }, filter, null, handler);

        // The retry alarm (below) fires inside a Doze maintenance window; its receiver just
        // takes a fresh sample, and maybeAutoReconnect() sends the next retry if it is due.
        context.registerReceiver(new BroadcastReceiver() {
            @Override
            public void onReceive(Context receiverContext, Intent intent) {
                sample();
            }
        }, new IntentFilter(RETRY_ACTION), null, handler, Context.RECEIVER_NOT_EXPORTED);

        try {
            ConnectivityManager connectivity = context.getSystemService(ConnectivityManager.class);
            networkCallbackOk = true;
            connectivity.registerDefaultNetworkCallback(new ConnectivityManager.NetworkCallback() {
                private String last;

                @Override
                public void onCapabilitiesChanged(Network network, NetworkCapabilities capabilities) {
                    String name = networkName(capabilities);
                    defaultNetId = netId(network);
                    boolean validated = capabilities.hasCapability(
                            NetworkCapabilities.NET_CAPABILITY_VALIDATED);
                    boolean becameValidated = validated && !defaultValidated;
                    defaultValidated = validated;
                    if (!name.equals(last)) {
                        last = name;
                        event(SelfCheck.EVENT_NETWORK + "：" + name
                                + (validated ? " (validated)" : " (not validated)"));
                        requestWakeRetry("network change");
                        sampleSoon();
                    } else if (becameValidated) {
                        event(SelfCheck.EVENT_NETWORK + "：" + name + " (validated)");
                        requestWakeRetry("network validated");
                        sampleSoon();
                    }
                }

                @Override
                public void onLost(Network network) {
                    last = null;
                    defaultNetId = -1;
                    defaultValidated = false;
                    event(SelfCheck.EVENT_NETWORK + " disconnected");
                }
            }, handler);
            // Every network, not only the default: GMS may keep its socket on another one (issue #6).
            connectivity.registerNetworkCallback(new NetworkRequest.Builder()
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build(),
                    new ConnectivityManager.NetworkCallback() {
                        @Override
                        public void onCapabilitiesChanged(Network network, NetworkCapabilities capabilities) {
                            networkNames.put(netId(network), networkName(capabilities));
                        }

                        @Override
                        public void onLost(Network network) {
                            networkNames.remove(netId(network));
                        }
                    }, handler);
        } catch (Throwable e) {
            XposedModule.printLog("FCM monitor: network callback unavailable: " + e);
        }
        handler.post(FcmConnectionMonitor::sampleAndReschedule);
        XposedModule.printLog("FCM connection monitor started");
        } catch (Throwable e) {
            // Do not leave a half-started monitor: clearing handler lets a later
            // start() retry instead of silently never sampling again.
            handler = null;
            appContext = null;
            XposedModule.printLog("FCM monitor start failed: " + e);
        }
    }

    /** Master switch flipped in config: stop nudging/alarm when off, sample now when on. */
    static void onConfigChanged(boolean nowEnabled) {
        boolean was = enabled;
        enabled = nowEnabled;
        if (!nowEnabled) {
            synchronized (FcmConnectionMonitor.class) {
                downSince = 0;
                downSamples = 0;
                reconnectAttempts = 0;
                nextReconnectAt = 0;
                lastReconnectAt = 0;
                wakeRetryPending = false;
                cancelIdleRetry();
            }
        } else if (!was) {
            sampleSoon();
        }
    }

    /** Network.getNetworkHandle() is the netId shifted left by 32 bits. */
    private static int netId(Network network) {
        return (int) (network.getNetworkHandle() >>> 32);
    }

    /** "1.2.3.4:5228（Wi‑Fi）"; says so when the socket is not on the default network. */
    private static String describe(InetDiag.Socket socket) {
        String address = socket.remote.getHostAddress() + ":" + socket.remotePort;
        if (socket.mark < 0) return address;
        int netId = socket.mark & 0xffff;
        String name = networkNames.get(netId);
        if (name == null) name = "netId " + netId;
        int current = defaultNetId;
        return address + " (" + name + (current > 0 && current != netId ? ", not the default network" : "") + ")";
    }

    private static String networkName(NetworkCapabilities capabilities) {
        String transport = capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ? "Wi‑Fi"
                : capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ? "Mobile data"
                : capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ? "Ethernet" : "Other";
        return capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN) ? "VPN" : transport;
    }

    private static String now() {
        return LocalDateTime.now().format(TIME);
    }

    private static String format(long wallTime) {
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(wallTime), ZoneId.systemDefault()).format(TIME);
    }

    static void event(String text) {
        EVENTS.add(now() + " " + text);
        XposedModule.printLog("event: " + text);
    }

    /** Not logged: BroadcastFix already logs each delivery. */
    static void push(String packageName) {
        PUSHES.add(now() + " " + SelfCheck.EVENT_PUSH + packageName);
    }

    /** Newest last. */
    static ArrayList<String> events() {
        return EVENTS.snapshot();
    }

    static ArrayList<String> pushes() {
        return PUSHES.snapshot();
    }

    private static void requestWakeRetry(String trigger) {
        wakeRetryPending = true;
        wakeRetryTrigger = trigger;
    }

    private static void sampleSoon() {
        Handler current = handler;
        if (current != null) current.postDelayed(FcmConnectionMonitor::sample, 3000);
    }

    private static void sampleAndReschedule() {
        sample();
        long interval = state == SelfCheck.FCM_CONNECTED ? SAMPLE_INTERVAL_MS : DOWN_SAMPLE_INTERVAL_MS;
        handler.postDelayed(FcmConnectionMonitor::sampleAndReschedule, interval);
    }

    /** Takes a fresh sample; also called from the self-check thread. */
    static synchronized void sample() {
        if (gmsUid < 0 || !enabled) return;
        List<InetDiag.Socket> sockets;
        try {
            sockets = dumpTcp();
        } catch (Throwable e) {
            XposedModule.logOnce("FCM monitor: sock_diag failed: " + e);
            state = SelfCheck.UNKNOWN;
            return;
        }
        FcmSockets.Pick pick = FcmSockets.pick(sockets, gmsUid, connectionKey, mtalkAddresses);
        InetDiag.Socket established = pick.established;
        InetDiag.Socket connecting = pick.connecting;
        long now = System.currentTimeMillis();
        if (pick.unknownFallback && now - mtalkResolvedAt > MTALK_RESOLVE_INTERVAL_MS) {
            // Never resolve on the caller's thread: the self-check may sample from a system_server looper.
            mtalkResolvedAt = now;
            handler.post(FcmConnectionMonitor::resolveMtalk);
        }
        String key = established == null ? null : established.key();
        String address = established == null ? null : describe(established);
        String newStall = established == null ? null : FcmSockets.stall(established);
        if (key != null && !key.equals(connectionKey)) {
            stall = null;
            if (connectionKey != null) {
                reconnects++;
                String unseen = now - lastSeen > QUICK_RECONNECT_MS
                        ? ", previous connection last seen at " + format(lastSeen) : "";
                event(SelfCheck.EVENT_FCM_RECONNECT + " " + address + " (previous connection lasted "
                        + SelfCheck.duration(lastSeen - since) + unseen + ")");
            } else if (lastSeen > 0) {
                // The outage ended somewhere between the previous sample and now.
                long outage = now - lastSeen;
                longestOutage = Math.max(longestOutage, outage);
                event(SelfCheck.EVENT_FCM_RESTORED + " " + address + " (disconnected for about " + SelfCheck.duration(outage) + ")");
            } else {
                event(SelfCheck.EVENT_FCM_UP + " " + address);
            }
            since = now;
        } else if (key == null && connectionKey != null) {
            outages++;
            event(SelfCheck.EVENT_FCM_DOWN + " (" + format(lastSeen) + " last seen connected, after "
                    + SelfCheck.duration(lastSeen - since) + ")");
        }
        if (key != null && newStall != null && stall == null) {
            stallSince = now;
            event(SelfCheck.EVENT_FCM_STALL + " " + address + ": " + newStall);
        } else if (key != null && newStall == null && stall != null) {
            event(SelfCheck.EVENT_FCM_RESTORED + " " + address + " (unresponsive for about " + SelfCheck.duration(now - stallSince) + ")");
        }
        stall = key == null ? null : newStall;
        connectionKey = key;
        if (established != null) {
            state = SelfCheck.FCM_CONNECTED;
            remote = address;
            lastSeen = now;
        } else {
            state = connecting != null ? SelfCheck.FCM_CONNECTING : SelfCheck.FCM_NONE;
            remote = connecting == null ? null
                    : connecting.remote.getHostAddress() + ":" + connecting.remotePort;
        }
        maybeAutoReconnect(now, established != null, connecting != null, pick.unknownFallback);
    }

    /**
     * Asks GMS to reconnect when the FCM link is down or stalled. Covers the after-reboot case
     * where no connection was ever seen (lastSeen == 0), not only drops after a healthy socket.
     * Runs on the monitor handler (uptime clock), so it never wakes a sleeping device by itself;
     * each retry also arms an idle-allowed alarm for the next retry time, so the retry still
     * fires inside a Doze maintenance window (CPU only, never the screen). Only nudges while
     * a default network exists.
     */
    private static void maybeAutoReconnect(long now, boolean established, boolean connecting,
                                           boolean unknownFallback) {
        boolean healthy = established && stall == null;
        if (healthy) {
            downSince = 0;
            downSamples = 0;
            reconnectAttempts = 0;
            nextReconnectAt = 0;
            lastReconnectAt = 0;
            wakeRetryPending = false;
            // Socket is back: no retry alarm may wake the CPU later for nothing.
            cancelIdleRetry();
            return;
        }
        if (!enabled) return;
        if (downSince == 0) downSince = now;
        downSamples++;
        // Earliest time a nudge may be sent. Arm the idle alarm for that moment as
        // soon as down is detected (including never-connected since boot, still in
        // boot grace, or no network yet): if the CPU sleeps before then, the uptime
        // Handler stops but the alarm still fires in a Doze maintenance window.
        long eligibleAt = nextReconnectAt;
        // A socket stuck in SYN_SENT for minutes is as dead as no socket.
        if (connecting) eligibleAt = Math.max(eligibleAt, downSince + STALL_CONFIRM_MS);
        if (lastSeen == 0) eligibleAt = Math.max(eligibleAt, startedAt + BOOT_GRACE_MS);
        if (established) {
            // Socket exists but carries no data (stall); confirm before nudging.
            if (stallSince > 0) eligibleAt = Math.max(eligibleAt, stallSince + STALL_CONFIRM_MS);
        } else if (unknownFallback) {
            eligibleAt = Math.max(eligibleAt, downSince + UNKNOWN_FALLBACK_CONFIRM_MS);
        } else if (downSamples < DOWN_CONFIRM_SAMPLES) {
            eligibleAt = Math.max(eligibleAt, now + DOWN_SAMPLE_INTERVAL_MS);
        }
        String trigger = "scheduled retry";
        if (wakeRetryPending && reconnectAttempts > 0
                && now - lastReconnectAt >= MIN_RECONNECT_GAP_MS
                && eligibleAt == nextReconnectAt) {
            // Screen on / Doze exit / unlock / network change: retry now instead
            // of waiting out an 8-15 minute backoff. Confirm waits above still apply.
            eligibleAt = now;
            trigger = wakeRetryTrigger;
        }
        if (now < eligibleAt) {
            scheduleIdleRetry(eligibleAt);
            return;
        }
        if (reconnectAttempts > 0 && now - lastReconnectAt < MIN_RECONNECT_GAP_MS) {
            scheduleIdleRetry(lastReconnectAt + MIN_RECONNECT_GAP_MS);
            return;
        }
        if (networkCallbackOk && defaultNetId <= 0) {
            // No network to reconnect on; re-check in a maintenance window instead
            // of nudging (and without consuming backoff attempts).
            scheduleIdleRetry(now + 5 * 60_000L);
            return;
        }
        if (!canSendReconnect()) {
            // Broadcast would be dropped: do not consume backoff attempts for
            // nudges that never happened; re-check at the max backoff instead.
            scheduleIdleRetry(now + RECONNECT_MAX_MS);
            return;
        }
        reconnectAttempts++;
        lastReconnectAt = now;
        wakeRetryPending = false;
        long[] backoffs = screenOn && !deviceIdle
                ? RECONNECT_BACKOFF_AWAKE_MS : RECONNECT_BACKOFF_ASLEEP_MS;
        long backoff = backoffs[Math.min(reconnectAttempts - 1, backoffs.length - 1)];
        nextReconnectAt = now + backoff;
        requestGmsReconnect(reconnectAttempts, now - (lastSeen > 0 ? lastSeen : startedAt), trigger);
        // Arm for the next retry too, so entering Doze before it is due is covered.
        scheduleIdleRetry(nextReconnectAt);
    }

    /**
     * Arms a one-shot alarm for the next retry time. setAndAllowWhileIdle is delivered inside a
     * Doze maintenance window, when the network is open for GMS, and only wakes the CPU — never
     * the screen. The same PendingIntent (requestCode 0, FLAG_UPDATE_CURRENT) is reused, so
     * there is ever only one pending retry alarm. No new permission is needed, and the monitor
     * runs in system_server (UID 1000).
     */
    private static void scheduleIdleRetry(long atWallMs) {
        Context context = appContext;
        if (context == null || !enabled) return;
        if (Math.abs(armedRetryAt - atWallMs) < 1000L) return;
        try {
            AlarmManager alarms = context.getSystemService(AlarmManager.class);
            if (alarms == null) return;
            long delay = atWallMs - System.currentTimeMillis();
            if (delay < 0) delay = 0;
            long trigger = SystemClock.elapsedRealtime() + delay;
            alarms.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, trigger,
                    retryPendingIntent(context));
            armedRetryAt = atWallMs;
            XposedModule.printLog("FCM retry alarm scheduled for " + format(atWallMs));
        } catch (Throwable e) {
            XposedModule.printLog("FCM retry alarm failed: " + e);
        }
    }

    private static PendingIntent retryPendingIntent(Context context) {
        Intent intent = new Intent(RETRY_ACTION);
        intent.setPackage(context.getPackageName());
        return PendingIntent.getBroadcast(context, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** Cancels the pending idle-retry alarm (socket healthy or master switch off). */
    private static void cancelIdleRetry() {
        if (armedRetryAt == 0) return;
        armedRetryAt = 0;
        Context context = appContext;
        if (context == null) return;
        try {
            AlarmManager alarms = context.getSystemService(AlarmManager.class);
            if (alarms != null) alarms.cancel(retryPendingIntent(context));
        } catch (Throwable e) {
            XposedModule.printLog("FCM retry alarm cancel failed: " + e);
        }
    }

    private static boolean canSendReconnect() {
        Context context = appContext;
        if (context == null) return false;
        boolean ok = context.checkSelfPermission("android.permission.INTERACT_ACROSS_USERS")
                == PackageManager.PERMISSION_GRANTED;
        if (!ok) {
            XposedModule.logOnce("FCM auto-reconnect skipped: host cannot send a user-qualified broadcast");
        }
        return ok;
    }

    /** Same broadcast as FCM Diagnostics' RECONNECT; GMS reconnects if its MCS link is down. */
    @android.annotation.SuppressLint("MissingPermission")
    private static void requestGmsReconnect(int attempt, long downForMs, String trigger) {
        Context context = appContext;
        if (context == null) return;
        try {
            if (context.checkSelfPermission("android.permission.INTERACT_ACROSS_USERS")
                    != PackageManager.PERMISSION_GRANTED) {
                XposedModule.logOnce("FCM auto-reconnect skipped: host cannot send a user-qualified broadcast");
                return;
            }
            Intent reconnect = new Intent("com.google.android.intent.action.GCM_RECONNECT");
            reconnect.setPackage("com.google.android.gms");
            // Reach GMS even if ColorOS put it in stopped state; still no force-stop.
            reconnect.addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES);
            context.sendBroadcastAsUser(reconnect, android.os.Process.myUserHandle());
            event(SelfCheck.EVENT_FCM_AUTO_RECONNECT + " (attempt " + attempt
                    + ", disconnected for about " + SelfCheck.duration(downForMs)
                    + ", trigger: " + trigger
                    + ", network " + (defaultValidated ? "validated" : "not validated") + ")");
        } catch (Throwable e) {
            XposedModule.printLog("FCM auto-reconnect failed: " + e);
        }
    }

    /** Learns mtalk's addresses for GMS's 443 fallback, then samples again. */
    private static void resolveMtalk() {
        List<String> addresses = new ArrayList<>();
        try {
            for (InetAddress address : InetAddress.getAllByName(MTALK_HOST)) addresses.add(address.getHostAddress());
        } catch (Throwable e) {
            XposedModule.logOnce("FCM monitor: cannot resolve " + MTALK_HOST + ": " + e);
            return;
        }
        synchronized (FcmConnectionMonitor.class) {
            if (!mtalkAddresses.addAll(addresses)) return;
        }
        sample();
    }

    static synchronized int state() {
        return state;
    }

    static synchronized String remote() {
        return remote;
    }

    static synchronized String stall() {
        return state == SelfCheck.FCM_CONNECTED ? stall : null;
    }

    /** Wall time the current connection was first seen; 0 when not connected. */
    static synchronized long since() {
        return state == SelfCheck.FCM_CONNECTED ? since : 0;
    }

    static synchronized int reconnects() {
        return reconnects;
    }

    static synchronized int outages() {
        return outages;
    }

    /** Includes the outage still going on, if any. */
    static synchronized long longestOutage() {
        return state != SelfCheck.FCM_CONNECTED && lastSeen > 0
                ? Math.max(longestOutage, System.currentTimeMillis() - lastSeen) : longestOutage;
    }

    static synchronized long lastSeen() {
        return lastSeen;
    }

    static synchronized long startedAt() {
        return startedAt;
    }

    private static List<InetDiag.Socket> dumpTcp() throws Exception {
        List<InetDiag.Socket> sockets = new ArrayList<>();
        int states = (1 << InetDiag.TCP_ESTABLISHED) | (1 << InetDiag.TCP_SYN_SENT);
        for (int family : new int[]{OsConstants.AF_INET, OsConstants.AF_INET6}) {
            FileDescriptor fd = Os.socket(OsConstants.AF_NETLINK, OsConstants.SOCK_DGRAM | OsConstants.SOCK_CLOEXEC,
                    InetDiag.NETLINK_INET_DIAG);
            try {
                Os.setsockoptTimeval(fd, OsConstants.SOL_SOCKET, OsConstants.SO_RCVTIMEO, StructTimeval.fromMillis(2000));
                byte[] request = InetDiag.request(family, states, ++sequence, ByteOrder.nativeOrder());
                // An unconnected netlink socket sends to the kernel (port id 0).
                Os.write(fd, request, 0, request.length);
                byte[] buffer = new byte[32 * 1024];
                boolean done = false;
                while (!done) {
                    int read = Os.read(fd, buffer, 0, buffer.length);
                    if (read <= 0) break;
                    done = InetDiag.parse(ByteBuffer.wrap(buffer, 0, read).order(ByteOrder.nativeOrder()), sockets);
                }
            } finally {
                Os.close(fd);
            }
        }
        return sockets;
    }
}
