package com.example.Ncleanblogapp.models;

import java.time.LocalDateTime;


import jakarta.persistence.Entity;

import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Setter
@Getter
@AllArgsConstructor
@NoArgsConstructor
@Builder
@Table(name="narco_data_requests_history")
public class NarcoDataRequestsHistory {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;
	
	private LocalDateTime createdAt;
	
	private LocalDateTime expiredDate;
	
	private LocalDateTime confirmationDate;
	
	private String status;
	
	private int numberOfRequests;
	
	private String deletedEmail;
	
	private String deletedName;
	
	private String telephone;
}

