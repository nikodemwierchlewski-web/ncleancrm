package com.example.Ncleanblogapp.repositories;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import com.example.Ncleanblogapp.models.Post;

@Repository
public interface PostRepository extends JpaRepository<Post, Long> {

    Page<Post> findByTitleContainingIgnoreCase(String keyword, Pageable pageable);

    Optional<Post> findByHtmlUrl(String htmlUrl);

    boolean existsByHtmlUrl(String htmlUrl);

    /** Wpis bez treści: do listy „inne wpisy” i mapy strony. */
    record Listed(Long id, String title, String htmlUrl, LocalDateTime createdAt, LocalDateTime updatedAt) { }

    @Query("select new com.example.Ncleanblogapp.repositories.PostRepository$Listed(p.id, p.title, p.htmlUrl, p.createdAt, p.updatedAt) from Post p order by p.id desc")
    List<Listed> listed();

    Page<Post> findByAccountIdOrderByIdDesc(Long accountId, Pageable pageable);
}

