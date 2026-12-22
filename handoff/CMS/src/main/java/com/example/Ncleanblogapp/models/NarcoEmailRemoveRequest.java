package com.example.Ncleanblogapp.models;

import java.time.LocalDateTime;

import com.example.Ncleanblogapp.models.Enums.NarcoRemovingStatus;

import jakarta.annotation.Generated;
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
import lombok.ToString;
import net.sf.jsqlparser.expression.DateTimeLiteralExpression.DateTime;

@Entity
@Getter
@Setter
@ToString
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "narco_delete_requests")
public class NarcoEmailRemoveRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    @OneToOne
    @JoinColumn(name ="narcoEmailClients_id", nullable = true)
    private NarcoEmailClients narcoEmailClients;

    private String authCode;

    private LocalDateTime sendDate;

    private LocalDateTime expiredDate;

    private LocalDateTime createdAt;

    private LocalDateTime confirmationDate;

    private boolean wasSended;

    @Enumerated(EnumType.STRING)
    private NarcoRemovingStatus status;

    private int numberOfRequests;
    
}
