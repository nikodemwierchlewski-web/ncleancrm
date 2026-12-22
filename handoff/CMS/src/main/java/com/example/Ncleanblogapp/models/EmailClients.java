package com.example.Ncleanblogapp.models;

import lombok.*;
import jakarta.persistence.*;

@Entity
@Getter
@Setter
@NoArgsConstructor
@ToString
@Builder
@AllArgsConstructor
@Table(name="email_clients")
public class EmailClients {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;
    private String email;
    private String telephone;


    @Override
    public String toString() {
        return "Email Client{" +
                ", Imię='" + name + "'" +
                ", Adres email='" + email + "'" +
                ", Numer telefonu='" + telephone + "'" +
                "}";

    }

}
