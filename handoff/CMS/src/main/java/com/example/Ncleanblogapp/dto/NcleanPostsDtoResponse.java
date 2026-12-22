package com.example.Ncleanblogapp.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;
import java.util.List;


@Getter
@Setter
@NoArgsConstructor
@ToString
@AllArgsConstructor
public class NcleanPostsDtoResponse {
    private List<PostDto> postsDto;
    private int totalCountOfPost;
}
