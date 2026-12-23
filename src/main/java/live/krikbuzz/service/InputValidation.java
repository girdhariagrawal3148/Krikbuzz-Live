package live.krikbuzz.service;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import live.krikbuzz.exception.ApiException;

final class InputValidation {
    private InputValidation() {}

    static String normalize(String value) {
        String email = value == null ? "" : value.strip().toLowerCase(Locale.ROOT);
        if (email.length() > 254 || !email.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+"))
            throw new ApiException(400, "Enter a valid email address.");
        return email;
    }

    static String clean(String value, int max) {
        if (value == null || value.isBlank() || value.length() > max || value.matches("(?s).*\\p{Cc}.*"))
            throw new ApiException(400, "Enter between 1 and " + max + " characters on one line.");
        return value.strip();
    }

    static void checkPassword(String value) {
        if (value == null || value.isBlank() || value.length() < 8 || value.getBytes(StandardCharsets.UTF_8).length > 72)
            throw new ApiException(400, "Use at least 8 characters and at most 72 bytes for your password.");
    }
}
