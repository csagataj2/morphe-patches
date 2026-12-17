/*
 * Copyright 2026 De-Vanced
 * https://github.com/RookieEnough/De-Vanced
 */
package app.messenger.patches.linkhandling

import app.messenger.patches.shared.Constants.COMPATIBILITY_MESSENGER
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.returnEarly

@Suppress("unused")
val openLinksExternallyPatch = patch(
    name = "Open links externally",
    description = "Always opens links in your default browser instead of the in-app browser, " +
        "regardless of the in-app setting.",
) {
    compatibleWith(COMPATIBILITY_MESSENGER)

    execute {
        // Force the in-app-browser decision to always skip the in-app browser,
        // which is exactly what enabling the app's "Open links in external browser" setting does.
        GetInAppBrowserSkipReasonFingerprint.method.returnEarly("user_prefers_external")
    }
}
