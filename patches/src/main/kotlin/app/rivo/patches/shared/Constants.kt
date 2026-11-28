package app.rivo.patches.shared

import app.morphe.patcher.patch.ApkFileType
import app.morphe.patcher.patch.AppTarget
import app.morphe.patcher.patch.Compatibility

object Constants {
    // Beta build used during development. Update this to the exact Play Store
    // version after pulling the installed APK from the device.
    val COMPATIBILITY_RIVO = Compatibility(
        name = "Rivo",
        packageName = "com.grinch.rivo4",
        description = "Modern Material 3 dialer and contacts app.",
        apkFileType = ApkFileType.APK,
        appIconColor = 0x10B981,
        signatures = setOf(
            "a8feb90f2a3341c04315bfe2e0bcb639b422006185ca41cc68dfcd21f20fba18"
        ),
        targets = listOf(
            AppTarget(
                version = "2.4.29-beta",
                versionCode = 2026092091
            )
        )
    )
}
