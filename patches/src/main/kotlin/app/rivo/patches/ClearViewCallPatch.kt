package app.rivo.patches

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.document
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.getFreeRegisterProvider
import app.rivo.patches.shared.Constants.COMPATIBILITY_RIVO
import com.android.tools.smali.dexlib2.Opcode
import org.w3c.dom.Element

private const val CLEAR_VIEW_CALL_SUPPORT =
    "Lapp/vadi/extension/ClearViewCallSupport;"

@Suppress("unused")
val clearViewCallPatch = patch(
    name = "Clear View call controls",
    description = "Adds a compact call screen for an attached, closed Samsung Clear View type-15 cover.",
    default = true
) {
    compatibleWith(COMPATIBILITY_RIVO)

    dependsOn(bypassPairipPatch)
    extendWith("extensions/extension.mpe")

    execute {
        document("AndroidManifest.xml").use { manifest ->
            val application = manifest.getElementsByTagName("application").item(0) as Element
            val root = manifest.documentElement

            val shizukuPermissionRequested = (0 until root.childNodes.length).any { index ->
                val node = root.childNodes.item(index)
                node is Element &&
                    node.tagName == "uses-permission" &&
                    node.getAttribute("android:name") == "moe.shizuku.manager.permission.API_V23"
            }
            if (!shizukuPermissionRequested) {
                val permission = manifest.createElement("uses-permission")
                permission.setAttribute(
                    "android:name",
                    "moe.shizuku.manager.permission.API_V23"
                )
                root.insertBefore(permission, application)
            }

            val activities = manifest.getElementsByTagName("activity")
            val clearViewActivityName = "app.vadi.extension.ClearViewCallActivity"
            val clearViewActivity = (0 until activities.length)
                .mapNotNull { activities.item(it) as? Element }
                .firstOrNull {
                    it.getAttribute("android:name") == clearViewActivityName
                }
                ?: run {
                    val activity = manifest.createElement("activity")
                    application.appendChild(activity)
                    activity
                }
            clearViewActivity.setAttribute("android:name", clearViewActivityName)
            clearViewActivity.setAttribute(
                "android:theme",
                "@android:style/Theme.Material.NoActionBar"
            )
            clearViewActivity.setAttribute("android:exported", "false")
            clearViewActivity.setAttribute("android:enabled", "true")
            clearViewActivity.setAttribute("android:showWhenLocked", "true")
            clearViewActivity.setAttribute("android:turnScreenOn", "true")
            clearViewActivity.setAttribute("android:showForAllUsers", "true")
            clearViewActivity.setAttribute("android:excludeFromRecents", "true")
            clearViewActivity.setAttribute("android:launchMode", "singleTask")
            clearViewActivity.setAttribute(
                "android:taskAffinity",
                "com.grinch.rivo4.clearview"
            )

            val coverModeMetadata = (0 until clearViewActivity.childNodes.length)
                .mapNotNull { clearViewActivity.childNodes.item(it) as? Element }
                .firstOrNull {
                    it.tagName == "meta-data" &&
                        it.getAttribute("android:name") ==
                        "com.sec.android.sdk.cover.MODE"
                }
            if (coverModeMetadata == null) {
                val metadata = manifest.createElement("meta-data")
                metadata.setAttribute("android:name", "com.sec.android.sdk.cover.MODE")
                metadata.setAttribute("android:value", "1")
                clearViewActivity.appendChild(metadata)
            } else {
                coverModeMetadata.setAttribute("android:value", "1")
            }

            val providers = manifest.getElementsByTagName("provider")
            val shizukuProviderExists = (0 until providers.length).any { index ->
                val provider = providers.item(index) as? Element
                provider?.getAttribute("android:name") == "rikka.shizuku.ShizukuProvider"
            }

            if (!shizukuProviderExists) {
                val provider = manifest.createElement("provider")
                provider.setAttribute("android:name", "rikka.shizuku.ShizukuProvider")
                provider.setAttribute("android:authorities", "com.grinch.rivo4.shizuku")
                provider.setAttribute("android:enabled", "true")
                provider.setAttribute("android:exported", "true")
                provider.setAttribute("android:multiprocess", "false")
                provider.setAttribute(
                    "android:permission",
                    "android.permission.INTERACT_ACROSS_USERS_FULL"
                )
                application.appendChild(provider)
            }

            val shizukuMarkerExists = (0 until application.childNodes.length).any { index ->
                val node = application.childNodes.item(index)
                node is Element &&
                    node.tagName == "meta-data" &&
                    node.getAttribute("android:name") == "moe.shizuku.client.V3_SUPPORT"
            }
            if (!shizukuMarkerExists) {
                val marker = manifest.createElement("meta-data")
                marker.setAttribute("android:name", "moe.shizuku.client.V3_SUPPORT")
                marker.setAttribute("android:value", "true")
                application.appendChild(marker)
            }
        }

        fun addClosedCoverReturn(fingerprint: Fingerprint, result: Boolean) {
            val method = fingerprint.method
            val guardRegister = method.getFreeRegisterProvider(0, 1).getFreeRegister4Bit()
            val resultConstant = if (result) "0x1" else "0x0"

            method.addInstructions(
                0,
                """
                    invoke-static/range { p0 .. p0 }, $CLEAR_VIEW_CALL_SUPPORT->isClosed(Landroid/content/Context;)Z
                    move-result v$guardRegister
                    if-eqz v$guardRegister, :original
                    const/4 v$guardRegister, $resultConstant
                    return v$guardRegister
                    :original
                    nop
                """.trimIndent()
            )
        }

        fun redirectToCoverActivityOnReturn(fingerprint: Fingerprint) {
            val method = fingerprint.method
            val instructions = method.implementation?.instructions
                ?: throw IllegalStateException("${method.name} has no implementation")
            val returnIndex = instructions.indexOfLast {
                it.opcode == Opcode.RETURN_VOID
            }
            check(returnIndex >= 0) {
                "Could not locate ${method.name} return"
            }
            method.addInstructions(
                returnIndex,
                """
                    invoke-static/range { p0 .. p0 }, $CLEAR_VIEW_CALL_SUPPORT->redirectToCoverCallActivityIfClosed(Landroid/app/Activity;)V
                """.trimIndent()
            )
        }

        // Keep Rivo's incoming-call notification on its actionable call channel
        // when the exact Clear View cover is closed.
        addClosedCoverReturn(RivoCallScreenLockFingerprint, result = false)

        // Let Rivo's InCallService start the call activity only on the exact
        // cover, then route it to our compact activity instead of altering the
        // normal Rivo call UI.
        addClosedCoverReturn(RivoFullscreenCallPolicyFingerprint, result = true)

        // Request the optional Shizuku permission only from Rivo's foreground UI,
        // never while an incoming call is being handled.
        val mainActivityOnCreate = RivoMainActivityOnCreateFingerprint.method
        val mainActivityInstructions = mainActivityOnCreate.implementation?.instructions
            ?: throw IllegalStateException("Rivo MainActivity.onCreate has no implementation")
        val mainActivityReturnIndex = mainActivityInstructions.indexOfLast {
            it.opcode == Opcode.RETURN_VOID
        }
        check(mainActivityReturnIndex >= 0) {
            "Could not locate Rivo MainActivity.onCreate return"
        }
        mainActivityOnCreate.addInstructions(
            mainActivityReturnIndex,
            """
                invoke-static/range { p0 .. p0 }, $CLEAR_VIEW_CALL_SUPPORT->requestShizukuPermissionIfAvailable(Landroid/app/Activity;)V
            """.trimIndent()
        )

        redirectToCoverActivityOnReturn(RivoCallActivityOnCreateFingerprint)
        redirectToCoverActivityOnReturn(RivoCallActivityOnNewIntentFingerprint)

        // Avoid racing the dedicated cover activity with the notification's
        // full-screen intent; CallService separately launches CallActivity.
        RivoCallNotificationBuilderFingerprint.method.addInstructions(
            0,
            """
                invoke-static/range { p0 .. p0 }, $CLEAR_VIEW_CALL_SUPPORT->clearFullScreenIntentIfClosed(Ljava/lang/Object;)V
            """.trimIndent()
        )
    }
}
