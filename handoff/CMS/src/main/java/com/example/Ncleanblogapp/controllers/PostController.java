package com.example.Ncleanblogapp.controllers;

import java.security.Principal;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import org.springframework.beans.propertyeditors.CustomCollectionEditor;
import org.springframework.beans.propertyeditors.StringTrimmerEditor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.example.Ncleanblogapp.errors.UnauthorizedException;
import com.example.Ncleanblogapp.models.Account;
import com.example.Ncleanblogapp.dto.PostDto;
import com.example.Ncleanblogapp.models.Post;
import com.example.Ncleanblogapp.services.AccountService;
import com.example.Ncleanblogapp.services.FileService;
import com.example.Ncleanblogapp.services.FormRejected;
import com.example.Ncleanblogapp.services.NcleanAdditionalPagesService;
import com.example.Ncleanblogapp.services.PageLook;
import com.example.Ncleanblogapp.services.PostService;
import com.example.Ncleanblogapp.services.ServicePages;
import com.example.Ncleanblogapp.services.SitePhotos;
import com.example.Ncleanblogapp.services.ThumbnailService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Wpisy: strona wpisu na blogu i formularz w panelu. */
@Controller
@RequiredArgsConstructor
public class PostController {
    private final PostService postService;
    private final AccountService accountService;
    private final FileService fileService;
    private final ThumbnailService thumbnails;
    private final NcleanAdditionalPagesService pages;

    @GetMapping("/blog/{htmlUrl}")
    public String getPostByHtmlUrl(@PathVariable String htmlUrl, Model model, Principal user) {
        Post post = found(postService.getByHtmlUrl(htmlUrl));
        var topic = ServicePages.related(post);
        var service = pages.published(topic);
        // Cennik aut nie dotyczy kabin ciężarówek.
        var servicePage = service == null || htmlUrl.contains("ciężarow") ? null : pages.getAdditionalPageByDocumentUrl(service.slug());
        model.addAttribute("structuredData", ServicePages.post(post)).addAttribute("service", service)
            .addAttribute("prices", servicePage == null ? List.of() : ServicePages.prices(pages.body(servicePage)))
            // Najpierw wpisy o tej samej usłudze, potem najnowsze.
            .addAttribute("morePosts", postService.getAll().stream().filter(other -> !other.getId().equals(post.getId()))
                .sorted(Comparator.comparing((Post other) -> ServicePages.related(other) != topic)
                    .thenComparing(Post::getId, Comparator.reverseOrder())).limit(3).toList());
        return show(post, service == null ? null : service.key(), model, user);
    }

    /** Podgląd wpisu z panelu. */
    @GetMapping("/posts/{id}")
    @PreAuthorize("isAuthenticated()")
    public String getPost(@PathVariable Long id, Model model, Principal user) {
        return show(found(postService.getById(id)), null, model, user);
    }

    private String show(Post post, String service, Model model, Principal user) {
        model.addAttribute("post", post).addAttribute("loggedUser", user)
            .addAttribute("postBody", PageLook.article(thumbnails.sized(post.getBody()), service))
            .addAttribute("coverSize", thumbnails.size(post.getImageFilePath()))
            .addAttribute("coverSizes", SitePhotos.sizes(post.getImageFilePath()))
            .addAttribute("postDate", new PostDto(post).getFormattedCreatedAt())
            .addAttribute("gallery", post.getImages() == null ? List.of() : post.getImages().stream().filter(fileService::has).toList());
        return "blog-post";
    }

    private static Post found(Optional<Post> post) {
        return post.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    // Numer, adres, autor i data wpisu nigdy nie pochodzą z formularza.
    @InitBinder("post")
    void onlyFormFields(WebDataBinder binder) {
        binder.setAllowedFields("title", "body", "htmlTitle", "htmlDescription", "imageAlt", "postTag");
        binder.registerCustomEditor(String.class, new StringTrimmerEditor(true));
    }

    // Dawna nazwa pliku z przecinkiem to nadal jeden plik, a nie dwa.
    @InitBinder("removePhotos")
    void keepCommas(WebDataBinder binder) {
        binder.registerCustomEditor(List.class, new CustomCollectionEditor(List.class));
    }

    @GetMapping("/posts/new")
    @PreAuthorize("isAuthenticated()")
    public String createNewPost(Model model) {
        model.addAttribute("post", new Post());
        return form(model, null, null);
    }

    @PostMapping("/posts/new")
    @PreAuthorize("isAuthenticated()")
    public String createNewPost(@Valid @ModelAttribute("post") Post post, BindingResult result,
            @RequestParam(value = "file", required = false) MultipartFile file,
            @RequestParam(value = "galleryFiles", required = false) MultipartFile[] galleryFiles,
            Model model, HttpServletRequest request, RedirectAttributes redirect) {
        try {
            FormRejected.whenInvalid(result);
            Account author = accountService.findByEmail(request.getUserPrincipal().getName()).orElseThrow(UnauthorizedException::new);
            Post saved = postService.create(post, file, galleryFiles, author);
            redirect.addFlashAttribute("success", "Wpis opublikowany.");
            return "redirect:/posts/" + saved.getId();
        } catch (FormRejected rejected) {
            return form(model, null, rejected.getMessage());
        }
    }

    @GetMapping("/posts/{id}/edit")
    @PreAuthorize("isAuthenticated()")
    public String getPostForEdit(@PathVariable Long id, Model model, HttpServletRequest request) {
        Post current = postService.own(id, request.getUserPrincipal());
        model.addAttribute("post", current);
        return form(model, current, null);
    }

    @PostMapping("/posts/{id}")
    @PreAuthorize("isAuthenticated()")
    public String updatePost(@PathVariable Long id, @Valid @ModelAttribute("post") Post post, BindingResult result,
            @RequestParam(value = "file", required = false) MultipartFile file,
            @RequestParam(value = "galleryFiles", required = false) MultipartFile[] galleryFiles,
            @RequestParam(value = "removePhotos", required = false) List<String> removePhotos,
            Model model, HttpServletRequest request, RedirectAttributes redirect) {
        try {
            FormRejected.whenInvalid(result);
            postService.update(id, post, file, galleryFiles, removePhotos, request.getUserPrincipal());
            redirect.addFlashAttribute("success", "Zmiany zapisane.");
            return "redirect:/posts/" + id;
        } catch (FormRejected rejected) {
            // Wpis czytamy dopiero teraz, bo nieudany zapis zmienia go w pamięci, a nie w bazie.
            return form(model, postService.own(id, request.getUserPrincipal()), rejected.getMessage());
        }
    }

    /** Ten sam formularz dla nowego i zmienianego wpisu. Po błędzie wpisany tekst zostaje na ekranie. */
    private static String form(Model model, Post current, String error) {
        model.addAttribute("current", current);
        model.addAttribute("error", error);
        return "post_form";
    }

    @PostMapping("/posts/{id}/delete")
    @PreAuthorize("isAuthenticated()")
    public String deletePost(@PathVariable Long id, HttpServletRequest request, RedirectAttributes redirect) {
        postService.delete(id, request.getUserPrincipal());
        redirect.addFlashAttribute("success", "Wpis usunięty.");
        return "redirect:/panel-blog";
    }
}
