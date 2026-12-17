package app.rivo.patches

import app.morphe.patcher.patch.patch
import app.rivo.patches.shared.Constants.COMPATIBILITY_RIVO_RECORDER

@Suppress("unused")
val rivoRecorderSignerPatch = patch(
    name = "Rivo Recorder signer compatibility",
    description = "Re-signs Rivo Recorder with the same Morphe key as Rivo so its signature-protected service remains accessible.",
    default = true
) {
    compatibleWith(COMPATIBILITY_RIVO_RECORDER)

    // Intentionally no bytecode changes: the important part is that the
    // companion and Rivo Phone are patched using the same Morphe signer.
    execute { }
}
