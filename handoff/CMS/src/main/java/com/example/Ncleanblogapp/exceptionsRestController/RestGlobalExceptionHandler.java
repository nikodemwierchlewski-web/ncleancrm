package com.example.Ncleanblogapp.exceptionsRestController;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.example.Ncleanblogapp.exceptions.AuthCodeExpiredException;
import com.example.Ncleanblogapp.exceptions.ClientExistsException;
import com.example.Ncleanblogapp.exceptions.EmailNotFoundException;
import com.example.Ncleanblogapp.exceptions.InvalidAuthCodeException;
import com.example.Ncleanblogapp.exceptions.RateLimitExceededException;

/** Odmowy newslettera. Strona polonarko.com rozpoznaje je po numerze odpowiedzi i pokazuje treść z pola message. */
@RestControllerAdvice
public class RestGlobalExceptionHandler {
    @ExceptionHandler({EmailNotFoundException.class, InvalidAuthCodeException.class})
    public ResponseEntity<Map<String, String>> unknown(RuntimeException reason) {
        return refused(HttpStatus.NOT_FOUND, reason);
    }

    @ExceptionHandler(RateLimitExceededException.class)
    public ResponseEntity<Map<String, String>> tooOften(RateLimitExceededException reason) {
        return refused(HttpStatus.TOO_MANY_REQUESTS, reason);
    }

    @ExceptionHandler(AuthCodeExpiredException.class)
    public ResponseEntity<Map<String, String>> expired(AuthCodeExpiredException reason) {
        return refused(HttpStatus.NOT_EXTENDED, reason);
    }

    @ExceptionHandler(ClientExistsException.class)
    public ResponseEntity<Map<String, String>> alreadyThere(ClientExistsException reason) {
        return refused(HttpStatus.CONFLICT, reason);
    }

    private static ResponseEntity<Map<String, String>> refused(HttpStatus status, RuntimeException reason) {
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_JSON).body(Map.of("message", reason.getMessage()));
    }
}
