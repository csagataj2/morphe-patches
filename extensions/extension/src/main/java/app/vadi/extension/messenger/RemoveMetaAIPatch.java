/*
 * Forked from:
 * https://github.com/ReVanced/revanced-patches/blob/6b06b9d1328b971a06d10b4247f4c10f050e4f61/extensions/messenger/src/main/java/app/revanced/extension/messenger/metaai/RemoveMetaAIPatch.java
 */

package app.vadi.extension.messenger;

@SuppressWarnings("unused")
public class RemoveMetaAIPatch {
    public static boolean overrideBooleanFlag(long id, boolean value, int prefix) {
        if (Long.toString(id).startsWith(Integer.toString(prefix))) {
            return false;
        }

        return value;
    }
}
