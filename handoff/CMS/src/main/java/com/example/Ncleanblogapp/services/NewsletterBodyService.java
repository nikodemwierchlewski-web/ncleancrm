package com.example.Ncleanblogapp.services;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import com.example.Ncleanblogapp.models.NewsletterBody;
import com.example.Ncleanblogapp.repositories.NewsletterBodyRepository;

@Service
// @Async
public class NewsletterBodyService {
    
    @Autowired
    private NewsletterBodyRepository newsletterBodyRepository;


    // Odczytanie obecnego body!
    public List<NewsletterBody> getNewsletterBody(){
        return newsletterBodyRepository.findAll();
    }
    
    public NewsletterBody getOneNewsletterBody(Long id){
        return newsletterBodyRepository.getReferenceById(id);
    }
    // Zapis obecnego body
    public NewsletterBody saveNewsletterBody(NewsletterBody newsletterBody){
        return newsletterBodyRepository.save(newsletterBody);
    }

    public NewsletterBody editNewsletterBody(NewsletterBody updatedNewsletterBody){
        // Pusta tabela: pierwszy zapis zakłada wpis, zamiast kończyć się błędem.
        NewsletterBody body = updatedNewsletterBody.getId() == null ? new NewsletterBody()
            : newsletterBodyRepository.findById(updatedNewsletterBody.getId()).orElseGet(NewsletterBody::new);
        body.setTitle(updatedNewsletterBody.getTitle());
        body.setBody(updatedNewsletterBody.getBody());
        return newsletterBodyRepository.save(body);
    }
    // Usunięcie obecnego body
    public void deleteNewsletterBody(Long id){
         newsletterBodyRepository.deleteById(id);
    }
}
