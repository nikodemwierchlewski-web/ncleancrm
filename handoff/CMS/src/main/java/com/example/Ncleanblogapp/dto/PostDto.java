package com.example.Ncleanblogapp.dto;
import java.time.format.DateTimeFormatter;
import java.util.List;

import org.jsoup.Jsoup;

import com.example.Ncleanblogapp.models.Post;
import com.example.Ncleanblogapp.services.SitePhotos;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import lombok.*;

@Entity
@Getter
@Setter
@NoArgsConstructor
@ToString
@AllArgsConstructor
public class PostDto {
    @Id
    private Long id;
    private String title;
    private String body;
    private String formattedCreatedAt;
    private String formattedUpdatedAt;
    private String imageFilePath;
    private String htmlUrl;
    private List<String> images;
    @jakarta.persistence.Transient
    private String imageAlt;
    @jakarta.persistence.Transient
    private String summary;
    
    public PostDto(Post post) {
        this.id = post.getId();
        this.title = post.getTitle();
        // this.body = post.getBody().substring(0, 200);
        // this.body = Jsoup.parse(post.getBody()).text().substring(0,200);
        String plainText = Jsoup.parse(post.getBody()).text();
        this.body = plainText.length() > 200 ? plainText.substring(0, 200) : plainText;
        this.htmlUrl = post.getHtmlUrl();
        this.formattedCreatedAt = post.getCreatedAt().format(DateTimeFormatter.ofPattern("d MMMM yyyy", java.util.Locale.forLanguageTag("pl")));
        this.formattedUpdatedAt = post.getUpdatedAt().format(DateTimeFormatter.ofPattern("dd-MM-yyyy"));
        this.imageFilePath = post.getImageFilePath();
        this.images = post.getImages();
        this.imageAlt = post.getImageAlt();
        String description = post.getHtmlDescription();
        this.summary = description == null || description.isBlank() ? this.body : description;
    }

    /** Rozmiary zdjęcia do atrybutu srcset. */
    public String getImageSizes() {
        return SitePhotos.sizes(imageFilePath);
    }
}

