package app.vadi.extension;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Rect;
import android.os.Build;
import android.os.SystemClock;

import rikka.shizuku.Shizuku;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Detects a closed Samsung Clear Side View cover without linking against
 * Samsung's private framework classes at build time.
 */
public final class ClearViewCallSupport {
    private static final int CLEAR_SIDE_VIEW_COVER_TYPE = 15;
    private static final int SHIZUKU_PERMISSION_REQUEST_CODE = 0x5343;
    private static final long CLOSED_COVER_CACHE_MS = 250L;
    private static final Pattern DUMPSYS_COVER_STATE = Pattern.compile(
            "CoverState\\(switchState=(true|false) type=(\\d+).*attached=(true|false)"
    );
    private static final Pattern DUMPSYS_COVER_VISIBLE_RECT = Pattern.compile(
            "VisibleRect=Rect\\((-?\\d+),\\s*(-?\\d+)\\s*-\\s*(-?\\d+),\\s*(-?\\d+)\\)"
    );
    private static volatile CoverSnapshot cachedClosedCover;
    private static volatile long cachedClosedCoverReadAt;

    private static final class CoverSnapshot {
        final boolean switchOpen;
        final int type;
        final boolean attached;
        final Rect visibleRect;

        CoverSnapshot(boolean switchOpen, int type, boolean attached, Rect visibleRect) {
            this.switchOpen = switchOpen;
            this.type = type;
            this.attached = attached;
            this.visibleRect = visibleRect == null ? null : new Rect(visibleRect);
        }

        boolean isClosedClearView() {
            return attached && type == CLEAR_SIDE_VIEW_COVER_TYPE && !switchOpen;
        }
    }

    private ClearViewCallSupport() {
    }

    public static boolean isClosed(Context context) {
        CoverSnapshot snapshot = readCoverSnapshot(context);
        return snapshot != null && snapshot.isClosedClearView();
    }

    public static Rect getClosedCoverVisibleRect(Context context) {
        CoverSnapshot snapshot = readCoverSnapshot(context);
        if (snapshot == null
                || !snapshot.isClosedClearView()
                || snapshot.visibleRect == null
                || snapshot.visibleRect.isEmpty()) {
            return null;
        }
        return new Rect(snapshot.visibleRect);
    }

    /**
     * Routes Rivo's normal call activity to a compact activity only while the
     * attached type-15 Clear View cover is closed.
     */
    public static void redirectToCoverCallActivityIfClosed(Activity activity) {
        if (activity == null) {
            return;
        }

        Rect visibleRect = getClosedCoverVisibleRect(activity);
        if (visibleRect == null) {
            return;
        }

        try {
            Intent intent = new Intent(activity, ClearViewCallActivity.class);
            intent.putExtra(ClearViewCallActivity.EXTRA_COVER_RECT, visibleRect);
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            activity.startActivity(intent);
        } catch (RuntimeException ignored) {
            // If the optional cover activity cannot be started, keep Rivo's UI.
        }
    }

    /**
     * Requests Shizuku access from Rivo's foreground UI, never while a call is
     * arriving. If Shizuku is not running, normal Rivo behavior is unchanged.
     */
    public static void requestShizukuPermissionIfAvailable(Activity activity) {
        if (activity == null || !"samsung".equalsIgnoreCase(Build.MANUFACTURER)) {
            return;
        }

        try {
            if (Shizuku.pingBinder()
                    && Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED
                    && !Shizuku.shouldShowRequestPermissionRationale()) {
                Shizuku.requestPermission(SHIZUKU_PERMISSION_REQUEST_CODE);
            }
        } catch (RuntimeException ignored) {
            // Shizuku is optional; the app remains usable without it.
        }
    }

    private static CoverSnapshot readCoverSnapshot(Context context) {
        if (context == null || !"samsung".equalsIgnoreCase(Build.MANUFACTURER)) {
            return null;
        }

        long now = SystemClock.elapsedRealtime();
        CoverSnapshot cached = cachedClosedCover;
        if (cached != null && now - cachedClosedCoverReadAt < CLOSED_COVER_CACHE_MS) {
            return cached;
        }

        CoverSnapshot snapshot = readFrameworkCoverSnapshot(context);
        if (snapshot == null
                || (snapshot.isClosedClearView()
                && (snapshot.visibleRect == null || snapshot.visibleRect.isEmpty()))) {
            CoverSnapshot shizukuSnapshot = readCoverSnapshotViaShizuku();
            if (shizukuSnapshot != null) {
                snapshot = shizukuSnapshot;
            }
        }

        if (snapshot != null
                && snapshot.isClosedClearView()
                && snapshot.visibleRect != null
                && !snapshot.visibleRect.isEmpty()) {
            cachedClosedCover = snapshot;
            cachedClosedCoverReadAt = now;
        } else {
            cachedClosedCover = null;
            cachedClosedCoverReadAt = 0L;
        }
        return snapshot;
    }

    private static CoverSnapshot readFrameworkCoverSnapshot(Context context) {
        try {
            Class<?> coverManagerClass = Class.forName("com.samsung.android.cover.CoverManager");
            Constructor<?> constructor = coverManagerClass.getConstructor(Context.class);
            Context applicationContext = context.getApplicationContext();
            Object manager = constructor.newInstance(
                    applicationContext != null ? applicationContext : context
            );
            Object state = coverManagerClass.getMethod("getCoverState").invoke(manager);
            if (state == null) {
                return null;
            }

            Method getType = state.getClass().getMethod("getType");
            Method getSwitchState = state.getClass().getMethod("getSwitchState");
            Method getAttachState = state.getClass().getMethod("getAttachState");
            Object type = getType.invoke(state);
            Object switchState = getSwitchState.invoke(state);
            Object attached = getAttachState.invoke(state);

            if (!(type instanceof Integer)
                    || !(switchState instanceof Boolean)
                    || !(attached instanceof Boolean)) {
                return null;
            }

            Rect visibleRect = null;
            try {
                Object rect = state.getClass().getMethod("getVisibleRect").invoke(state);
                if (rect instanceof Rect) {
                    visibleRect = new Rect((Rect) rect);
                }
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                // Shizuku can supply the visible rectangle if this API is blocked.
            }

            return new CoverSnapshot(
                    ((Boolean) switchState).booleanValue(),
                    ((Integer) type).intValue(),
                    ((Boolean) attached).booleanValue(),
                    visibleRect
            );
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            // Continue with the Shizuku reader when the private API is blocked.
            return null;
        }
    }

    private static CoverSnapshot readCoverSnapshotViaShizuku() {
        Process process = null;
        try {
            if (!Shizuku.pingBinder()
                    || Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                return null;
            }

            // Shizuku 13.x exposes newProcess as a private compatibility API.
            // The reflective lookup is optional and safely fails on versions
            // that remove it; the direct CoverManager path is tried first.
            Method newProcess = Shizuku.class.getDeclaredMethod(
                    "newProcess",
                    String[].class,
                    String[].class,
                    String.class
            );
            newProcess.setAccessible(true);
            Object remoteProcess = newProcess.invoke(
                    null,
                    new Object[]{new String[]{"dumpsys", "cover"}, null, null}
            );
            if (!(remoteProcess instanceof Process)) {
                return null;
            }
            process = (Process) remoteProcess;

            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8)
            )) {
                String line;
                while ((line = reader.readLine()) != null) {
                    Matcher stateMatcher = DUMPSYS_COVER_STATE.matcher(line);
                    if (stateMatcher.find()) {
                        Rect visibleRect = null;
                        Matcher rectMatcher = DUMPSYS_COVER_VISIBLE_RECT.matcher(line);
                        if (rectMatcher.find()) {
                            visibleRect = new Rect(
                                    Integer.parseInt(rectMatcher.group(1)),
                                    Integer.parseInt(rectMatcher.group(2)),
                                    Integer.parseInt(rectMatcher.group(3)),
                                    Integer.parseInt(rectMatcher.group(4))
                            );
                        }
                        return new CoverSnapshot(
                                Boolean.parseBoolean(stateMatcher.group(1)),
                                Integer.parseInt(stateMatcher.group(2)),
                                Boolean.parseBoolean(stateMatcher.group(3)),
                                visibleRect
                        );
                    }
                }
            }
        } catch (ReflectiveOperationException | IOException | RuntimeException | LinkageError ignored) {
            return null;
        } finally {
            if (process != null) {
                try {
                    process.destroy();
                } catch (RuntimeException ignored) {
                }
            }
        }
        return null;
    }

    /**
     * Removes only Rivo's call notification full-screen intent while the
     * Clear Side View cover is closed.
     */
    public static void clearFullScreenIntentIfClosed(Object notificationBuilder) {
        if (notificationBuilder == null) {
            return;
        }

        try {
            Class<?> builderClass = notificationBuilder.getClass();
            Field contextField = builderClass.getDeclaredField("II");
            Field channelField = builderClass.getDeclaredField("oO");
            Field fullScreenIntentField = builderClass.getDeclaredField("ll");
            contextField.setAccessible(true);
            channelField.setAccessible(true);
            fullScreenIntentField.setAccessible(true);

            Object context = contextField.get(notificationBuilder);
            Object channel = channelField.get(notificationBuilder);
            if (context instanceof Context
                    && "call_channel_v2".equals(channel)
                    && isClosed((Context) context)) {
                fullScreenIntentField.set(notificationBuilder, null);
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            // Leave the original notification behavior unchanged on other builds.
        }
    }
}
