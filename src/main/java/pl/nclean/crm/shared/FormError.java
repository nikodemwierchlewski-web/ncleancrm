package pl.nclean.crm.shared;

import java.time.DateTimeException;
import java.util.List;
import java.util.Map;
import org.springframework.validation.Errors;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;

/** What the owner reads after a refused form. Java's own descriptions, such as „For input string”, stay inside the program. */
public final class FormError {
    private static final String OTHER = "Sprawdź dane formularza.";

    private FormError() {}

    public static String message(Exception error) {
        return message(error, OTHER);
    }

    public static String message(Exception error, String other) {
        if (error instanceof NumberFormatException) return "Sprawdź liczby w formularzu.";
        var trace = error.getStackTrace();
        boolean ours = trace.length > 0 && trace[0].getClassName().startsWith("pl.nclean.crm.");
        if (ours && error.getMessage() != null) return error.getMessage();
        if (error instanceof DateTimeException) return "Sprawdź datę i godzinę.";
        return other;
    }

    public static List<String> messages(Errors form) {
        return form.getAllErrors().stream().map(FormError::text).distinct().toList();
    }

    private static String text(ObjectError error) {
        return error instanceof FieldError field && field.isBindingFailure() || error.getDefaultMessage() == null ? OTHER : error.getDefaultMessage();
    }

    public static String required(Map<String, String> fields, String name) {
        String value = fields.get(name);
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Uzupełnij wymagane dane formularza.");
        return value;
    }
}
