package com.example.Ncleanblogapp.controllers;

import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.Ncleanblogapp.models.NcleanEmail;
import com.example.Ncleanblogapp.models.PoloNarcoDataChangeAuth;
import com.example.Ncleanblogapp.models.PoloNarcoDataChangeRequest;
import com.example.Ncleanblogapp.models.PoloNarcoDataDelete;
import com.example.Ncleanblogapp.models.PoloNarcoDataDeleteConfirm;
import com.example.Ncleanblogapp.models.PoloNarcoMail;
import com.example.Ncleanblogapp.services.ContactIntake;
import com.example.Ncleanblogapp.services.NarcoEmailRemoveRequestService;
import com.example.Ncleanblogapp.services.NarcoHelperDataService;
import com.example.Ncleanblogapp.services.NarcoModifyRequestService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Adresy dla strony polonarko.com i dawny adres formularza NCLEAN. Błędy zamienia na odpowiedzi RestGlobalExceptionHandler. */
@RestController
@RequestMapping("mail/api")
@CrossOrigin
@RequiredArgsConstructor
public class NcleanEmailController {
    private static final String WRONG_DATA = "Niepoprawne dane wejściowe", CHECK_MAIL = "Obserwuj swoją skrzynkę!";

    private final NarcoHelperDataService newsletter;
    private final NarcoModifyRequestService changes;
    private final NarcoEmailRemoveRequestService removals;
    private final ContactIntake intake;

    @PostMapping("/nclean-send-email")
    public ResponseEntity<String> sendEmail(@Valid @RequestBody NcleanEmail form, BindingResult errors) {
        if (errors.hasErrors()) return ResponseEntity.badRequest().body("Błąd walidacji!");
        try {
            intake.receive(form);
            return ResponseEntity.ok("Przyjęto zgłoszenie.");
        } catch (RuntimeException failure) {
            return ResponseEntity.status(503).body("Nie udało się przyjąć zgłoszenia. Spróbuj ponownie.");
        }
    }

    @PostMapping("/polo-send-email")
    public ResponseEntity<Map<String, String>> join(@Valid @RequestBody PoloNarcoMail form, BindingResult errors) {
        if (errors.hasErrors()) return refused(errors.getFieldError().getDefaultMessage());
        newsletter.saveNarcoEmailClient(form);
        return done("Wiadomość z kodem rabatowym została wysłana na twoją skrzynkę e-mail!");
    }

    @PostMapping("/polo-user-data-delete")
    public ResponseEntity<Map<String, String>> askToLeave(@Valid @RequestBody PoloNarcoDataDelete form, BindingResult errors) {
        if (errors.hasErrors()) return refused(WRONG_DATA);
        removals.processDeleteRequest(form.getEmail());
        return done(CHECK_MAIL);
    }

    @PostMapping("/polo-user-data-delete-confirmation")
    public ResponseEntity<Map<String, String>> leave(@Valid @RequestBody PoloNarcoDataDeleteConfirm form, BindingResult errors) {
        if (errors.hasErrors()) return refused(WRONG_DATA);
        newsletter.confirmDeleteRequest(form.getAuthCode());
        return done("Operacja zostala potwierdzona pomyslnie. Dane zostaly usuniete!");
    }

    @PostMapping("/polo-user-data-change-request")
    public ResponseEntity<Map<String, String>> askToChange(@Valid @RequestBody PoloNarcoDataChangeRequest form, BindingResult errors) {
        if (errors.hasErrors()) return refused(WRONG_DATA);
        changes.processUserChangeData(form.getEmail());
        return done(CHECK_MAIL);
    }

    @PostMapping("/polo-user-data-change-auth")
    public ResponseEntity<Map<String, String>> change(@Valid @RequestBody PoloNarcoDataChangeAuth form, BindingResult errors) {
        if (errors.hasErrors()) return refused(WRONG_DATA);
        newsletter.authorizeAndModifyUserData(form);
        return done("Dane zostaly zmienione!");
    }

    private static ResponseEntity<Map<String, String>> done(String message) {
        return ResponseEntity.ok(Map.of("message", message));
    }

    private static ResponseEntity<Map<String, String>> refused(String message) {
        return ResponseEntity.badRequest().body(Map.of("message", message));
    }
}
