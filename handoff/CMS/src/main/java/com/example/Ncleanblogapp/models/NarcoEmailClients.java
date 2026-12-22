package com.example.Ncleanblogapp.models;
import lombok.*;
import net.sf.jsqlparser.expression.DateTimeLiteralExpression.DateTime;

import java.time.LocalDateTime;

import jakarta.persistence.*;


@Entity
@Getter
@Setter
@NoArgsConstructor
@ToString
@Builder
@AllArgsConstructor
@Table(name="email_narco_clients")
public class NarcoEmailClients {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;
    private String email;
    private String telephone;
    private boolean isApproved;
    private LocalDateTime approvalDate;
    // DO obslugi weryfikacji
    private boolean requestTrue;

    @OneToOne(mappedBy = "narcoEmailClients", cascade = CascadeType.ALL)
    private NarcoEmailRemoveRequest narcoEmailRemoveRequest;

    @OneToOne(mappedBy = "narcoEmailClients", cascade = CascadeType.ALL)
    private NarcoDataReqeustModify narcoDataReqeustModify;


    @Override
    public String toString() {
        return "Email Narco Clients{" +
                ", Imię='" + name + "'" +
                ", Adres email='" + email + "'" +
                ", Numer telefonu='" + telephone + "'" +
                ", Data zgody='" + approvalDate +"'" +
                ", Czy wyrażono zgode='" + isApproved +"'" +
                ", Czy proces się powiódł i nie zostałem poinformowany?='" + requestTrue + ";"+
                "}";

    }

}
