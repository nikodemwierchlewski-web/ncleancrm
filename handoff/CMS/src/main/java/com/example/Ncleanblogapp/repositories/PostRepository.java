package com.example.Ncleanblogapp.repositories;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.example.Ncleanblogapp.models.Post;

import java.time.LocalDateTime;

// This is where we have access trough controllers.

@Repository
public interface PostRepository extends JpaRepository<Post, Long> {

    Page<Post> findByTitleContainingIgnoreCase(String keyword, Pageable pageable);

    // List<Post> findByTitle(String title);

    Optional<Post> findByHtmlUrl(String htmlUrl);

    boolean existsByHtmlUrl(String htmlUrl);

    List<Post> findByTitleContaining(String title);

    List<Post> findByCreatedAt(LocalDateTime createdAt);

    List<Post> findByUpdatedAt(LocalDateTime updatedAt);

    List<Post> findByBodyContaining(String body);

    List<Post> findByAccountId(Long accountId);

    // List<Post> getNumberOfPosts(Pageable pageable);
}

