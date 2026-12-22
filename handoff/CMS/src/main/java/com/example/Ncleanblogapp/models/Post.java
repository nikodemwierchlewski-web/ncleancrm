package com.example.Ncleanblogapp.models;

import lombok.*;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

// Lombock adnotations
@Entity
@Getter
@Setter
@NoArgsConstructor
@ToString
@Builder
@AllArgsConstructor
@Table(name="post")
public class Post {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotEmpty(message = "{Empty.Post.Title}")
    // @Pattern(regexp = "^[a-zA-Z0-9 ]+$", message = "{Input.Contain.AlfaNumeric}")
    @Size(min = 1, max = 255, message = "{Size.Post.Title}")
    private String title;
    // text do 65325 znaków
    // @Column(columnDefinition = "TEXT")
    @NotEmpty(message = "{Empty.Post.Body}")
    @Size(min = 5, message = "{Size.Post.Body}")
    @Column(columnDefinition = "TEXT")
    private String body;


    // @DateTimeFormat(pattern = "dd-MM-yyyy")
    // @NotEmpty(message = "{Empty.Post.CreatedAt}")
    private LocalDateTime createdAt;
    // @NotEmpty(message = "{Empty.Post.UpdatedAt}")
    private LocalDateTime updatedAt;
    // Dodajemy w modelu Image
    // @NotBlank(message = "{Empty.Post.BackgroundImage}")
    String imageFilePath;
    // Dodajemy do modelu wiele images;
    private List<String> images;
    @Size(min = 1, max = 255, message = "{Size.Post.Html.Tag}")
    private String htmlUrl;
    @Size(min = 1, max = 255, message = "{Size.Post.Html.Tag}")
    private String htmlTitle;
    @Size(min = 1, max = 255, message = "{Size.Post.Html.Tag}")
    private String htmlDescription;
    @Size(min = 1, max = 255, message = "{Size.Post.Html.Tag}")
    private String imageAlt;
    @Size(min = 1, max = 255, message = "{Size.Post.Html.Tag}")
    private String postTag;

    private boolean published = true;

    // creating relationship to account
    // Joining tables post and account with account id and id of post.

    // @NotNull
    @ManyToOne
    @JoinColumn(name = "account_id", referencedColumnName = "id", nullable = false)
    private Account account;

    @Override
    public String toString() {
        return "Post{" +
                ", id='" + id + "'" +
                ", title='" + title + "'" +
                ", body='" + body + "'" +
                ", created At='" + createdAt.format(DateTimeFormatter.ofPattern("dd-MM-yyyy")) + "'" +
                ", updated At='" + updatedAt.format(DateTimeFormatter.ofPattern("dd-MM-yyyy")) + "'" +
                ", account_id='" + account.getId() + "'" +
                "}";

    }
}

