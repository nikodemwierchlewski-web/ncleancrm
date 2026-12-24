package com.example.Ncleanblogapp.models;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class PoloNarcoMail {
    
    @NotEmpty(message = "Pole imię nie może być puste!")
    @Size(min = 3,max= 20, message = "Pole Imię musi posiadać przynajmniej 3 litery ale nie więcej niż 20!")
    @Pattern(regexp = "^[\\p{L}\\s']+$", message = "Pole musi zawierać tylko litery bez znaków specjalnych!")
    private String name;

    @NotEmpty(message = "Pole email nie może być puste!")
    @Email(message = "Pole email nie przechodzi weryfikacji!")
    private String email;


    @NotEmpty(message = "Pole telefon nie może być puste!")
    @Size(min= 9,max=14, message = "Pole telefon musi posiadać przynajmniej 9 liczb!")
    @Pattern(regexp = "^[0-9]+$", message = "Pole telefon musi się składać tylko z liczb od 0 do 9!")
    private String telephone;

    @NotNull(message = "Zgoda musi zostać udzielona!")
    @AssertTrue(message = "Zgoda musi zostać udzielona!")
    private Boolean isApproved;
}
