package com.example.Ncleanblogapp.services;

import lombok.RequiredArgsConstructor;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.example.Ncleanblogapp.dto.NcleanAdditionalPagesDto;
import com.example.Ncleanblogapp.dto.NcleanBlogPostSitemapDto;
import com.example.Ncleanblogapp.errors.NotFoundException;
import com.example.Ncleanblogapp.errors.UnauthorizedException;
import com.example.Ncleanblogapp.models.Account;
import com.example.Ncleanblogapp.models.Post;
import com.example.Ncleanblogapp.repositories.PostRepository;

import java.security.Principal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class PostService {


    private final PostRepository postRepository;

    private final PanelPhotos photos;


    public Optional<Post> getById(Long id) {
        return postRepository.findById(id);
    }
    public Optional<Post> getByHtmlUrl(String htmlUrl) {
        return postRepository.findByHtmlUrl(htmlUrl);
    }

    public List<Post> getAll() {
        return postRepository.findAll();
    }

    public Page<Post> paginetedList(Pageable page) {
        int pageSize = page.getPageSize();
        int currentPage = page.getPageNumber();
        int startItem = currentPage * pageSize;
        List<Post> list;

        if (postRepository.findAll().size() < startItem) {
            list = Collections.emptyList();
        } else {
            int toIndex = Math.min(startItem + pageSize, postRepository.findAll().size());
            list = postRepository.findAll().subList(startItem, toIndex);
        }
        Page<Post> postPage = new PageImpl<Post>(list, PageRequest.of(currentPage, pageSize),
                postRepository.findAll().size());
        return postPage;
    }

    public Page<Post> paginetedListPostAccount(Pageable page, Long accountId) {
        int pageSize = page.getPageSize();
        int currentPage = page.getPageNumber();
        int startItem = currentPage * pageSize;
        List<Post> list;

        if (postRepository.findByAccountId(accountId).size() < startItem) {
            list = Collections.emptyList();
        } else {
            int toIndex = Math.min(startItem + pageSize, postRepository.findByAccountId(accountId).size());
            list = postRepository.findByAccountId(accountId).subList(startItem, toIndex);
        }
        Page<Post> postPage = new PageImpl<Post>(list, PageRequest.of(currentPage, pageSize),
                postRepository.findByAccountId(accountId).size());
        return postPage;
    }

    public Post save(Post post) {
        if (post.getId() == null) {
            post.setCreatedAt(LocalDateTime.now());
        }
        // post.setUpdatedUp(LocalDateTime.now());
        post.setUpdatedAt(LocalDateTime.now());
            //  postEvents.publishPostAddedEvent(post);
        return postRepository.save(post);
   
    }


    public List<Post> findByTitleCont(String title) {
        return postRepository.findByTitleContaining(title);
    }

    public List<Post> findByBody(String body) {
        return postRepository.findByBodyContaining(body);
    }

    /** Nowy wpis. Adres powstaje z tytułu w Google i nigdy się nie powtarza. */
    public Post create(Post form, MultipartFile cover, MultipartFile[] gallery, Account author) {
        if (!chosen(cover)) throw new FormRejected("Dodaj zdjęcie główne.");
        Post post = new Post();
        copyText(form, post);
        post.setHtmlUrl(freeUrl(post.getHtmlTitle() == null ? post.getTitle() : post.getHtmlTitle()));
        post.setAccount(author);
        post.setImageFilePath(photos.add(cover));
        post.setImages(addAll(gallery, new ArrayList<>()));
        return save(post);
    }

    /** Zapisuje treść i zdjęcia. Adres zostaje bez zmian, bo zna go Google. */
    public Post update(Long id, Post form, MultipartFile cover, MultipartFile[] gallery, List<String> removed, Principal loggedUser) {
        Post post = own(id, loggedUser);
        copyText(form, post);
        if (chosen(cover)) {
            photos.release(post.getImageFilePath());
            post.setImageFilePath(photos.add(cover));
        }
        List<String> images = post.getImages() == null ? new ArrayList<>() : new ArrayList<>(post.getImages());
        if (removed != null) for (String name : removed) if (images.remove(name)) photos.release(name);
        post.setImages(addAll(gallery, images));
        return save(post);
    }

    public void delete(Long id, Principal loggedUser) {
        Post post = own(id, loggedUser);
        photos.release(post.getImageFilePath());
        if (post.getImages() != null) post.getImages().forEach(photos::release);
        postRepository.delete(post);
    }

    /** Wpis, który ta osoba może zmienić: tylko własny. */
    public Post own(Long id, Principal loggedUser) {
        Post post = postRepository.findById(id).orElseThrow(NotFoundException::new);
        if (!post.getAccount().getEmail().equals(loggedUser.getName())) throw new UnauthorizedException();
        return post;
    }

    private static void copyText(Post form, Post post) {
        post.setTitle(form.getTitle());
        post.setBody(form.getBody() == null ? null : form.getBody().replace("\r\n", "\n"));
        post.setHtmlTitle(form.getHtmlTitle());
        post.setHtmlDescription(form.getHtmlDescription());
        post.setImageAlt(form.getImageAlt());
        post.setPostTag(form.getPostTag());
    }

    private List<String> addAll(MultipartFile[] files, List<String> images) {
        if (files != null) for (MultipartFile file : files) if (chosen(file)) images.add(photos.add(file));
        return images;
    }

    private static boolean chosen(MultipartFile file) {
        return file != null && !file.isEmpty();
    }

    private String freeUrl(String title) {
        String slug = Slug.of(title, 80);
        if (slug.isEmpty()) slug = "wpis";
        String url = slug;
        for (int next = 2; postRepository.existsByHtmlUrl(url); next++) url = slug + "-" + next;
        return url;
    }

    public List<NcleanBlogPostSitemapDto> getPagesForSitemap() {
        return postRepository.findAll().stream().map(this::toSitemapDto).collect(Collectors.toList());
    }

    private NcleanBlogPostSitemapDto toSitemapDto (Post post) {
        String htmlUrl = post.getHtmlUrl();
        var changed = post.getUpdatedAt() != null ? post.getUpdatedAt() : post.getCreatedAt();

        return new NcleanBlogPostSitemapDto(htmlUrl, changed == null ? null : changed.toLocalDate().toString());
    }
}

