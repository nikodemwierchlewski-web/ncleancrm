package com.example.Ncleanblogapp.services;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.util.FileSystemUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.net.MalformedURLException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

@Service
@RequiredArgsConstructor
public class FileService {
    private final Path root = Paths.get("./uploads");

    private Path local(String name) {
        if (name == null || name.isBlank() || name.contains("/") || name.contains("\\")
                || name.equals(".") || name.equals("..") || name.contains(":")
                || Files.isSymbolicLink(root.resolve(name))) {
            throw new IllegalArgumentException("Niepoprawna nazwa pliku.");
        }
        return root.resolve(name);
    }

    private void store(MultipartFile file, String name) throws IOException {
        if (!name.toLowerCase(java.util.Locale.ROOT).matches(".+\\.(png|jpe?g|gif|webp|avif)"))
            throw new IllegalArgumentException("Wybierz obraz PNG, JPEG, GIF, WebP lub AVIF.");
        try (var stream = file.getInputStream()) {
            Files.copy(stream, local(name));
        }
    }

    public void init() {
        try {
            Files.createDirectories(root);
        } catch (IOException ex) {
            throw new RuntimeException("Could not initialize root folder",ex);
        }
    }

    public void save(MultipartFile file) {
        try {
            store(file, file.getOriginalFilename());
        } catch (Exception ex) {
            throw new RuntimeException(ex.getMessage());
        }
    }

    /** Czy zdjęcie jest na dysku. */
    public boolean has(String filename) {
        try {
            return Files.isRegularFile(local(filename));
        } catch (IllegalArgumentException badName) {
            return false;
        }
    }

    public Resource load(String filename) {
        if (filename == null)
            return null;
        try {
            Path file = local(filename);
            Resource resource = new UrlResource(file.toUri());

            if (Files.isRegularFile(file) && resource.isReadable()) {
                return resource;
            } else {
                throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND);
            }
        } catch (MalformedURLException mex) {
            throw new RuntimeException("Error: " + mex.getMessage());
        }
    }

    // Potrzebujemy zapisu multiple oraz odczytu

    public void deleteAll() {
        FileSystemUtils.deleteRecursively(root.toFile());
    }

    public void deleteFiles(String fileName) throws IOException{
        if (fileName != null && !fileName.isBlank()) {
            Path file = local(fileName.startsWith("/uploads/") ? fileName.substring(9) : fileName);
            if (Files.isRegularFile(file)) Files.deleteIfExists(file);
        }
    }

    public Stream<Path> loadAll() {
        try {
            return Files.walk(this.root, 1).filter(path -> !path.equals(this.root)).map(this.root::relativize);
        } catch (IOException e) {
            throw new RuntimeException("Could not load the files!");
        }
    }

    public String saveSingle(MultipartFile file){
        if(file.isEmpty()) return null;
        try{
            String originalFileName = file.getOriginalFilename();
            int dotIndex = originalFileName.lastIndexOf(".");
            String baseName = (dotIndex == -1) ? originalFileName : originalFileName.substring(0, dotIndex);
            String extension = (dotIndex == -1) ? "" : originalFileName.substring(dotIndex);
            String shortId = UUID.randomUUID().toString().substring(0, 8);
            String fileName = baseName + "_" + shortId + extension;
            store(file, fileName);
            return "/uploads/" + fileName; // Zwracamy ścieżkę do pliku
        } catch (Exception ex) {
            throw new RuntimeException("Błąd przy zapisie pliku: " + ex.getMessage());
        }
    }

    // MultipleSave
    public List<String> saveMultiple(MultipartFile[] files) {
        List<String> fileNames = new ArrayList<>();
        for(MultipartFile file : files) {
            if(!file.isEmpty()) {
                String originalFileName = file.getOriginalFilename();
                int dotIndex = originalFileName.lastIndexOf(".");
                String baseName = (dotIndex == -1) ? originalFileName : originalFileName.substring(0, dotIndex);
                String extension = (dotIndex == -1) ? "" : originalFileName.substring(dotIndex);
                String shortId = UUID.randomUUID().toString().substring(0, 8);
                String fileName = baseName + "_" + shortId + extension;
                try {
                    store(file, fileName);
                    fileNames.add("/uploads/" + fileName); // Ściezka którą zapiszemy w imgRel
                } catch (Exception ex) {
                    throw new RuntimeException("Błąd przy zapisie pliku " + file.getOriginalFilename());
                }
            }
        }
        return fileNames;
    }
}
