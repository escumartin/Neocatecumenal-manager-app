package io.github.escumartin.neocatecumenal;

public final class FreeText {

    private FreeText() {
    }

    public static boolean hasForbiddenCharacter(String value) {
        return value.codePoints().anyMatch(FreeText::isForbidden);
    }

    public static boolean hasControlCharacterOtherThanWhitespace(String value) {
        return value.codePoints().anyMatch(codePoint -> Character.isISOControl(codePoint)
                && codePoint != '\n' && codePoint != '\r' && codePoint != '\t');
    }

    private static boolean isForbidden(int codePoint) {
        int type = Character.getType(codePoint);
        return type == Character.CONTROL || type == Character.FORMAT || type == Character.SURROGATE;
    }
}
