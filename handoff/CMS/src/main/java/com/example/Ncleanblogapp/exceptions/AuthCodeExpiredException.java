package com.example.Ncleanblogapp.exceptions;

public class AuthCodeExpiredException  extends RuntimeException{

    public AuthCodeExpiredException(){
        super("Kod autoryzacyjny wygasł!");
    }
    
}
