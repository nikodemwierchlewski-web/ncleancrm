package com.example.Ncleanblogapp.errors;

public class NotFoundException extends RuntimeException {
    public NotFoundException(){
        super("Przepraszamy, niestety nie znalezlismy drzwi do których chcesz iść");
    }
}
