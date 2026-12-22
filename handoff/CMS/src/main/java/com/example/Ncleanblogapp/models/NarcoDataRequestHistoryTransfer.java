package com.example.Ncleanblogapp.models;

import java.time.LocalDateTime;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class NarcoDataRequestHistoryTransfer {

	private LocalDateTime createdAt;
	
	private LocalDateTime expiredDate;
	
	private LocalDateTime confirmationDate;
	
	private String status;
	
	private int numberOfRequests;
	
	private String deletedEmail;
	
	private String deletedName;
	
	private String telephone;

}
