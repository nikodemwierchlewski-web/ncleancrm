package com.example.Ncleanblogapp.exceptionsRestController;

import java.util.HashMap;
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

@RestControllerAdvice
public class RestGlobalExceptionHandler {

    @ExceptionHandler(EmailNotFoundException.class)
    public ResponseEntity<Map<String,String>> handleEmailNotFound(EmailNotFoundException ex){
        Map<String, String> errorResponse = new HashMap<>();
        errorResponse.put("message", ex.getMessage());
        return ResponseEntity
            .status(HttpStatus.NOT_FOUND)
            .contentType(MediaType.APPLICATION_JSON)
            .body(errorResponse);        
    }

    @ExceptionHandler(RateLimitExceededException.class)
    public ResponseEntity<Map<String,String>> handleRateLimit(RateLimitExceededException ex){
        Map<String, String> errorResponse = new HashMap<>();
        errorResponse.put("message", ex.getMessage());
        return ResponseEntity
            .status(HttpStatus.TOO_MANY_REQUESTS)
            .contentType(MediaType.APPLICATION_JSON)
            .body(errorResponse);        
    }

    @ExceptionHandler(AuthCodeExpiredException.class)
    public ResponseEntity<Map<String,String>> handleAuthCodeExpired(AuthCodeExpiredException ex){
        Map<String, String> errorResponse = new HashMap<>();
        errorResponse.put("message", ex.getMessage());
        return ResponseEntity
            .status(HttpStatus.NOT_EXTENDED)
            .contentType(MediaType.APPLICATION_JSON)
            .body(errorResponse);
    }

    @ExceptionHandler(InvalidAuthCodeException.class)
    public ResponseEntity<Map<String,String>> handleAuthCodeInvalid(InvalidAuthCodeException ex){
        Map<String, String> errorResponse = new HashMap<>();
        errorResponse.put("message", ex.getMessage());
        return ResponseEntity
            .status(HttpStatus.NOT_FOUND)
            .contentType(MediaType.APPLICATION_JSON)
            .body(errorResponse);
    }
    
    @ExceptionHandler(ClientExistsException.class)
    public ResponseEntity<Map<String, String>> handleClientExists(ClientExistsException ex){
	Map<String, String> errorResponse = new HashMap<>();
    errorResponse.put("message", ex.getMessage());
    return ResponseEntity
        .status(HttpStatus.CONFLICT) // lub HttpStatus.FOUND jeśli koniecznie chcesz 302
        .contentType(MediaType.APPLICATION_JSON)
        .body(errorResponse);
}
}
