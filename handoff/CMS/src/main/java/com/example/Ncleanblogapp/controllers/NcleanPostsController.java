package com.example.Ncleanblogapp.controllers;

import java.util.Set;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Sort.Direction;
import org.springframework.web.bind.annotation.GetMapping;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RestController;

import com.example.Ncleanblogapp.dto.NcleanPostsDtoResponse;
import com.example.Ncleanblogapp.dto.PostDto;
import com.example.Ncleanblogapp.models.Post;
import com.example.Ncleanblogapp.repositories.PostRepository;
import org.springframework.web.bind.annotation.RequestParam;

@RestController
@RequiredArgsConstructor
public class NcleanPostsController {

    private static final Set<String> SORTABLE = Set.of("id", "title", "createdAt", "updatedAt");
    private final PostRepository postRepository;

    @GetMapping("/api/nclean-posts")
    public NcleanPostsDtoResponse getPageablePosts(@RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "1") int size,
            @RequestParam(defaultValue = "id,asc") String[] sort) {
        String field = sort.length > 0 && SORTABLE.contains(sort[0]) ? sort[0] : "id";
        Direction direction = sort.length > 1 && sort[1].equals("desc") ? Direction.DESC : Direction.ASC;
        Page<Post> found = postRepository.findAll(
            PageRequest.of(Math.max(page, 1) - 1, Math.min(Math.max(size, 1), 50), Sort.by(direction, field)));
        return new NcleanPostsDtoResponse(found.getContent().stream().map(PostDto::new).toList(), (int) found.getTotalElements());
    }
}
