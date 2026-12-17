/*
 * Copyright 2026 De-Vanced
 * https://github.com/RookieEnough/De-Vanced
 */
package app.messenger.patches.misc.packageversion

import app.messenger.patches.shared.Constants.COMPATIBILITY_MESSENGER
import app.morphe.patcher.patch.document
import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.stringOption
import org.w3c.dom.Element

@Suppress("unused")
val spoofPackageVersionPatch = patch(
    name = "Spoof package version",
    description = "Sets a very high version code so the Play Store treats the app as already up " +
        "to date and never offers an update.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_MESSENGER)

    val versionCodeOption = stringOption(
        key = "versionCode",
        default = "2147483647",
        title = "Version code",
        description = "The version code to set. Must be higher than the Play Store version " +
            "to suppress updates. Defaults to the maximum value.",
        required = true,
    ) { it != null && it.matches(Regex("^\\d{1,10}$")) && it.toLong() <= Int.MAX_VALUE.toLong() }

    execute {
        document("AndroidManifest.xml").use { document ->
            val manifest = document.getElementsByTagName("manifest").item(0) as Element
            manifest.setAttribute("android:versionCode", versionCodeOption.value!!)
        }
    }
}
