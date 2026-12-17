/*
 * Forked from:
 * https://gitlab.com/ReVanced/revanced-patches/-/blob/main/patches/src/main/kotlin/app/revanced/patches/messenger/inputfield/Fingerprints.kt
 */
package app.messenger.patches.inputfield

import app.morphe.patcher.Fingerprint
import com.android.tools.smali.dexlib2.dexbacked.value.DexBackedStringEncodedValue

internal object SendTypingIndicatorFingerprint : Fingerprint(
    returnType = "V",
    parameters = listOf(),
    name = "run",
    custom = { _, classDef ->
        classDef.fields.any {
            it.name == "__redex_internal_original_name" &&
                (it.initialValue as? DexBackedStringEncodedValue)?.value == "ConversationTypingContext\$sendActiveStateRunnable\$1"
        }
    },
)
