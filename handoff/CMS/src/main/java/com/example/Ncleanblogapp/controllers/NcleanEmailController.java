package com.example.Ncleanblogapp.controllers;
import java.util.HashMap;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.ExceptionHandler;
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
import com.example.Ncleanblogapp.services.*;
import jakarta.mail.MessagingException;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Valid;


// @Validated
@RestController
@RequestMapping("mail")
@CrossOrigin
public class NcleanEmailController {

    @Autowired
    private NarcoHelperDataService narcoHelperDataService;

    @Autowired
	private NarcoModifyRequestService narcoModifyRequestService;

    @Autowired
    NarcoEmailRemoveRequestService narcoEmailRemoveRequestService;

    @Autowired
    private com.example.Ncleanblogapp.services.ContactIntake intake;

    // NcleanEmailController(services.NarcoEmailRemoveRequestService narcoEmailRemoveRequestService) {
    //     this.narcoEmailRemoveRequestService = narcoEmailRemoveRequestService;
    // }

    @PostMapping("/api/nclean-send-email")
    public ResponseEntity<String> sendEmail(@Valid @RequestBody NcleanEmail emailStructure, BindingResult bindingResult) {
        if(bindingResult.hasErrors()){
            return ResponseEntity.badRequest().body("Błąd walidacji!");
        }
        try {
            intake.receive(emailStructure);
            return ResponseEntity.ok("Przyjęto zgłoszenie.");
        } catch (RuntimeException failure) {
            return ResponseEntity.status(503).body("Nie udało się przyjąć zgłoszenia. Spróbuj ponownie.");
        }
    }

    @PostMapping("/api/polo-send-email")
    public ResponseEntity<Map<String, String>> sendNarcoEmail(@RequestBody @Valid PoloNarcoMail narcoEmailClients, BindingResult bindingResult) throws MessagingException {
        
        // if(bindingResult.hasErrors()){
        //     return ResponseEntity.badRequest().body("SPIERDALAJ ĆPUNIE!");
        // }
        if(bindingResult.hasErrors()){
            Map<String,String> errorResponse = new HashMap<>();
            errorResponse.put("message",String.valueOf(bindingResult.getFieldError().getDefaultMessage()));
            return ResponseEntity.badRequest().contentType(MediaType.APPLICATION_JSON).body(errorResponse);
        }

        narcoHelperDataService.saveNarcoEmailClient(narcoEmailClients);
        // mailService.sendPoloNarcoMail(narcoEmailClients);
        // String stringOk = "Succesfully sent the email!!!";
        Map<String,String> successResponse = new HashMap<>();
        successResponse.put("message", "Wiadomość z kodem rabatowym została wysłana na twoją skrzynkę e-mail!");
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body(successResponse);
    }

    // Składanie requestu do usuwania danych
    @PostMapping("/api/polo-user-data-delete")
    public ResponseEntity<Map<String, String>>deleteUserData(@RequestBody @Valid PoloNarcoDataDelete poloNarcoDataDelete, BindingResult bindingResult) {

        // if(bindingResult.hasErrors()){
        //     return ResponseEntity.badRequest().body("SPIERDALAJ ĆPUNIE!");
        // }
        // narcoEmailRemoveRequestService.processDeleteRequest(poloNarcoDataDelete.getEmail());
        // return ResponseEntity.ok().body("Usunięto dane");
            if (bindingResult.hasErrors()) {
        Map<String, String> errorResponse = new HashMap<>();
        errorResponse.put("message", "Niepoprawne dane wejściowe");
        return ResponseEntity.badRequest()
                             .contentType(MediaType.APPLICATION_JSON)
                             .body(errorResponse);
    }

    narcoEmailRemoveRequestService.processDeleteRequest(poloNarcoDataDelete.getEmail());

    Map<String, String> successResponse = new HashMap<>();
    successResponse.put("message", "Obserwuj swoją skrzynkę!");
    return ResponseEntity.ok()
                         .contentType(MediaType.APPLICATION_JSON)
                         .body(successResponse);

    }
    // Potwierdzenie operacji usuwania danych
    @PostMapping("/api/polo-user-data-delete-confirmation")
    public ResponseEntity<Map<String, String>> confirmDeleteUserData(@RequestBody @Valid PoloNarcoDataDeleteConfirm poloNarcoDataDeleteConfirm, BindingResult bindingResult){
	
        if (bindingResult.hasErrors()) {
            Map<String, String> errorResponse = new HashMap<>();
            errorResponse.put("message", "Niepoprawne dane wejściowe");
            return ResponseEntity.badRequest()
                                 .contentType(MediaType.APPLICATION_JSON)
                                 .body(errorResponse);
        }
	narcoHelperDataService.confirmDeleteRequest(poloNarcoDataDeleteConfirm.getAuthCode());
    Map<String, String> successResponse = new HashMap<>();
    successResponse.put("message", "Operacja zostala potwierdzona pomyslnie. Dane zostaly usuniete!");
    return ResponseEntity.ok()
    .contentType(MediaType.APPLICATION_JSON)
    .body(successResponse);
}


// do przyjecia requesta o zmianie danych
@PostMapping("/api/polo-user-data-change-request")
public ResponseEntity<Map<String, String>> getUserChangeDataRequest(@RequestBody @Valid PoloNarcoDataChangeRequest poloNarcoDataChangeRequest, BindingResult bindingResult){
    if (bindingResult.hasErrors()) {
        Map<String, String> errorResponse = new HashMap<>();
        errorResponse.put("message", "Niepoprawne dane wejściowe");
        return ResponseEntity.badRequest()
                             .contentType(MediaType.APPLICATION_JSON)
                             .body(errorResponse);
    }
	
	// Handler dla procesu zmiany danych
	narcoModifyRequestService.processUserChangeData(poloNarcoDataChangeRequest.getEmail());
    Map<String, String> successResponse = new HashMap<>();
    successResponse.put("message", "Obserwuj swoją skrzynkę!");
    return ResponseEntity.ok()
    .contentType(MediaType.APPLICATION_JSON)
    .body(successResponse);
}

// Do zmiany danych i autoryzacji
@PostMapping("/api/polo-user-data-change-auth")
public ResponseEntity<Map<String, String>>  authorizeAndModifyUserData(@RequestBody @Valid PoloNarcoDataChangeAuth poloNarcoDataChangeAuth, BindingResult bindingResult){
    if (bindingResult.hasErrors()) {
        Map<String, String> errorResponse = new HashMap<>();
        errorResponse.put("message", "Niepoprawne dane wejściowe");
        return ResponseEntity.badRequest()
                             .contentType(MediaType.APPLICATION_JSON)
                             .body(errorResponse);
    }
	
	narcoHelperDataService.authorizeAndModifyUserData(poloNarcoDataChangeAuth);
    Map<String, String> successResponse = new HashMap<>();
    successResponse.put("message", "Dane zostaly zmienione!");
    return ResponseEntity.ok()
    .contentType(MediaType.APPLICATION_JSON)
    .body(successResponse);
}


    
    
    
}
