package com.example.Ncleanblogapp.controllers;


import java.io.IOException;
import java.security.Principal;
import java.util.*;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;

import com.example.Ncleanblogapp.errors.NotFoundException;
import com.example.Ncleanblogapp.errors.UnauthorizedException;
import com.example.Ncleanblogapp.models.Account;
import com.example.Ncleanblogapp.models.Post;
import com.example.Ncleanblogapp.services.AccountService;
import com.example.Ncleanblogapp.services.FileService;
import com.example.Ncleanblogapp.services.PostService;
import com.example.Ncleanblogapp.services.ServicePages;

import org.springframework.web.bind.annotation.PostMapping;


// Controller for showing declared post by the user in the web browser!
@Controller
@RequiredArgsConstructor
@Slf4j
public class PostController {

    @Autowired
    private PostService postService;

    @Autowired
    private AccountService accountService;

    @Autowired
    private FileService fileService;

    @Autowired
    private com.example.Ncleanblogapp.services.NcleanAdditionalPagesService pages;
 // Show the template post for individual one post!
    @GetMapping("/blog/{htmlUrl}")
    public String getPostByHtmlUrl(@PathVariable String htmlUrl, Model model, HttpServletRequest request) {
        Optional<Post> optionalPost = postService.getByHtmlUrl(htmlUrl);     
        Principal principal = request.getUserPrincipal();
        if (optionalPost.isPresent()) {
            Post post = optionalPost.get();
        //    System.out.println(post.getAccount().getEmail());
            model.addAttribute("post", post);
            model.addAttribute("structuredData", ServicePages.post(post));
            var service = ServicePages.related(post);
            // Cennik aut nie dotyczy kabin ciężarówek.
            var servicePage = service == null || htmlUrl.contains("ciężarow") ? null : pages.getAdditionalPageByDocumentUrl(service.slug());
            model.addAttribute("service", service);
            model.addAttribute("prices", servicePage == null ? List.of() : ServicePages.prices(servicePage.getPageBody()));
            // Najpierw wpisy o tej samej usłudze, potem najnowsze.
            model.addAttribute("morePosts", postService.getAll().stream().filter(other -> !other.getId().equals(post.getId()))
                .sorted(java.util.Comparator.comparing((Post other) -> ServicePages.related(other) != service)
                    .thenComparing(Post::getId, java.util.Comparator.reverseOrder())).limit(3).toList());
            model.addAttribute("loggedUser", principal);
            model.addAttribute("postBody", ServicePages.postBody(post.getBody()));
            model.addAttribute("gallery", post.getImages() == null ? List.of() : post.getImages().stream().filter(fileService::has).toList());
            return "blog-post";
        } else {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND);
        }
    }

   // Show the template post for individual one post!
    @GetMapping("/posts/{id}")
    @PreAuthorize("isAuthenticated()")
    public String getPost(@PathVariable Long id, Model model, HttpServletRequest request) {
        Optional<Post> optionalPost = postService.getById(id);
        Principal principal = request.getUserPrincipal();
        if (optionalPost.isPresent()) {
            Post post = optionalPost.get();
          //  System.out.println(post.getAccount().getEmail());
            model.addAttribute("post", post);
            model.addAttribute("loggedUser", principal);
            model.addAttribute("postBody", ServicePages.postBody(post.getBody()));
            model.addAttribute("gallery", post.getImages() == null ? List.of() : post.getImages().stream().filter(fileService::has).toList());
            return "blog-post";
        } else {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND);
        }
    }

        // Stary post update bez serwis!

    @PostMapping("/posts/{id}")
    @PreAuthorize("isAuthenticated()")
    public String updatePost(@PathVariable Long id, @Valid Post post, BindingResult result,
            @RequestParam("file") MultipartFile file,@RequestParam("galleryFiles") MultipartFile[] galleryFiles, Model model, HttpServletRequest request) throws IOException {
        Optional<Post> optionalPost = postService.getById(id);
        Principal loggedUser = request.getUserPrincipal();
        if (result.hasErrors()) {
            model.addAttribute("loggedUser", loggedUser);
            return "post_edit";
        }
        if (optionalPost.isPresent()) {
            Post existingPost = optionalPost.get();
            if (existingPost.getAccount().getEmail().equals(loggedUser.getName())) {
            //    System.out.println("Im owner of this post");
                existingPost.setTitle(post.getTitle());
                existingPost.setBody(post.getBody());
                List<String> messages = new ArrayList<>();
                List<String> oldMessages = new ArrayList<>(existingPost.getImages());
                 if(!file.getOriginalFilename().equals(existingPost.getImageFilePath()) && !file.isEmpty()){
                        fileService.deleteFiles(existingPost.getImageFilePath());
                try {
                    fileService.save(file);
                   
                    existingPost.setImageFilePath(file.getOriginalFilename());
                    // fileService.deleteFiles(existingPost.getImageFilePath());
                } catch (Exception e) {
                    log.error("Error processing file: {}", file.getOriginalFilename());
                }
                }

                // try {
                //     fileService.save(file);
                   
                //     existingPost.setImageFilePath(file.getOriginalFilename());
                //     // fileService.deleteFiles(existingPost.getImageFilePath());
                // } catch (Exception e) {
                //     log.error("Error processing file: {}", file.getOriginalFilename());
                // }
                

            //     if(!Arrays.asList(galleryFiles).equals(oldMessages) && galleryFiles.length != 0){
            //         existingPost.getImages().stream().forEach(oldFile -> {
            //             try {
            //                 fileService.deleteFiles(oldFile);

            //             } catch (IOException e) {
                           
            //                 e.printStackTrace();
            //             }
            //         });
            //     Arrays.asList(galleryFiles).stream().forEach(galleryFile -> {
            //     try {
            //         fileService.save(galleryFile);
            //         messages.add(galleryFile.getOriginalFilename());
            //     } catch (Exception e) {
            //         // messages.add(galleryFile.getOriginalFilename() + " <Failed> - " +
            //         //         e.getMessage());
            //         System.out.println(e.getMessage());
            //     }
            // });
            // }
                
            // existingPost.setImages(messages);
            ArrayList<String> filesToDelete = new ArrayList<>();

            // boolean isEmptyFiles = Arrays.asList(galleryFiles).stream().allMatch(abc -> abc.isEmpty());
            System.out.println(Arrays.asList(galleryFiles).size());
            // if(Arrays.asList(galleryFiles).size() > 1){
            //     for(int i = 0; i < oldMessages.size(); i++){
            //         String oldFile = oldMessages.get(i);
            //         if(i < Arrays.asList(galleryFiles).size()){
            //             String newFile = Arrays.asList(galleryFiles).get(i).getOriginalFilename();
            //             if(!oldFile.equals(newFile)){
            //                 if(!oldMessages.contains(oldFile)){
            //                     filesToDelete.add(oldFile);
            //                 }
            //                 oldMessages.set(i, newFile);

            //             }

            //         } else {
            //             filesToDelete.add(oldFile);
            //         }
            //     }
            //     if(Arrays.asList(galleryFiles).size() < oldMessages.size()){
            //         oldMessages.subList(Arrays.asList(galleryFiles).size(), oldMessages.size()).clear();
            //     }

            //     // Arrays.asList(filesToDelete).forEach(fileToDelete -> {
            //     //     try{
            //     //         fileService.deleteFiles(fileToDelete);
            //     //     } catch(IOException e){
            //     //         e.printStackTrace();
            //     //     }
            //     // });
            //     for (String fileToDelete : filesToDelete) {
            //         try {
            //             fileService.deleteFiles(fileToDelete);
            //         } catch (IOException e) {
            //             e.printStackTrace();
            //         }
            //     }
            //     Arrays.asList(galleryFiles).stream().forEach(galleryFile -> {
            //         try{
            //             fileService.save(galleryFile);
            //             messages.add(galleryFile.getOriginalFilename());
            //         } catch (Exception e){
            //             System.out.println(e.getMessage());
            //         }
            //     });
            //     existingPost.setImages(messages);
            // }
            // Sprawdź, czy istnieją jakieś nowe pliki do porównania
    if (galleryFiles.length > 1) {
        for (int i = 0; i < oldMessages.size(); i++) {
        String oldFile = oldMessages.get(i);
        
        // Jeśli index jest w granicach galleryFiles
        if (i < galleryFiles.length) {
            String newFile = galleryFiles[i].getOriginalFilename();
            
            // Jeśli stare i nowe pliki różnią się
            if (!oldFile.equals(newFile)) {
                if (!Arrays.asList(galleryFiles).stream()
                            .map(MultipartFile::getOriginalFilename)
                            .collect(Collectors.toList())
                            .contains(oldFile)) {
                    filesToDelete.add(oldFile);
                }
                oldMessages.set(i, newFile);
            }
        } else {
            // Jeśli nie ma odpowiadającego nowego pliku, stary plik zostaje do usunięcia
            filesToDelete.add(oldFile);
        }
    }
    
    // Usuń nadmiarowe stare pliki
    if (galleryFiles.length < oldMessages.size()) {
        oldMessages.subList(galleryFiles.length, oldMessages.size()).clear();
    }
    
    // Usuń pliki
    for (String fileToDelete : filesToDelete) {
        try {
            fileService.deleteFiles(fileToDelete);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    // Zapisz nowe pliki
    for (MultipartFile galleryFile : galleryFiles) {
        try {
            fileService.save(galleryFile);
            messages.add(galleryFile.getOriginalFilename());
        } catch (Exception e) {
            System.out.println(e.getMessage());
        }
    }

    existingPost.setImages(messages);
}
            Arrays.asList(galleryFiles).stream().forEach(fid -> {System.out.println(fid.isEmpty());});
            System.out.println(messages);
            System.out.println(filesToDelete);
            System.out.println(oldMessages);
                postService.save(existingPost);
            } else {
                return "unauthorized";
            }
        }
        return "redirect:/posts/" + post.getId();
    }
    // Nowy post update z serwisem!
    @PostMapping("/posts1/{id}")
    @PreAuthorize("isAuthenticated()")
    public String postWithServiceUpdate(@PathVariable Long id, @Valid Post post, BindingResult result,
            @RequestParam("file") MultipartFile file, Model model, HttpServletRequest request) {
        Principal loggedUser = request.getUserPrincipal();
        if(result.hasErrors()){
            model.addAttribute("loggedUser", loggedUser);
            return "post_edit";
        }
        
        try{
            fileService.save(file);
            post.setImageFilePath(file.getOriginalFilename());
            postService.updatePost(id, post, loggedUser);
             return "redirect:/posts/" + post.getId();
        } catch(UnauthorizedException e){
            return "unauthorized";
        } catch (NotFoundException e){
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND);
        }
    }
    

    @GetMapping("/posts/{id}/edit")
    @PreAuthorize("isAuthenticated()")
    public String getPostForEdit(@PathVariable Long id, Model model, HttpServletRequest request) {

        // find post by id
        Optional<Post> optionalPost = postService.getById(id);
        Principal loggedUser = request.getUserPrincipal();
        // if post exist put it in model
        if (optionalPost.isPresent()) {
            Post post = optionalPost.get();
            if (post.getAccount().getEmail().equals(loggedUser.getName())) {
                model.addAttribute("post", post);
                model.addAttribute("loggedUser", loggedUser);
                return "post_edit";
            } else {
                return "unauthorized";
            }

        } else {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND);
        }
    }

    @PostMapping("/posts/{id}/delete")
    @PreAuthorize("isAuthenticated()")
    public String deletePost(@PathVariable Long id, HttpServletRequest request) throws IOException {
        Principal loggedUser = request.getUserPrincipal();
        if(loggedUser == null) {
            throw new RuntimeException("Operacja jest możliwa tylko dla zalogowanego użytkownika!");
        }
        try{
            postService.delete(id, loggedUser);
            return "redirect:/";
        } catch (UnauthorizedException e){
            return "unauthorized";
        } catch (NotFoundException e){
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND);
        }
    }

    @GetMapping("/posts/new")
    @PreAuthorize("isAuthenticated()")
    public String createNewPost(HttpServletRequest request, Model model) {
        Principal principal = request.getUserPrincipal();
        Post post = new Post();
        model.addAttribute("post", post);
        model.addAttribute("loggedUser", principal);
        return "post_new";

    }


    // EXPERIMENT
    // Handle POST REquest from template post_new.html
    @PostMapping("/posts/new")
    @PreAuthorize("isAuthenticated()")
    public String createNewPost(@Valid @ModelAttribute Post post, BindingResult result,
            @RequestParam("file") MultipartFile file,
            Principal principal, @RequestParam("galleryFiles") MultipartFile[] galleryFiles, HttpServletRequest request,
            Model model) {
        Principal loggedUser = request.getUserPrincipal();

        if (result.hasFieldErrors()) {
            System.out.println("MAM PRZEJEBANE");
            log.error("result error: {}", result.getAllErrors());
            model.addAttribute("loggedUser", loggedUser);
            return "post_new";
        }
        try {
            String authUsername = "anonymousUser";
            // NEW
            List<String> messages = new ArrayList<>();

            //
            if (principal != null) {
                authUsername = principal.getName();
            }

            Account account = accountService.findByEmail(authUsername)
                    .orElseThrow(() -> new IllegalArgumentException("Account not found"));

            fileService.save(file);
            post.setImageFilePath(file.getOriginalFilename());
  
                
            
            Arrays.asList(galleryFiles).stream().forEach(galleryFile -> {
                try {
                    fileService.save(galleryFile);
                    messages.add(galleryFile.getOriginalFilename());
                } catch (Exception e) {
                    // messages.add(galleryFile.getOriginalFilename() + " <Failed> - " +
                    //         e.getMessage());
                    System.out.println(e.getMessage());
                }
            });
            post.setImages(messages);
  
            System.out.println(messages);
            String beforeUncoding = post.getHtmlTitle();
            // remove whitespace in beforeUncoding and replace that with -
            String afterUncoding = beforeUncoding.replaceAll("\\s+", "-").toLowerCase();
            post.setHtmlUrl(afterUncoding);
            post.setAccount(account);
            postService.save(post);

        } catch (Exception e) {
            log.error("Error processing file: {}", file.getOriginalFilename());
            log.error("ERROR PROCESS", e.getStackTrace());
        }
        return "redirect:/";
    }


}


