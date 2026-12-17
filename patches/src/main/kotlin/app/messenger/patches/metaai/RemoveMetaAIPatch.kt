/*
 * Forked from:
 * https://gitlab.com/ReVanced/revanced-patches/-/blob/main/patches/src/main/kotlin/app/revanced/patches/messenger/metaai/RemoveMetaAIPatch.kt
 */
package app.messenger.patches.metaai

import app.messenger.patches.shared.Constants.COMPATIBILITY_MESSENGER
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.patch.classDefForEach
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.findMutableMethodOf
import app.morphe.patcher.util.getReference
import app.morphe.patcher.util.returnEarly
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.WideLiteralInstruction
import com.android.tools.smali.dexlib2.iface.reference.StringReference

internal const val EXTENSION_CLASS_DESCRIPTOR = "Lapp/vadi/extension/messenger/RemoveMetaAIPatch;"
internal const val EXTENSION_METHOD_NAME = "overrideBooleanFlag"

/**
 * Meta AI navigation-drawer/menu items that the mobile-config override above does not cover.
 * Each is shown by a no-argument boolean "lazy loader" gate that references the plugin's
 * class name and returns whether to build the item; forcing those gates to `false` hides them.
 */
private val META_AI_MENU_PLUGIN_IDS = setOf(
    // "Create an AI" item in the menu.
    "com.facebook.messaging.navigation.plugins.aicreationfolder.folderitem.AiCreationFolderItem",
    // "Chat with AIs" (AI home) item in the menu.
    "com.facebook.messaging.navigation.plugins.aihomefolder.folderitem.AiHomeFolderItem",
)

@Suppress("unused")
val removeMetaAIPatch = patch(
    name = "Remove Meta AI",
    description = "Removes UI elements related to Meta AI."
) {
    compatibleWith(COMPATIBILITY_MESSENGER)

    extendWith("extensions/extension.mpe")

    execute {
        // Extract the common starting digits of Meta AI flag IDs from a flag found in code.
        val relevantDigits = with(MetaAIKillSwitchCheckFingerprint) {
            method.getInstruction<WideLiteralInstruction>(instructionMatches.first().index).wideLiteral
        }.toString().substring(0, 7)
        val prefixLiteral = "0x%x".format(relevantDigits.toInt())

        GetMobileConfigBoolFingerprint.method.apply {
            check(!AccessFlags.STATIC.isSet(accessFlags)) {
                "Expected MobileConfig boolean getter to be an instance method"
            }

            val returnIndex = GetMobileConfigBoolFingerprint.instructionMatches.first().index
            val returnRegister = getInstruction<OneRegisterInstruction>(returnIndex).registerA

            addInstructions(
                returnIndex,
                """
                    const p0, $prefixLiteral
                    invoke-static { p1, p2, v$returnRegister, p0 }, $EXTENSION_CLASS_DESCRIPTOR->$EXTENSION_METHOD_NAME(JZI)Z
                    move-result v$returnRegister
                """.trimIndent()
            )
        }

        // Remove the Meta AI floating button ("AI FAB") from every surface it appears on
        // (Chats, Notifications, etc.) by forcing its component's render to return null.
        AiFabComponentFingerprint.method.addInstructions(
            0,
            """
                const/4 v0, 0x0
                return-object v0
            """.trimIndent()
        )

        // Hide the "Create an AI" and "Chat with AIs" menu items by forcing their
        // visibility gates to report the item as disabled. There is one gate per surface,
        // so every no-arg boolean method that references the plugin id is neutralized.
        classDefForEach { classDef ->
            classDef.methods.forEach forEachMethod@{ method ->
                if (method.parameterTypes.isNotEmpty() || method.returnType != "Z") return@forEachMethod

                val gatesMenuItem = method.implementation?.instructions?.any { instruction ->
                    (instruction.opcode == Opcode.CONST_STRING || instruction.opcode == Opcode.CONST_STRING_JUMBO) &&
                        instruction.getReference<StringReference>()?.string in META_AI_MENU_PLUGIN_IDS
                } ?: false

                if (gatesMenuItem) {
                    mutableClassDefBy(classDef).findMutableMethodOf(method).returnEarly(false)
                }
            }
        }
    }
}
