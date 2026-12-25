package com.example.Ncleanblogapp.models;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class Opinion {
    private String author;
    private String date;
    private String description;
    private String link;
    private String source;

    /** Skrót treści, po którym panel rozpoznaje opinię. */
    @JsonIgnore
    public String getId() {
        return Integer.toHexString(java.util.Objects.hash(author, description));
    }
}
