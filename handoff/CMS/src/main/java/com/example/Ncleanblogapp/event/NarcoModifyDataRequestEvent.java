package com.example.Ncleanblogapp.event;

import com.example.Ncleanblogapp.models.NarcoDataReqeustModify;

public class NarcoModifyDataRequestEvent{
	private final NarcoDataReqeustModify request;
	
	public NarcoModifyDataRequestEvent (NarcoDataReqeustModify request){
		this.request = request;
	}
	
	public NarcoDataReqeustModify getRequest(){
		return request;
	}
}
