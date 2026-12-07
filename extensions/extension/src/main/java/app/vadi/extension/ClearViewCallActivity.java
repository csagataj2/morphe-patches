package app.vadi.extension;

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationManager;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.telecom.Call;
import android.telecom.InCallService;
import android.telecom.TelecomManager;
import android.telecom.VideoProfile;
import android.provider.ContactsContract;
import android.service.notification.StatusBarNotification;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.TextView;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/**
 * A small call surface positioned inside the S20 FE Clear View window.
 * The ordinary Rivo call activity remains underneath as a fallback.
 */
public final class ClearViewCallActivity extends Activity {
    public static final String EXTRA_COVER_RECT = "app.vadi.extension.extra.COVER_RECT";

    private static final long COVER_STATE_POLL_MS = 750L;
    private static final long CALL_LOOKUP_RETRY_MS = 250L;
    private static final int MAX_CALL_LOOKUP_ATTEMPTS = 8;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private TextView callerNameView;
    private TextView callerNumberView;
    private TextView callStateView;
    private SwipeTargetView answerTarget;
    private SwipeTargetView declineTarget;
    private SwipeTargetView endCallTarget;
    private Call currentCall;
    private Call.Callback currentCallCallback;
    private Rect coverRect;
    private int callLookupAttempts;

    private final Runnable coverStatePoll = new Runnable() {
        @Override
        public void run() {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            if (ClearViewCallSupport.getClosedCoverVisibleRect(
                    ClearViewCallActivity.this
            ) == null) {
                finish();
                return;
            }
            mainHandler.postDelayed(this, COVER_STATE_POLL_MS);
        }
    };

    private final Runnable callLookupRetry = new Runnable() {
        @Override
        public void run() {
            if (!isFinishing() && currentCall == null) {
                refreshCall();
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        }

        coverRect = ClearViewCallSupport.getClosedCoverVisibleRect(this);
        if (coverRect == null) {
            finish();
            return;
        }

        configureWindow();
        setContentView(createCoverSurface(coverRect));
        refreshCall();
        mainHandler.postDelayed(coverStatePoll, COVER_STATE_POLL_MS);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);

        Rect updatedRect = ClearViewCallSupport.getClosedCoverVisibleRect(this);
        if (updatedRect == null) {
            finish();
            return;
        }
        if (!updatedRect.equals(coverRect)) {
            coverRect = updatedRect;
            setContentView(createCoverSurface(coverRect));
        }
        refreshCall();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (ClearViewCallSupport.getClosedCoverVisibleRect(this) == null) {
            finish();
            return;
        }
        mainHandler.removeCallbacks(coverStatePoll);
        mainHandler.postDelayed(coverStatePoll, COVER_STATE_POLL_MS);
    }

    @Override
    protected void onDestroy() {
        mainHandler.removeCallbacks(coverStatePoll);
        mainHandler.removeCallbacks(callLookupRetry);
        detachCallCallback();
        super.onDestroy();
    }

    private void configureWindow() {
        Window window = getWindow();
        window.addFlags(
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                        | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                        | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        );
        window.setStatusBarColor(Color.BLACK);
        window.setNavigationBarColor(Color.BLACK);
        window.getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        );
    }

    private View createCoverSurface(Rect visibleRect) {
        FrameLayout screen = new FrameLayout(this);
        screen.setBackgroundColor(Color.BLACK);

        FrameLayout panel = new FrameLayout(this);
        panel.setBackground(panelBackground());
        panel.setClipChildren(false);
        panel.setClipToPadding(false);

        FrameLayout.LayoutParams panelParams = new FrameLayout.LayoutParams(
                visibleRect.width(),
                visibleRect.height(),
                Gravity.TOP | Gravity.LEFT
        );
        panelParams.leftMargin = visibleRect.left;
        panelParams.topMargin = visibleRect.top;
        screen.addView(panel, panelParams);

        callerNameView = makeTextView(22, Color.WHITE, Typeface.BOLD);
        callerNameView.setMaxLines(2);
        callerNameView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        addCenteredAt(panel, callerNameView, ViewGroup.LayoutParams.MATCH_PARENT,
                dp(72), (int) (visibleRect.height() * 0.22f));

        callerNumberView = makeTextView(15, Color.LTGRAY, Typeface.NORMAL);
        callerNumberView.setMaxLines(1);
        callerNumberView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        addCenteredAt(panel, callerNumberView, ViewGroup.LayoutParams.MATCH_PARENT,
                dp(34), (int) (visibleRect.height() * 0.29f));

        callStateView = makeTextView(16, 0xFF9FC9FF, Typeface.NORMAL);
        addCenteredAt(panel, callStateView, ViewGroup.LayoutParams.MATCH_PARENT,
                dp(36), (int) (visibleRect.height() * 0.38f));

        answerTarget = new SwipeTargetView(
                "✓",
                "Drag outward to answer",
                0xFF1F9D61,
                new Runnable() {
                    @Override
                    public void run() {
                        answerCurrentCall();
                    }
                }
        );
        declineTarget = new SwipeTargetView(
                "×",
                "Drag outward to decline",
                0xFFC9434D,
                new Runnable() {
                    @Override
                    public void run() {
                        declineCurrentCall();
                    }
                }
        );
        endCallTarget = new SwipeTargetView(
                "×",
                "Drag outward to end call",
                0xFFC9434D,
                new Runnable() {
                    @Override
                    public void run() {
                        endCurrentCall();
                    }
                }
        );

        int actionHeight = dp(104);
        addCenteredAt(panel, answerTarget, ViewGroup.LayoutParams.MATCH_PARENT,
                actionHeight, (int) (visibleRect.height() * 0.54f));
        addCenteredAt(panel, declineTarget, ViewGroup.LayoutParams.MATCH_PARENT,
                actionHeight, (int) (visibleRect.height() * 0.70f));
        addCenteredAt(panel, endCallTarget, ViewGroup.LayoutParams.MATCH_PARENT,
                actionHeight, (int) (visibleRect.height() * 0.62f));

        TextView footer = makeTextView(12, 0xFF9099A5, Typeface.NORMAL);
        footer.setText("Rivo");
        addCenteredAt(panel, footer, ViewGroup.LayoutParams.MATCH_PARENT,
                dp(28), (int) (visibleRect.height() * 0.90f));

        updateCallUi();
        return screen;
    }

    private GradientDrawable panelBackground() {
        GradientDrawable background = new GradientDrawable();
        background.setColor(0xFF101318);
        background.setCornerRadius(dp(14));
        return background;
    }

    private TextView makeTextView(float sizeSp, int color, int style) {
        TextView textView = new TextView(this);
        textView.setGravity(Gravity.CENTER);
        textView.setTextColor(color);
        textView.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        textView.setTypeface(Typeface.create("sans-serif", style));
        textView.setPadding(dp(8), dp(2), dp(8), dp(2));
        return textView;
    }

    private void addCenteredAt(
            FrameLayout parent,
            View child,
            int width,
            int height,
            int centerY
    ) {
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                width,
                height,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL
        );
        params.topMargin = Math.max(0, centerY - height / 2);
        parent.addView(child, params);
    }

    private int dp(float value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void refreshCall() {
        Call nextCall = findCurrentCall();
        if (nextCall == null) {
            if (currentCall != null
                    && currentCall.getState() == Call.STATE_DISCONNECTED) {
                detachCallCallback();
            }
            updateCallUi();
            boolean telecomInCall = isTelecomInCall();
            if (!telecomInCall
                    && currentCall == null
                    && callLookupAttempts++ >= MAX_CALL_LOOKUP_ATTEMPTS) {
                finish();
                return;
            }
            if (telecomInCall) {
                callLookupAttempts = 0;
            }
            mainHandler.removeCallbacks(callLookupRetry);
            mainHandler.postDelayed(callLookupRetry, CALL_LOOKUP_RETRY_MS);
            return;
        }

        callLookupAttempts = 0;
        if (nextCall != currentCall) {
            detachCallCallback();
            currentCall = nextCall;
            currentCallCallback = new Call.Callback() {
                @Override
                public void onStateChanged(Call call, int state) {
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            refreshCall();
                        }
                    });
                }

                @Override
                public void onDetailsChanged(Call call, Call.Details details) {
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            updateCallUi();
                        }
                    });
                }

                @Override
                public void onCallDestroyed(Call call) {
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            refreshCall();
                        }
                    });
                }
            };
            try {
                currentCall.registerCallback(currentCallCallback, mainHandler);
            } catch (RuntimeException ignored) {
                currentCallCallback = null;
            }
        }
        updateCallUi();
    }

    private Call findCurrentCall() {
        List<Call> calls = getRivoCalls();
        Call fallback = null;
        for (Call call : calls) {
            int state = call.getState();
            if (state == Call.STATE_DISCONNECTED || state == Call.STATE_DISCONNECTING) {
                continue;
            }
            if (state == Call.STATE_RINGING) {
                return call;
            }
            if (fallback == null) {
                fallback = call;
            }
        }
        return fallback;
    }

    private List<Call> getRivoCalls() {
        List<Call> calls = new ArrayList<>();
        Class<?> callServiceClass;
        try {
            callServiceClass = Class.forName("com.grinch.rivo4.controller.CallService");
        } catch (ClassNotFoundException | LinkageError ignored) {
            return calls;
        }

        try {
            Field serviceField = callServiceClass.getDeclaredField("IO1");
            serviceField.setAccessible(true);
            Object service = serviceField.get(null);
            if (service instanceof InCallService) {
                List<Call> serviceCalls = ((InCallService) service).getCalls();
                if (serviceCalls != null) {
                    for (Call call : serviceCalls) {
                        addCallIfMissing(calls, call);
                    }
                }
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
        }

        try {
            Object currentSession = getObservableValue(callServiceClass, "Il0");
            if (currentSession == null) {
                currentSession = getObservableValue(callServiceClass, "Ilo");
            }
            if (currentSession != null) {
                Field callField = currentSession.getClass().getDeclaredField("II");
                callField.setAccessible(true);
                Object value = callField.get(currentSession);
                if (value instanceof Call) {
                    addCallIfMissing(calls, (Call) value);
                }
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
        }

        Object callList = getObservableValue(callServiceClass, "I1l");
        if (callList instanceof Iterable<?>) {
            for (Object item : (Iterable<?>) callList) {
                if (item instanceof Call) {
                    addCallIfMissing(calls, (Call) item);
                }
            }
        }
        return calls;
    }

    private Object getObservableValue(Class<?> callServiceClass, String fieldName) {
        try {
            Field field = callServiceClass.getDeclaredField(fieldName);
            field.setAccessible(true);
            Object observable = field.get(null);
            if (observable != null) {
                Method getValue = observable.getClass().getMethod("getValue");
                return getValue.invoke(observable);
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
        }
        return null;
    }

    private void addCallIfMissing(List<Call> calls, Call candidate) {
        if (candidate == null) {
            return;
        }
        for (Call call : calls) {
            if (call == candidate) {
                return;
            }
        }
        calls.add(candidate);
    }

    private boolean isTelecomInCall() {
        try {
            TelecomManager telecomManager =
                    (TelecomManager) getSystemService(TELECOM_SERVICE);
            return telecomManager != null && telecomManager.isInCall();
        } catch (RuntimeException ignored) {
            return currentCall != null;
        }
    }

    private void updateCallUi() {
        if (callerNameView == null
                || callerNumberView == null
                || callStateView == null) {
            return;
        }

        if (currentCall == null) {
            String notificationCaller = getNotificationText(Notification.EXTRA_TITLE);
            callerNameView.setText(
                    notificationCaller.length() == 0 ? "Incoming call" : notificationCaller
            );
            String notificationDetails = getNotificationText(Notification.EXTRA_TEXT);
            callerNumberView.setText(notificationDetails);
            callerNumberView.setVisibility(
                    notificationDetails.length() == 0 ? View.GONE : View.VISIBLE
            );
            callStateView.setText("Incoming call");
            answerTarget.setVisibility(View.VISIBLE);
            declineTarget.setVisibility(View.VISIBLE);
            endCallTarget.setVisibility(View.GONE);
            return;
        }

        int state = currentCall.getState();
        callerNameView.setText(getCallerName(currentCall));
        callerNumberView.setText(getCallerNumber(currentCall));
        callerNumberView.setVisibility(
                callerNumberView.getText().length() == 0 ? View.GONE : View.VISIBLE
        );

        if (state == Call.STATE_RINGING) {
            callStateView.setText("Incoming call");
            answerTarget.setVisibility(View.VISIBLE);
            declineTarget.setVisibility(View.VISIBLE);
            endCallTarget.setVisibility(View.GONE);
        } else if (state == Call.STATE_ACTIVE) {
            callStateView.setText("In call");
            answerTarget.setVisibility(View.GONE);
            declineTarget.setVisibility(View.GONE);
            endCallTarget.setVisibility(View.VISIBLE);
        } else if (state == Call.STATE_HOLDING) {
            callStateView.setText("On hold");
            answerTarget.setVisibility(View.GONE);
            declineTarget.setVisibility(View.GONE);
            endCallTarget.setVisibility(View.VISIBLE);
        } else if (state == Call.STATE_DIALING || state == Call.STATE_CONNECTING) {
            callStateView.setText("Calling…");
            answerTarget.setVisibility(View.GONE);
            declineTarget.setVisibility(View.GONE);
            endCallTarget.setVisibility(View.VISIBLE);
        } else {
            callStateView.setText("Call in progress");
            answerTarget.setVisibility(View.GONE);
            declineTarget.setVisibility(View.GONE);
            endCallTarget.setVisibility(View.VISIBLE);
        }
    }

    private String getCallerName(Call call) {
        Call.Details details = call.getDetails();
        if (details != null) {
            CharSequence displayName = details.getCallerDisplayName();
            if (displayName != null && displayName.length() > 0) {
                return displayName.toString();
            }
        }
        String number = getCallerNumber(call);
        String contactName = getContactName(number);
        if (contactName.length() > 0) {
            return contactName;
        }
        String notificationCaller = getNotificationText(Notification.EXTRA_TITLE);
        if (notificationCaller.length() > 0) {
            return notificationCaller;
        }
        return number.length() == 0 ? "Unknown caller" : number;
    }

    private String getCallerNumber(Call call) {
        Call.Details details = call.getDetails();
        Uri handle = details == null ? null : details.getHandle();
        if (handle == null) {
            return "";
        }
        String number = handle.getSchemeSpecificPart();
        return number == null ? "" : number;
    }

    private String getContactName(String number) {
        if (number == null || number.length() == 0) {
            return "";
        }
        Uri lookupUri = Uri.withAppendedPath(
                ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                Uri.encode(number)
        );
        try (Cursor cursor = getContentResolver().query(
                lookupUri,
                new String[]{ContactsContract.PhoneLookup.DISPLAY_NAME},
                null,
                null,
                null
        )) {
            if (cursor != null && cursor.moveToFirst()) {
                int nameColumn = cursor.getColumnIndex(ContactsContract.PhoneLookup.DISPLAY_NAME);
                if (nameColumn >= 0) {
                    String name = cursor.getString(nameColumn);
                    return name == null ? "" : name;
                }
            }
        } catch (RuntimeException ignored) {
        }
        return "";
    }

    private String getNotificationText(String key) {
        try {
            NotificationManager notificationManager =
                    (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (notificationManager == null) {
                return "";
            }
            for (StatusBarNotification statusBarNotification
                    : notificationManager.getActiveNotifications()) {
                if (statusBarNotification.getId() != 101
                        || !"com.grinch.rivo4".equals(statusBarNotification.getPackageName())) {
                    continue;
                }
                Bundle extras = statusBarNotification.getNotification().extras;
                if (extras == null) {
                    continue;
                }
                CharSequence value = extras.getCharSequence(key);
                if (value != null && value.length() > 0) {
                    return value.toString();
                }
            }
        } catch (RuntimeException ignored) {
        }
        return "";
    }

    private void answerCurrentCall() {
        Call call = currentCall;
        if (call == null) {
            sendRivoCallAction("com.grinch.rivo4.ACTION_ANSWER_CALL");
            return;
        }
        if (call.getState() != Call.STATE_RINGING) {
            return;
        }
        try {
            call.answer(VideoProfile.STATE_AUDIO_ONLY);
        } catch (RuntimeException ignored) {
            sendRivoCallAction("com.grinch.rivo4.ACTION_ANSWER_CALL");
        }
    }

    private void declineCurrentCall() {
        Call call = currentCall;
        if (call == null) {
            sendRivoCallAction("com.grinch.rivo4.ACTION_DECLINE_CALL");
            return;
        }
        if (call.getState() != Call.STATE_RINGING) {
            return;
        }
        try {
            call.reject(false, null);
        } catch (RuntimeException ignored) {
            sendRivoCallAction("com.grinch.rivo4.ACTION_DECLINE_CALL");
        }
    }

    private void endCurrentCall() {
        Call call = currentCall;
        if (call == null) {
            sendRivoCallAction("com.grinch.rivo4.ACTION_DECLINE_CALL");
            return;
        }
        try {
            call.disconnect();
        } catch (RuntimeException ignored) {
            sendRivoCallAction("com.grinch.rivo4.ACTION_DECLINE_CALL");
        }
    }

    private void sendRivoCallAction(String action) {
        try {
            Intent intent = new Intent(action);
            intent.setClassName(
                    getPackageName(),
                    "com.grinch.rivo4.controller.CallActionReceiver"
            );
            sendBroadcast(intent);
        } catch (RuntimeException ignored) {
        }
    }

    private void detachCallCallback() {
        if (currentCall != null && currentCallCallback != null) {
            try {
                currentCall.unregisterCallback(currentCallCallback);
            } catch (RuntimeException ignored) {
            }
        }
        currentCallCallback = null;
        currentCall = null;
    }

    private final class SwipeTargetView extends FrameLayout {
        private final Runnable action;
        private float startX;
        private float startY;

        SwipeTargetView(
                String symbol,
                String instruction,
                int color,
                Runnable action
        ) {
            super(ClearViewCallActivity.this);
            this.action = action;
            setFocusable(true);
            setClickable(true);
            setContentDescription(instruction);

            TextView circle = new TextView(ClearViewCallActivity.this);
            circle.setGravity(Gravity.CENTER);
            circle.setText(symbol);
            circle.setTextColor(Color.WHITE);
            circle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28);
            circle.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            GradientDrawable circleBackground = new GradientDrawable();
            circleBackground.setShape(GradientDrawable.OVAL);
            circleBackground.setColor(color);
            circle.setBackground(circleBackground);
            FrameLayout.LayoutParams circleParams = new FrameLayout.LayoutParams(
                    dp(58),
                    dp(58),
                    Gravity.TOP | Gravity.CENTER_HORIZONTAL
            );
            addView(circle, circleParams);

            TextView label = makeTextView(12, Color.WHITE, Typeface.NORMAL);
            label.setText(instruction);
            FrameLayout.LayoutParams labelParams = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    dp(34),
                    Gravity.TOP | Gravity.CENTER_HORIZONTAL
            );
            labelParams.topMargin = dp(62);
            addView(label, labelParams);

            setOnTouchListener(new View.OnTouchListener() {
                @Override
                public boolean onTouch(View view, MotionEvent event) {
                    switch (event.getActionMasked()) {
                        case MotionEvent.ACTION_DOWN:
                            startX = event.getRawX();
                            startY = event.getRawY();
                            setAlpha(0.75f);
                            return true;
                        case MotionEvent.ACTION_MOVE:
                            return true;
                        case MotionEvent.ACTION_UP:
                            float deltaX = event.getRawX() - startX;
                            float deltaY = event.getRawY() - startY;
                            setAlpha(1.0f);
                            float threshold = dp(48);
                            if (Math.hypot(deltaX, deltaY) >= threshold) {
                                performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                                action.run();
                            }
                            return true;
                        case MotionEvent.ACTION_CANCEL:
                            setAlpha(1.0f);
                            return true;
                        default:
                            return true;
                    }
                }
            });
        }
    }
}
