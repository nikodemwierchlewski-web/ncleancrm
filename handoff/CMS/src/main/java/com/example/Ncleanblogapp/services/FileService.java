package com.example.Ncleanblogapp.services;

import java.io.IOException;
import java.net.MalformedURLException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.UUID;
import java.util.concurrent.Semaphore;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Service
public class FileService {
    private final Path root;
    // Najwyżej dwa zdjęcia przerabiane naraz, żeby duża galeria nie zajęła całej pamięci.
    private final Semaphore work = new Semaphore(2);

    public FileService() {
        this(Path.of("./uploads"));
    }

    FileService(Path root) {
        this.root = root;
    }

    private Path local(String name) {
        if (name == null || name.isBlank() || name.contains("/") || name.contains("\\")
                || name.equals(".") || name.equals("..") || name.contains(":")
                || Files.isSymbolicLink(root.resolve(name))) {
            throw new IllegalArgumentException("Niepoprawna nazwa pliku.");
        }
        return root.resolve(name);
    }

    public void init() {
        try {
            Files.createDirectories(root);
        } catch (IOException ex) {
            throw new RuntimeException("Could not initialize root folder", ex);
        }
    }

    /** Zapisuje zdjęcie pod nową, wolną nazwą i zwraca tę nazwę. */
    public String savePhoto(MultipartFile file) {
        String original = file.getOriginalFilename();
        String extension = PanelPhoto.extension(original);
        String label = Slug.of(original.substring(original.lastIndexOf('/') + 1, original.lastIndexOf('.')), 80);
        String name = (label.isEmpty() ? "zdjecie" : label) + "_" + UUID.randomUUID().toString().substring(0, 8) + "." + extension;
        work.acquireUninterruptibly();
        try {
            Files.write(local(name), PanelPhoto.prepare(file.getBytes(), extension), StandardOpenOption.CREATE_NEW);
            return name;
        } catch (IOException failure) {
            LoggerFactory.getLogger(FileService.class).error("Nie zapisano zdjęcia: {}", failure.toString());
            throw new FormRejected("Nie udało się zapisać zdjęcia. Spróbuj ponownie.");
        } finally {
            work.release();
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
        if (filename == null) return null;
        try {
            Path file = local(filename);
            Resource resource = new UrlResource(file.toUri());
            if (Files.isRegularFile(file) && resource.isReadable()) return resource;
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        } catch (MalformedURLException | IllegalArgumentException badName) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
    }

    public void delete(String fileName) throws IOException {
        Path file = local(fileName);
        if (Files.isRegularFile(file)) Files.deleteIfExists(file);
    }
}
