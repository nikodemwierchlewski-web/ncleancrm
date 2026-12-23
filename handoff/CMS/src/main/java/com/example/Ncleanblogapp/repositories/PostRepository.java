package com.example.Ncleanblogapp.repositories;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.example.Ncleanblogapp.models.Post;

@Repository
public interface PostRepository extends JpaRepository<Post, Long> {

    Page<Post> findByTitleContainingIgnoreCase(String keyword, Pageable pageable);

    Optional<Post> findByHtmlUrl(String htmlUrl);

    boolean existsByHtmlUrl(String htmlUrl);

    Page<Post> findByAccountIdOrderByIdDesc(Long accountId, Pageable pageable);
}

