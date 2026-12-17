package app.messenger.patches.shared

import app.morphe.patcher.patch.AppTarget
import app.morphe.patcher.patch.Compatibility

object Constants {
    val COMPATIBILITY_MESSENGER = Compatibility(
        name = "Messenger",
        packageName = "com.facebook.orca",
        appIconColor = 0x0866FF,
        targets = listOf(
            AppTarget(
                version = "590.0.0.61.199",
                minSdk = 28,
                description = "Arm64 builds: 348023504, 348023523, 348023594, 348023597"
            )
        )
    )
}
