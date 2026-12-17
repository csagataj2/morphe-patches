/*
 * Forked from:
 * https://gitlab.com/ReVanced/revanced-patches/-/blob/main/patches/src/main/kotlin/app/revanced/patches/messenger/inputfield/DisableTypingIndicatorPatch.kt
 */
package app.messenger.patches.inputfield

import app.messenger.patches.shared.Constants.COMPATIBILITY_MESSENGER
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.patch

@Suppress("unused")
val disableTypingIndicatorPatch = patch(
    name = "Disable typing indicator",
    description = "Disables the indicator while typing a message.",
) {
    compatibleWith(COMPATIBILITY_MESSENGER)

    execute {
        SendTypingIndicatorFingerprint.method.replaceInstruction(0, "return-void")
    }
}
