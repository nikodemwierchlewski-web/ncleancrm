package com.example.Ncleanblogapp.services;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Set;
import java.util.concurrent.Semaphore;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;

import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import net.coobird.thumbnailator.Thumbnails;

/** Miniatury zdjęć z uploads. Powstają przy pierwszym użyciu w katalogu tymczasowym, oryginały się nie zmieniają. */
@Service
public class ThumbnailService {
    public static final Set<Integer> WIDTHS = Set.of(320, 800);
    private static final long MAX_PIXELS = 50_000_000;

    private final FileService files;
    // Najwyżej dwa zdjęcia naraz, żeby otwarcie dużej galerii nie zajęło całej pamięci.
    private final Semaphore work = new Semaphore(2);
    private Path cache;

    public ThumbnailService(FileService files) {
        this.files = files;
    }

    /** Miniatura JPEG albo null, gdy trzeba podać oryginał. Brak zdjęcia zgłasza FileService jako 404. */
    public Path get(String name, int width) throws IOException {
        Path source = files.load(name).getFile().toPath();
        Path target = cache().resolve(width + "-" + Files.getLastModifiedTime(source).toMillis() + "-" + name + ".jpg");
        if (Files.isRegularFile(target)) return ready(target);
        work.acquireUninterruptibly();
        try {
            if (Files.isRegularFile(target)) return ready(target);
            if (!fits(source, width)) return null;
            BufferedImage small = Thumbnails.of(source.toFile()).width(width).asBufferedImage();
            BufferedImage flat = new BufferedImage(small.getWidth(), small.getHeight(), BufferedImage.TYPE_INT_RGB);
            Graphics2D canvas = flat.createGraphics();
            canvas.drawImage(small, 0, 0, Color.WHITE, null);
            canvas.dispose();
            Path part = Files.createTempFile(cache, "part", ".jpg");
            try {
                Thumbnails.of(flat).scale(1).outputFormat("jpg").outputQuality(0.8).toFile(part.toFile());
                // Mocno ściśnięte zdjęcie po zmniejszeniu waży więcej. Pusty plik zapamiętuje, że lepszy jest oryginał.
                if (Files.size(part) >= Files.size(source)) Files.write(part, new byte[0]);
                Files.move(part, target, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(part);
            }
            return ready(target);
        } catch (IOException | RuntimeException | LinkageError failure) {
            LoggerFactory.getLogger(getClass()).warn("Brak miniatury, podaję oryginał: {}", failure.toString());
            return null;
        } finally {
            work.release();
        }
    }

    private static Path ready(Path target) throws IOException {
        return Files.size(target) == 0 ? null : target;
    }

    /** Sprawdza wymiary bez wczytywania całego zdjęcia. */
    private boolean fits(Path source, int width) throws IOException {
        try (var input = ImageIO.createImageInputStream(source.toFile())) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) return false;
            ImageReader reader = readers.next();
            try {
                reader.setInput(input);
                long pixels = (long) reader.getWidth(0) * reader.getHeight(0);
                return reader.getWidth(0) > width && pixels <= MAX_PIXELS;
            } finally {
                reader.dispose();
            }
        }
    }

    private synchronized Path cache() throws IOException {
        if (cache == null || !Files.isDirectory(cache)) cache = Files.createTempDirectory("nclean-mini");
        return cache;
    }
}
