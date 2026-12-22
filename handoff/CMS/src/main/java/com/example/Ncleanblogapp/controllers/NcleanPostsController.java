package com.example.Ncleanblogapp.controllers;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Sort.Direction;
import org.springframework.data.domain.Sort.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RestController;

import com.example.Ncleanblogapp.dto.NcleanPostsDtoResponse;
import com.example.Ncleanblogapp.dto.PostDto;
import com.example.Ncleanblogapp.models.Post;
import com.example.Ncleanblogapp.repositories.PostRepository;
import com.example.Ncleanblogapp.services.PostService;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.format.DateTimeFormatter;



@RestController
@RequiredArgsConstructor
public class NcleanPostsController {

    @Autowired
    private final PostService postService;

    @Autowired
    private final PostRepository postRepository;

    @GetMapping("/api/nclean-posts")
    public ResponseEntity<NcleanPostsDtoResponse> getPageablePosts( @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "1") int size,
            @RequestParam(defaultValue = "id,asc") String[] sort) {
       
                try{
                    List<Post> posts = new ArrayList<Post>();
                    List<PostDto> postsDto = new ArrayList<>();
                    String sortField = sort[0];
                    String sortDirection = sort[1];
                    Direction direction = sortDirection.equals("desc") ? Sort.Direction.DESC : Sort.Direction.ASC;
                    Order order = new Order(direction,sortField);

                    Pageable pageable = PageRequest.of(page - 1, size , Sort.by(order));
                    Page<Post> pageTuts;

                    pageTuts = postRepository.findAll(pageable);
                    

                    posts = pageTuts.getContent();
                    for(Post post : posts){
                        postsDto.add(new PostDto(post));
                    }
                    NcleanPostsDtoResponse ncleanPostsDtoResponse = new NcleanPostsDtoResponse();
                    ncleanPostsDtoResponse.setPostsDto(postsDto);

                    ncleanPostsDtoResponse.setTotalCountOfPost(postRepository.findAll().size());
                    System.out.println(postsDto.get(0).getBody());
                    System.out.println(postsDto.get(1).getBody());
                    return ResponseEntity.ok(ncleanPostsDtoResponse);

                } catch (Exception e) {
                    throw new RuntimeException("Something GO Wrong!");
                }
    }
}