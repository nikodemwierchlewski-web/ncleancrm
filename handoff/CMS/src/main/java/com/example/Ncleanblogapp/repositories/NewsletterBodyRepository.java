package com.example.Ncleanblogapp.repositories;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.example.Ncleanblogapp.models.NewsletterBody;

@Repository
public interface NewsletterBodyRepository extends JpaRepository<NewsletterBody,Long> {
    Optional<NewsletterBody> findFirstByOrderByIdAsc();
}
