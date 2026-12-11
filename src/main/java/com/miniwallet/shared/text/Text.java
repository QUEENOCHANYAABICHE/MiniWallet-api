package com.miniwallet.shared.text;

/** Small helpers for normalising free-text input. */
public final class Text {

    private Text() {
    }

    /** Trims the value and turns blank strings into {@code null}. */
    public static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.strip();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
