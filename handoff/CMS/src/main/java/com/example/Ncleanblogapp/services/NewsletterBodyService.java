package com.example.Ncleanblogapp.services;

import java.util.Optional;

import org.springframework.stereotype.Service;

import com.example.Ncleanblogapp.models.NewsletterBody;
import com.example.Ncleanblogapp.repositories.NewsletterBodyRepository;

import lombok.RequiredArgsConstructor;

/** Wiadomość powitalna newslettera. Jest jedna: pierwszy wiersz tabeli. */
@Service
@RequiredArgsConstructor
public class NewsletterBodyService {
    private final NewsletterBodyRepository newsletterBodyRepository;

    public Optional<NewsletterBody> current(){
        return newsletterBodyRepository.findFirstByOrderByIdAsc();
    }

    /** Pusta tabela: pierwszy zapis zakłada wpis, zamiast kończyć się błędem. */
    public NewsletterBody save(String title, String body){
        NewsletterBody message = current().orElseGet(NewsletterBody::new);
        message.setTitle(title);
        message.setBody(body);
        return newsletterBodyRepository.save(message);
    }
}
