package com.example.Ncleanblogapp.config;

import com.example.Ncleanblogapp.models.NcleanHomeMostChoosed;
import com.example.Ncleanblogapp.services.FileService;
import com.example.Ncleanblogapp.services.NcleanHomeMostChoosedService;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

@Component
public record SeedData(FileService files, NcleanHomeMostChoosedService sections) implements CommandLineRunner {
    @Override public void run(String... args) {
        files.init();
        if (sections.seedDataFind("mostChosed").isEmpty()) {
            var section = new NcleanHomeMostChoosed();
            section.setSectionName("mostChosed");
            sections.createNcleanHomeSection(section);
        }
    }
}
