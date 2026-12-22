package com.example.Ncleanblogapp.models;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class PoloNarcoDataChangeAuth{
	// Dodac walidacje dla AuthCode!!!!
    @Size(max = 6, message = "Pole kodu autoryzacyjnego musi posiadać conajmniej 6 cyfr!")
    @Pattern(regexp = "^[0-9]+$", message = "Pole telefon musi się składać tylko z liczb od 0 do 9!")
	private String authCode;

    @Email(message = "Pole email nie przechodzi weryfikacji!")
    private String email;

    @Pattern(regexp = "^[\\p{L}\\s']+$", message = "Pole musi zawierać tylko litery bez znaków specjalnych!")
	private String name;

    @Pattern(regexp = "^[0-9]+$", message = "Pole telefon musi się składać tylko z liczb od 0 do 9!")
	private String telephone;

}
