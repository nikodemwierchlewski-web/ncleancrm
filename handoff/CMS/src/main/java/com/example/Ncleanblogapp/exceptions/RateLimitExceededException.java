package com.example.Ncleanblogapp.exceptions;

public class RateLimitExceededException extends RuntimeException {

    public RateLimitExceededException(){
        super("Przekroczono liczbę dozwolonych prób!");
    }
    
}
