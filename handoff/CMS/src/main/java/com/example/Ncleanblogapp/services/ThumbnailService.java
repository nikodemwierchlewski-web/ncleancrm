package com.example.Ncleanblogapp.services;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;

import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.util.UriUtils;

import net.coobird.thumbnailator.Thumbnails;
import net.coobird.thumbnailator.util.exif.ExifUtils;
import net.coobird.thumbnailator.util.exif.Orientation;

/** Miniatury zdjęć z uploads. Powstają przy pierwszym użyciu w katalogu tymczasowym, oryginały się nie zmieniają. */
@Service
public class ThumbnailService {
    /** 560 to zwykły telefon i kolumna na komputerze. Ostre ekrany biorą 800. */
    public static final List<Integer> WIDTHS = List.of(320, 560, 800);
    private static final long MAX_PIXELS = 50_000_000;
    private static final Pattern IMAGE = Pattern.compile("<img\\b[^>]*>");
    private static final Pattern SOURCE = Pattern.compile("\\ssrc=[\"'](?:(?:\\.\\./)*|/|https?://(?:www\\.)?nclean\\.pl/)(?:uploads|images)/([^\"'/?#]+)[\"']");

    /** Wymiary zdjęcia tak, jak je widać. */
    public record Size(int width, int height) { }

    private final FileService files;
    // Najwyżej dwa zdjęcia naraz, żeby otwarcie dużej galerii nie zajęło całej pamięci.
    private final Semaphore work = new Semaphore(2);
    private Path cache;
    private final Map<String, Size> sizes = new ConcurrentHashMap<>();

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
                else {
                    byte[] note = PhotoMetadata.description(Files.readAllBytes(source));
                    if (note != null) Files.write(part, PhotoMetadata.describe(Files.readAllBytes(part), note));
                }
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

    /** Wymiary oryginału albo null, gdy nie da się ich odczytać. */
    public Size size(String name) {
        return name == null || name.isBlank() ? null : sizes.computeIfAbsent(name, this::measure);
    }

    private Size measure(String name) {
        try (var input = ImageIO.createImageInputStream(files.load(name).getFile())) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) return null;
            ImageReader reader = readers.next();
            try {
                reader.setInput(input);
                int width = reader.getWidth(0), height = reader.getHeight(0);
                return sideways(reader) ? new Size(height, width) : new Size(width, height);
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException unreadable) {
            return null;
        }
    }

    /** Zdjęcie z telefonu trzymanego pionowo bywa zapisane na boku, z informacją o obrocie. */
    private static boolean sideways(ImageReader reader) {
        try {
            Orientation turn = ExifUtils.getExifOrientation(reader, 0);
            return turn != null && turn.compareTo(Orientation.LEFT_TOP) >= 0;
        } catch (IOException | RuntimeException noSuchInformation) {
            return false;
        }
    }

    /** Dopisuje wymiary zdjęciom wstawionym w panelu. Przeglądarka zostawia na nie miejsce i strona nie skacze. */
    public String sized(String html) {
        if (html == null) return null;
        return IMAGE.matcher(html).replaceAll(found -> {
            String tag = found.group();
            Matcher source = SOURCE.matcher(tag);
            Size size = tag.matches("(?s).*\\swidth=.*") || !source.find() ? null : size(decoded(source.group(1)));
            return Matcher.quoteReplacement(size == null ? tag
                : "<img width=\"" + size.width() + "\" height=\"" + size.height() + "\"" + tag.substring(4));
        });
    }

    private static String decoded(String name) {
        try {
            return UriUtils.decode(name, java.nio.charset.StandardCharsets.UTF_8);
        } catch (IllegalArgumentException notEncoded) {
            return name;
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
