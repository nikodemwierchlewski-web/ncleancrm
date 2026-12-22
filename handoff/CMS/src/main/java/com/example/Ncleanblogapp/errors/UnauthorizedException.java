package com.example.Ncleanblogapp.errors;

public class UnauthorizedException extends RuntimeException {
    public UnauthorizedException(){
       super("Nie posiadasz uprawnień do wykonania akcji!");
    }
}

