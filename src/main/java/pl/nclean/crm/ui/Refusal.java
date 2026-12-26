package pl.nclean.crm.ui;

import java.util.Map;
import org.springframework.http.ResponseEntity;
import pl.nclean.crm.persistence.RequestReplay;
import pl.nclean.crm.shared.FormError;

/** A refused save, told to the script that sent the form. */
public final class Refusal {
    private static final String REPLAY = "X-Nclean-Replay";

    private Refusal() {}

    public static ResponseEntity<?> json(Exception error) {
        return json(error, FormError.OTHER);
    }

    public static ResponseEntity<?> json(Exception error, String other) {
        if (error instanceof RequestReplay.Conflict conflict)
            return ResponseEntity.status(409)
                    .header(REPLAY, conflict.href())
                    .body(Map.of("message", conflict.getMessage(), "href", conflict.href()));
        return ResponseEntity.badRequest().body(Map.of("message", FormError.message(error, other)));
    }
}
