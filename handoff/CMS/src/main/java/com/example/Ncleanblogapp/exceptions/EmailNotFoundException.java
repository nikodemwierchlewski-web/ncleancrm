package com.example.Ncleanblogapp.exceptions;

public class EmailNotFoundException extends RuntimeException{
    
    public EmailNotFoundException(){
        super("Podany adres email nie widnieje w bazie danych POLONARKO!");
    }
    
}
