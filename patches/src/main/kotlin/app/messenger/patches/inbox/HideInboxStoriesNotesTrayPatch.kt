/*
 * Copyright 2026 De-Vanced
 * https://github.com/RookieEnough/De-Vanced
 */
package app.messenger.patches.inbox

import app.messenger.patches.shared.Constants.COMPATIBILITY_MESSENGER
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.patch

@Suppress("unused")
val hideInboxStoriesNotesTrayPatch = patch(
    name = "Hide inbox stories and notes tray",
    description = "Hides the stories and notes horizontal tray at the top of the inbox.",
) {
    compatibleWith(COMPATIBILITY_MESSENGER)

    execute {
        FriendsInboxTrayFingerprint.method.addInstructions(
            0,
            """
                const/4 v0, 0x0
                return v0
            """.trimIndent()
        )
    }
}
