package com.example.Ncleanblogapp.controllers;

import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.MediaTypeFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.example.Ncleanblogapp.services.FileService;
import com.example.Ncleanblogapp.services.ThumbnailService;

import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
public class ImageController {
    private final FileService fileService;
    private final ThumbnailService thumbnails;

    @GetMapping("/images/{id}")
    public ResponseEntity<Resource> getImage(@PathVariable("id") String imageUri) {
        return image(fileService.load(imageUri), typeOf(imageUri));
    }

    @GetMapping("/uploads/mini/{width:\\d{1,4}}/{name}")
    public ResponseEntity<Resource> mini(@PathVariable int width, @PathVariable String name) throws IOException {
        if (!ThumbnailService.WIDTHS.contains(width)) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        Path small;
        try {
            small = thumbnails.get(name, width);
        } catch (IllegalArgumentException badName) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        Resource image = small != null ? new FileSystemResource(small) : fileService.load(name);
        return image(image, small != null ? MediaType.IMAGE_JPEG : typeOf(name));
    }

    private static MediaType typeOf(String name) {
        // Spring nie zna AVIF, a panel pozwala go wgrać.
        if (name.toLowerCase(java.util.Locale.ROOT).endsWith(".avif")) return MediaType.valueOf("image/avif");
        return MediaTypeFactory.getMediaType(name).filter(type -> "image".equals(type.getType()))
            .orElse(MediaType.APPLICATION_OCTET_STREAM);
    }

    private static ResponseEntity<Resource> image(Resource image, MediaType type) {
        return ResponseEntity.ok().contentType(type)
            .cacheControl(CacheControl.maxAge(30, TimeUnit.DAYS).cachePublic()).body(image);
    }
}
