package com.example.Ncleanblogapp.models;

import java.time.LocalDateTime;

import com.example.Ncleanblogapp.models.Enums.NarcoModifyRequestStatus;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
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
@Table(name="narco_data_request_modify")
public class NarcoDataReqeustModify{
	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;
	
	private String authCode;
	
	private LocalDateTime createdAt;
	
	private LocalDateTime expiredDate;
	
	private LocalDateTime confirmationDate;
	
	@Enumerated(EnumType.STRING)
	private NarcoModifyRequestStatus status;
	
	private int numberOfRequests;
	
	@OneToOne
	@JoinColumn(name="narcoEmailClients_id")
	private NarcoEmailClients narcoEmailClients;
	
}