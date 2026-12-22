package com.example.Ncleanblogapp.models;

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
}
