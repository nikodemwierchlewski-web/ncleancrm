package com.example.Ncleanblogapp.exceptions;

public class ClientExistsException extends RuntimeException {
	public ClientExistsException(){
		super("Jestes juz czescia komitywu!");
	}
}