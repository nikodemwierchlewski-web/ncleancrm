package com.example.Ncleanblogapp.services;

import java.util.List;
import java.util.Optional;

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
                Optional<NewsletterBody> optionalNewsletterBody = newsletterBodyRepository.findById(updatedNewsletterBody.getId());
        if(optionalNewsletterBody.isPresent()){
            NewsletterBody newsletterBodyToChange = optionalNewsletterBody.get();
            newsletterBodyToChange.setTitle(updatedNewsletterBody.getTitle());
            newsletterBodyToChange.setBody(updatedNewsletterBody.getBody());
            return newsletterBodyRepository.save(newsletterBodyToChange);
        } else {
        throw new IllegalArgumentException("NewsletterBody with the given ID not found");
        }
    }
    // Usunięcie obecnego body
    public void deleteNewsletterBody(Long id){
         newsletterBodyRepository.deleteById(id);
    }
}
