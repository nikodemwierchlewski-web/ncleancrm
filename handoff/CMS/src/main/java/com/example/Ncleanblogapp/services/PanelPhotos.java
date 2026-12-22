package com.example.Ncleanblogapp.services;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;
import lombok.RequiredArgsConstructor;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.util.UriUtils;

/** Zdjęcia wpisów, usług i podstron. Pliki zmieniają się dopiero razem z bazą. */
@Service
@RequiredArgsConstructor
public class PanelPhotos {
    private static final String FOLDER = "/uploads/";
    // To samo zdjęcie bywa we wpisie, w galerii usługi i w treści podstrony.
    private static final String USED = """
        WITH photo(name, link) AS (VALUES (?::text, ?::text))
        SELECT EXISTS (SELECT 1 FROM photo, post WHERE name = image_file_path OR name = ANY (images::text[])
                       OR position(name IN body) > 0 OR position(link IN body) > 0)
            OR EXISTS (SELECT 1 FROM photo, offer WHERE '/uploads/' || name IN (front_image_mobile, front_image_desktop))
            OR EXISTS (SELECT 1 FROM photo, offer_img_rel WHERE '/uploads/' || name = img_rel)
            OR EXISTS (SELECT 1 FROM photo, nclean_additional_pages WHERE '/uploads/' || name IN (page_mobile_image, page_desktop_image)
                       OR position(name IN page_body) > 0 OR position(link IN page_body) > 0)
            OR EXISTS (SELECT 1 FROM photo, nclean_home_most_choosed WHERE position(name IN section_body) > 0 OR position(link IN section_body) > 0)
            OR EXISTS (SELECT 1 FROM photo, account WHERE position(name IN account_bio) > 0 OR position(link IN account_bio) > 0)
        """;

    private final FileService files;
    private final JdbcTemplate db;

    /** Zapisuje nowe zdjęcie i zwraca jego nazwę. Gdy reszta formularza się nie zapisze, plik znika. */
    public String add(MultipartFile file) {
        String name = files.savePhoto(file);
        afterTransaction(saved -> {
            if (!saved) delete(name);
        });
        return name;
    }

    /** Jak {@link #add}, ale zwraca adres z katalogiem, w takiej postaci trzymają go usługi. */
    public String addPath(MultipartFile file) {
        return FOLDER + add(file);
    }

    /** Zdjęcie zdjęte ze strony. Plik znika po zapisaniu zmian, chyba że pokazuje go jeszcze inne miejsce. */
    public void release(String path) {
        if (path == null || path.isBlank()) return;
        String name = path.startsWith(FOLDER) ? path.substring(FOLDER.length()) : path;
        afterTransaction(saved -> {
            if (saved && !used(name)) delete(name);
        });
    }

    private boolean used(String name) {
        return Boolean.TRUE.equals(db.queryForObject(USED, Boolean.class, name, UriUtils.encodePath(name, StandardCharsets.UTF_8)));
    }

    private void delete(String name) {
        try {
            files.delete(name);
        } catch (IOException | RuntimeException failure) {
            LoggerFactory.getLogger(PanelPhotos.class).warn("Nie usunięto pliku {}: {}", name, failure.toString());
        }
    }

    private static void afterTransaction(Consumer<Boolean> work) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            work.accept(true);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCompletion(int status) {
                work.accept(status == STATUS_COMMITTED);
            }
        });
    }
}
