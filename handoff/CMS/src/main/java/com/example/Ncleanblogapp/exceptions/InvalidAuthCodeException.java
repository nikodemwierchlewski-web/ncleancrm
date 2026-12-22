package com.example.Ncleanblogapp.exceptions;

public class InvalidAuthCodeException extends RuntimeException {
    
    public InvalidAuthCodeException(){
        super("Błędny kod autoryzacyjny!");
    }
}
