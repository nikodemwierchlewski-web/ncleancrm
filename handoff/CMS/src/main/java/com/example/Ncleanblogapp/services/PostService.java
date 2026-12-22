package com.example.Ncleanblogapp.services;

import lombok.RequiredArgsConstructor;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.Ncleanblogapp.dto.NcleanAdditionalPagesDto;
import com.example.Ncleanblogapp.dto.NcleanBlogPostSitemapDto;
import com.example.Ncleanblogapp.errors.NotFoundException;
import com.example.Ncleanblogapp.errors.UnauthorizedException;
import com.example.Ncleanblogapp.models.Post;
import com.example.Ncleanblogapp.repositories.PostRepository;

import java.io.IOException;
import java.security.Principal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class PostService {


    private final PostRepository postRepository;

    private final FileService fileService;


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

    public void delete(Long id,Principal loggedUser) throws IOException {
        Optional <Post> optionalPost = postRepository.findById(id);
        if(optionalPost.isPresent()){
            Post postToDelete = optionalPost.get();
            if(postToDelete.getAccount().getEmail().equals(loggedUser.getName())){
                fileService.deleteFiles(postToDelete.getImageFilePath());
                postToDelete.getImages().stream().forEach(fileToDelete -> {
                    try {
                        fileService.deleteFiles(fileToDelete);
                    } catch (IOException e) {
                        e.printStackTrace();
                    }
                });
                postRepository.delete(postToDelete);
            } else {
                throw new UnauthorizedException();
            }
        } else {
            throw new NotFoundException();
        }
        // postRepository.delete(post);
    }

    public Post updatePost(Long id, Post updatedPost, Principal loggedUser){
        Optional<Post> optionalPost = postRepository.findById(id);
        if(optionalPost.isPresent()){
            Post existingPost = optionalPost.get();
            if(existingPost.getAccount().getEmail().equals(loggedUser.getName())){
                existingPost.setTitle(updatedPost.getTitle());
                existingPost.setBody(updatedPost.getBody());
                existingPost.setUpdatedAt(LocalDateTime.now());
                // String fileName = file.getOriginalFilename();
                
                existingPost.setImageFilePath(updatedPost.getImageFilePath());
                return postRepository.save(existingPost);
            } else {
                // throw new authe ("Użytkownik nie jest właścicielem posta!");
                // throw new RuntimeException("Użytkownik nie jest właścicielem posta!");
                throw new UnauthorizedException();
            }
        } else {
            // throw new RuntimeException("Post o podanym identyfikatorze nie istnieje!");
            throw new NotFoundException();
        }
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

