package com.example.Ncleanblogapp.models;

import jakarta.validation.constraints.*;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class NcleanEmail {
    @NotBlank @Size(max=120)
    @Pattern(regexp="[^\\r\\n]+")
    private String name;
    @NotBlank @Email @Size(max=254)
    private String email;
    @NotBlank @Size(max=30)
    @Pattern(regexp="[+]?(?:[ ()-]*[0-9]){9,15}[ ()-]*")
    private String telephone;
    @Size(max=160)
    private String offer;
    @NotBlank @Size(max=4000)
    private String message;
}
