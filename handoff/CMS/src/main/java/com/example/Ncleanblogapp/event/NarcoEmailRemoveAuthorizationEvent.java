package com.example.Ncleanblogapp.event;

public class NarcoEmailRemoveAuthorizationEvent {
    private final String email;
	private final String name;
	
	public NarcoEmailRemoveAuthorizationEvent(String email, String name){
		this.email = email;
		this.name = name;
	}
	
	public String getEmail(){
		return email;
	}
	
	public String getName(){
		return name;
	}
}
