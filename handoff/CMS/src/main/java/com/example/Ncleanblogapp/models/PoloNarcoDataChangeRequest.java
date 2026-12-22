package com.example.Ncleanblogapp.models;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotEmpty;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class PoloNarcoDataChangeRequest {

    @NotEmpty(message = "Pole email nie może być puste!")
    @Email(message = "Pole email nie przechodzi weryfikacji!")
    private String email;
    
}
