package com.example.Ncleanblogapp.event;

import com.example.Ncleanblogapp.models.NarcoEmailRemoveRequest;


// Tworzenie Eventu jako nośnik danych
public class NarcoEmailRemoveRequestEvent {
    
    private final NarcoEmailRemoveRequest request;


    public NarcoEmailRemoveRequestEvent (NarcoEmailRemoveRequest request){
        this.request = request;
    }

    public NarcoEmailRemoveRequest getRequest(){
        return request;
    }
}
