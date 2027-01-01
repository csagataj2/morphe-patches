package app.vadi.extension;

import java.text.Normalizer;

/**
 * Prepares contact names for Rivo's T9 dialpad matcher.
 *
 * Accented letters are decomposed and their combining marks removed, while
 * letters without a canonical decomposition are transliterated to the base
 * letters users naturally type on a T9 keypad.
 */
public final class T9AccentSupport {
    private T9AccentSupport() {
    }

    public static String normalizeName(String name) {
        if (name == null || name.isEmpty()) {
            return name;
        }

        String decomposed = Normalizer.normalize(name, Normalizer.Form.NFKD);
        StringBuilder result = new StringBuilder(decomposed.length() + 4);
        for (int i = 0; i < decomposed.length(); i++) {
            char ch = decomposed.charAt(i);
            int type = Character.getType(ch);
            if (type == Character.NON_SPACING_MARK
                    || type == Character.COMBINING_SPACING_MARK
                    || type == Character.ENCLOSING_MARK) {
                continue;
            }

            switch (ch) {
                case '\u00f8': // ø
                case '\u00d8': // Ø
                    result.append('o');
                    break;
                case '\u00e6': // æ
                case '\u00c6': // Æ
                    result.append("ae");
                    break;
                case '\u0153': // œ
                case '\u0152': // Œ
                    result.append("oe");
                    break;
                case '\u00df': // ß
                case '\u1e9e': // ẞ
                    result.append("ss");
                    break;
                case '\u0142': // ł
                case '\u0141': // Ł
                    result.append('l');
                    break;
                case '\u0111': // đ
                case '\u0110': // Đ
                case '\u00f0': // ð
                case '\u00d0': // Ð
                    result.append('d');
                    break;
                case '\u00fe': // þ
                case '\u00de': // Þ
                    result.append("th");
                    break;
                case '\u0127': // ħ
                case '\u0126': // Ħ
                    result.append('h');
                    break;
                case '\u014b': // ŋ
                case '\u014a': // Ŋ
                    result.append('n');
                    break;
                case '\u0167': // ŧ
                case '\u0166': // Ŧ
                    result.append('t');
                    break;
                case '\u0131': // ı
                    result.append('i');
                    break;
                case '\u0138': // ĸ
                    result.append('k');
                    break;
                default:
                    result.append(ch);
                    break;
            }
        }
        return result.toString();
    }
}
