package com.example.Ncleanblogapp.event;

import com.example.Ncleanblogapp.models.PoloNarcoMail;

public class NarcoEmailClientsJoinEvent {
    	private final PoloNarcoMail poloNarcoMail;
	public NarcoEmailClientsJoinEvent (PoloNarcoMail poloNarcoMail){
		this.poloNarcoMail = poloNarcoMail;
	}
	public PoloNarcoMail getRequest(){
		return poloNarcoMail;
	}
}
