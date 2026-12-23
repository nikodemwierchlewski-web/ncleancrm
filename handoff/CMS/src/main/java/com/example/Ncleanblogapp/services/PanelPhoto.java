package com.example.Ncleanblogapp.services;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Locale;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import net.coobird.thumbnailator.Thumbnails;
import net.coobird.thumbnailator.util.exif.ExifFilterUtils;
import net.coobird.thumbnailator.util.exif.ExifUtils;
import net.coobird.thumbnailator.util.exif.Orientation;

/**
 * Zdjęcie dodawane w panelu. Zdjęcie JPG z telefonu jest obracane, zmniejszane i zapisywane od nowa,
 * a z PNG i WebP znikają opisy aparatu, więc nigdzie nie zostaje położenie GPS mieszkania klienta.
 */
final class PanelPhoto {
    private static final int MAX_SIDE = 2560;
    private static final long MAX_PIXELS = 120_000_000;
    private static final String EXIF = "Exif\0\0";

    private PanelPhoto() {}

    static String extension(String fileName) {
        String type = fileName == null || !fileName.contains(".") ? ""
            : fileName.substring(fileName.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        if (!type.matches("png|jpe?g|gif|webp|avif")) throw new FormRejected("Wybierz zdjęcie JPG, PNG lub WebP.");
        return type.equals("jpeg") ? "jpg" : type;
    }

    static byte[] prepare(byte[] data, String extension) {
        if (extension.equals("avif")) {
            // Java nie czyta AVIF, więc sprawdzamy tylko podpis pliku.
            if (data.length < 12 || !new String(data, 4, 8, StandardCharsets.ISO_8859_1).matches("ftypavi[fs]")) throw unreadable();
            if (PhotoMetadata.showsPlace(data))
                throw new FormRejected("To zdjęcie ma w środku zapisane miejsce, w którym je zrobiono. Wgraj je jako JPG, strona usunie te dane.");
            return data;
        }
        try (var input = ImageIO.createImageInputStream(new ByteArrayInputStream(data))) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw unreadable();
            ImageReader reader = readers.next();
            try {
                reader.setInput(input);
                if ((long) reader.getWidth(0) * reader.getHeight(0) > MAX_PIXELS)
                    throw new FormRejected("Zdjęcie ma za dużo pikseli. Zrób je w zwykłej rozdzielczości.");
                if (!reader.getFormatName().equalsIgnoreCase("jpeg")) {
                    if (extension.equals("jpg")) throw unreadable();
                    return PhotoMetadata.strip(data);
                }
                int longer = Math.max(reader.getWidth(0), reader.getHeight(0));
                String content = new String(data, StandardCharsets.ISO_8859_1);
                return longer <= MAX_SIDE && !hasCameraData(content) ? data : rewrite(reader, longer, orientation(data, content));
            } finally {
                reader.dispose();
            }
        } catch (FormRejected known) {
            throw known;
        } catch (IOException | RuntimeException | LinkageError damaged) {
            throw unreadable();
        }
    }

    /** EXIF, XMP i IPTC mogą zawierać położenie, datę i model telefonu. */
    private static boolean hasCameraData(String content) {
        return content.contains(EXIF) || content.contains("http://ns.adobe.com/x") || content.contains("Photoshop 3.0");
    }

    private static byte[] rewrite(ImageReader reader, int longer, Orientation orientation) throws IOException {
        // Przy bardzo dużym zdjęciu wystarczy co drugi lub trzeci piksel. To oszczędza pamięć serwera.
        int step = (longer + 4099) / 4100;
        var param = reader.getDefaultReadParam();
        param.setSourceSubsampling(step, step, 0, 0);
        BufferedImage image = reader.read(0, param);
        double scale = Math.min(1, (double) MAX_SIDE / Math.max(image.getWidth(), image.getHeight()));
        var out = new ByteArrayOutputStream();
        Thumbnails.of(image).scale(scale).imageType(BufferedImage.TYPE_INT_RGB)
            .addFilter(ExifFilterUtils.getFilterForOrientation(orientation))
            .outputFormat("jpg").outputQuality(0.88).toOutputStream(out);
        return out.toByteArray();
    }

    /** Czytane wprost z pliku, bo Java odrzuca opis zdjęcia, gdy jego części są w innej kolejności. */
    private static Orientation orientation(byte[] data, String content) {
        int start = content.indexOf(EXIF);
        try {
            Orientation found = start < 0 ? null : ExifUtils.getOrientationFromExif(Arrays.copyOfRange(data, start, Math.min(data.length, start + 65536)));
            return found == null ? Orientation.TOP_LEFT : found;
        } catch (RuntimeException damaged) {
            return Orientation.TOP_LEFT;
        }
    }

    private static FormRejected unreadable() {
        return new FormRejected("Nie udało się odczytać zdjęcia. Wybierz inne albo zapisz je jako JPG.");
    }
}
