package com.example.Ncleanblogapp.event;


import com.example.Ncleanblogapp.models.PoloNarcoDataChangeAuth;

public class NarcoModifyDataAuthEvent {

    private final PoloNarcoDataChangeAuth request;
	
	public NarcoModifyDataAuthEvent (PoloNarcoDataChangeAuth request){
		this.request = request;
	}
	
	public PoloNarcoDataChangeAuth getRequest(){
		return request;
	}
    
}
