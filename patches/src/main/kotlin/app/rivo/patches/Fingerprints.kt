package app.rivo.patches

import app.morphe.patcher.Fingerprint
import com.android.tools.smali.dexlib2.Opcode

/**
 * Matches the lifetime Pro getter:
 * `has_lifetime_pro || support_purchase_product == "tip_rocket"`.
 */
object RivoLifetimeProFingerprint : Fingerprint(
    returnType = "Z",
    parameters = emptyList(),
    strings = listOf("has_lifetime_pro", "tip_rocket")
)

/**
 * Matches the active Pro getter:
 * `has_active_monthly_sub || isLifetimePro()`.
 */
object RivoActiveProFingerprint : Fingerprint(
    returnType = "Z",
    parameters = emptyList(),
    strings = listOf("has_active_monthly_sub")
)

/**
 * Matches the ad-display gate:
 * `!(isPro() || hasProPass() || !enable_ads)`.
 *
 * The sibling `Pro features unlocked` getter has the same signature and also
 * references `enable_ads`, so distinguish it by the `if-eqz` that is followed
 * by a `return` (the ad gate returns true only in that branch).
 */
object RivoAdsGateFingerprint : Fingerprint(
    returnType = "Z",
    parameters = emptyList(),
    strings = listOf("enable_ads"),
    custom = { method, _ ->
        method.implementation?.instructions
            ?.toList()
            ?.zipWithNext()
            ?.any { (current, next) ->
                current.opcode == Opcode.IF_EQZ && next.opcode == Opcode.RETURN
            } ?: false
    }
)

/**
 * Matches RivoApp.II, which initializes Aptabase and sends the `app_started` event.
 */
object RivoAptabaseInitFingerprint : Fingerprint(
    definingClass = "Lcom/grinch/rivo4/RivoApp;",
    name = "II",
    isStatic = true,
    returnType = "V",
    parameters = listOf("Lcom/grinch/rivo4/RivoApp;"),
    strings = listOf("A-US-4143667840", "app_started")
)

/**
 * The screen-lock check used by the in-call UI. On a closed Samsung Clear Side
 * View cover, the full-screen Rivo activity is behind SystemUI's COVER window.
 */
object RivoCallScreenLockFingerprint : Fingerprint(
    definingClass = "Lo/em;",
    name = "Oo",
    isStatic = true,
    returnType = "Z",
    parameters = listOf("Landroid/content/Context;")
)

/**
 * Decides whether the incoming-call activity should be launched full screen.
 */
object RivoFullscreenCallPolicyFingerprint : Fingerprint(
    definingClass = "Lo/em;",
    name = "IIO",
    isStatic = true,
    returnType = "Z",
    parameters = listOf("Landroid/content/Context;", "Lo/ia3;")
)

/**
 * Rivo's foreground activity is a safe place to request optional Shizuku access.
 */
object RivoMainActivityOnCreateFingerprint : Fingerprint(
    definingClass = "Lcom/grinch/rivo4/MainActivity;",
    name = "onCreate",
    isStatic = false,
    returnType = "V",
    parameters = listOf("Landroid/os/Bundle;")
)

/**
 * Rivo's call activity is started by CallService for incoming and ongoing calls.
 */
object RivoCallActivityOnCreateFingerprint : Fingerprint(
    definingClass = "Lcom/grinch/rivo4/controller/CallActivity;",
    name = "onCreate",
    isStatic = false,
    returnType = "V",
    parameters = listOf("Landroid/os/Bundle;")
)

/**
 * Some call-state changes reuse Rivo's existing call activity instance.
 */
object RivoCallActivityOnNewIntentFingerprint : Fingerprint(
    definingClass = "Lcom/grinch/rivo4/controller/CallActivity;",
    name = "onNewIntent",
    isStatic = false,
    returnType = "V",
    parameters = listOf("Landroid/content/Intent;")
)

/**
 * Builds a notification from Rivo's NotificationCompat-style builder.
 */
object RivoCallNotificationBuilderFingerprint : Fingerprint(
    definingClass = "Lo/ww2;",
    name = "I1",
    isStatic = false,
    returnType = "Landroid/app/Notification;",
    parameters = emptyList()
)

/**
 * Maps a contact-name field and dialpad query to a T9 match.
 */
object RivoT9MatcherFingerprint : Fingerprint(
    definingClass = "Lo/x51;",
    name = "IIO",
    isStatic = true,
    returnType = "Z",
    parameters = listOf("Ljava/lang/String;", "Ljava/lang/String;")
)
