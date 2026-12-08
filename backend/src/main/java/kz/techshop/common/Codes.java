package kz.techshop.common;

import java.util.Locale;

/**
 * Enum constants are stored in MySQL as UPPER_CASE names and sent to the client as camelCase
 * codes (COURIER_HANDED ↔ "courierHanded"), the keys of the interface translations.
 */
public final class Codes {

    private Codes() {
    }

    public static String camel(String name) {
        StringBuilder out = new StringBuilder();
        boolean upper = false;
        for (char c : name.toLowerCase(Locale.ROOT).toCharArray()) {
            if (c == '_') {
                upper = true;
            } else {
                out.append(upper ? Character.toUpperCase(c) : c);
                upper = false;
            }
        }
        return out.toString();
    }

    public static String constant(String code) {
        return code.replaceAll("([a-z0-9])([A-Z])", "$1_$2").toUpperCase(Locale.ROOT);
    }

    /** Parses either "courierHanded" or "COURIER_HANDED"; an unknown value is a validation error. */
    public static <E extends Enum<E>> E parse(Class<E> type, String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return Enum.valueOf(type, value.contains("_") || value.equals(value.toUpperCase(Locale.ROOT))
                    ? value.toUpperCase(Locale.ROOT) : constant(value));
        } catch (IllegalArgumentException e) {
            throw new BusinessException("validation");
        }
    }
}
