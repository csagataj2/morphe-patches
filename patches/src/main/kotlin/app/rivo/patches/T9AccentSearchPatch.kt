package app.rivo.patches

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.patch
import app.rivo.patches.shared.Constants.COMPATIBILITY_RIVO

private const val T9_ACCENT_SUPPORT = "Lapp/vadi/extension/T9AccentSupport;"

@Suppress("unused")
val t9AccentSearchPatch = patch(
    name = "T9 accent-insensitive contact search",
    description = "Normalizes accents and non-decomposing letters in contact names so T9 dialpad search matches them (e.g. 473 matches gré).",
    default = true
) {
    compatibleWith(COMPATIBILITY_RIVO)

    dependsOn(bypassPairipPatch)
    extendWith("extensions/extension.mpe")

    execute {
        val method = RivoT9MatcherFingerprint.method
        // The matcher begins with `move-object/from16 v0, p0` where p0 is the
        // contact-name field. Normalize v0 in place before the character scan.
        method.addInstructions(
            1,
            """
                invoke-static {v0}, $T9_ACCENT_SUPPORT->normalizeName(Ljava/lang/String;)Ljava/lang/String;
                move-result-object v0
            """.trimIndent()
        )
    }
}
