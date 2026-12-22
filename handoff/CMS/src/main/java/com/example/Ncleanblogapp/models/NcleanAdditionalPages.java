package com.example.Ncleanblogapp.models;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.validation.constraints.NotEmpty;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class NcleanAdditionalPages {
    

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotEmpty(message = "{Empty.AdditionalPage.documentTitle}")
    private String documentTitle;

    @NotEmpty(message = "{Empty.AdditionalPage.documentDescription}")
    private String documentDescription;

    @NotEmpty(message = "{Empty.AdditionalPage.documentKeywords}")
    private String documentKeywords;

    @Column(unique = true, nullable = false)
    private String documentUrl;

    private String pageTitle;
    private String pageMobileImage;
    private String pageDesktopImage;
    private String pageImageAlt;
    @Column(columnDefinition = "TEXT")
    private String pageBody;
    private String pageButtonText;
    private String pageButtonNumber;
    private String pageTags;

    private boolean showLinkInFooter;

    // Czy robić powiązanie z account??
}
