package pl.nclean.crm.fuel;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.*;
import javax.imageio.ImageIO;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/** Re-encoded private JPEGs in PostgreSQL: no user-controlled paths or public static files. */
@Service
@Transactional(readOnly = true)
public class ReceiptService {
    public static final int MAX_BYTES = 15 * 1024 * 1024;
    public static final String TOO_BIG = "Zdjęcie jest za duże. Wybierz mniejsze albo zrób zrzut ekranu tego zdjęcia.";
    // Phones save 24, 48 or 50 megapixels. A progressive JPEG has to be unpacked whole, so it gets the old limit.
    private static final long MAX_PIXELS = 60_000_000, MAX_PROGRESSIVE = 20_000_000;
    private static final int MAX_STORED = 8 * 1024 * 1024;
    private final JdbcTemplate db;

    public ReceiptService(JdbcTemplate db) {
        this.db = db;
    }

    @Transactional
    public UUID upload(MultipartFile file) {
        byte[] image = normalize(file);
        db.queryForObject("SELECT id FROM fuel_write_guard WHERE id=1 FOR UPDATE", Integer.class);
        UUID id = UUID.randomUUID();
        db.update("INSERT INTO fuel_receipt(id,image) VALUES (?,?)", id, image);
        db.update("""
                DELETE FROM fuel_receipt r
                WHERE created_at<CURRENT_TIMESTAMP-INTERVAL '24 hours'
                    AND NOT EXISTS(SELECT 1 FROM fuel_purchase p WHERE p.receipt_id=r.id)
                    AND NOT EXISTS(SELECT 1 FROM cost_entry e WHERE e.receipt_id=r.id)
                    AND NOT EXISTS(SELECT 1 FROM fuel_audit a WHERE a.before_data->>'receipt_id'=r.id::text
                    OR a.after_data->>'receipt_id'=r.id::text)
                    AND NOT EXISTS(SELECT 1 FROM cost_audit a WHERE a.before_data->>'receipt_id'=r.id::text
                    OR a.after_data->>'receipt_id'=r.id::text)""");
        return id;
    }
    // Unpacking a large photo takes up to 250 MB, so they go one by one. The others wait instead of being refused.
    private final java.util.concurrent.Semaphore decoder = new java.util.concurrent.Semaphore(1, true);

    // Normalizing a public upload must not hold a database connection while decoding.
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    public byte[] normalize(MultipartFile file) {
        if (!myTurn()) throw new IllegalArgumentException("Trwa przetwarzanie zdjęć. Spróbuj ponownie za chwilę.");
        try {
            return decode(file);
        } finally {
            decoder.release();
        }
    }

    private boolean myTurn() {
        try {
            return decoder.tryAcquire(20, java.util.concurrent.TimeUnit.SECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    private byte[] decode(MultipartFile file) {
        if (file == null || file.isEmpty()) throw new IllegalArgumentException("Wybierz zdjęcie JPG lub PNG.");
        if (file.getSize() > MAX_BYTES) throw new IllegalArgumentException(TOO_BIG);
        byte[] original;
        try {
            original = file.getBytes();
        } catch (IOException ex) {
            throw new IllegalArgumentException("Nie udało się odczytać zdjęcia.");
        }
        try (var input = new javax.imageio.stream.MemoryCacheImageInputStream(new ByteArrayInputStream(original))) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext())
                throw new IllegalArgumentException(
                        "Obsługiwane są poprawne zdjęcia JPEG i PNG. Zapisz HEIC jako JPEG.");
            var reader = readers.next();
            try {
                String format = reader.getFormatName().toLowerCase(Locale.ROOT);
                if (!Set.of("jpeg", "jpg", "png").contains(format))
                    throw new IllegalArgumentException("Obsługiwane są zdjęcia JPEG i PNG. Zapisz HEIC jako JPEG.");
                reader.setInput(input, true, true);
                int width = reader.getWidth(0), height = reader.getHeight(0);
                if (width <= 0
                        || height <= 0
                        || (long) width * height
                                > (ImageOrientation.progressive(original) ? MAX_PROGRESSIVE : MAX_PIXELS))
                    throw new IllegalArgumentException(TOO_BIG);
                var read = reader.getDefaultReadParam();
                // Bound the decoded buffer even for very wide or tall images.
                int factor = (Math.max(width, height) + 4095) / 4096;
                read.setSourceSubsampling(factor, factor, 0, 0);
                var image = reader.read(0, read);
                width = image.getWidth();
                height = image.getHeight();
                int orientation = ImageOrientation.read(original);
                int outputWidth = orientation >= 5 ? height : width, outputHeight = orientation >= 5 ? width : height;
                var normalized = new BufferedImage(outputWidth, outputHeight, BufferedImage.TYPE_INT_RGB);
                var graphics = normalized.createGraphics();
                try {
                    graphics.setColor(Color.WHITE);
                    graphics.fillRect(0, 0, outputWidth, outputHeight);
                    graphics.drawImage(image, ImageOrientation.transform(orientation, width, height), null);
                } finally {
                    graphics.dispose();
                }
                var bytes = new ByteArrayOutputStream();
                if (!ImageIO.write(normalized, "jpeg", bytes) || bytes.size() > MAX_STORED)
                    throw new IllegalArgumentException(TOO_BIG);
                return bytes.toByteArray();
            } finally {
                reader.dispose();
            }
        } catch (IOException ex) {
            throw new IllegalArgumentException("Nie udało się odczytać zdjęcia. Wybierz poprawny plik JPEG lub PNG.");
        }
    }

    public byte[] image(UUID id) {
        return db.query("SELECT image FROM fuel_receipt WHERE id=?", (rs, n) -> rs.getBytes(1), id).stream()
                .findFirst()
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.NOT_FOUND));
    }

    @Transactional
    public void discard(UUID id) {
        db.queryForObject("SELECT id FROM fuel_write_guard WHERE id=1 FOR UPDATE", Integer.class);
        db.update("""
                DELETE FROM fuel_receipt r
                WHERE id=? AND NOT EXISTS(SELECT 1 FROM fuel_purchase p WHERE p.receipt_id=r.id)
                    AND NOT EXISTS(SELECT 1 FROM cost_entry e WHERE e.receipt_id=r.id)
                    AND NOT EXISTS(SELECT 1 FROM fuel_audit a WHERE a.before_data->>'receipt_id'=r.id::text
                    OR a.after_data->>'receipt_id'=r.id::text)
                    AND NOT EXISTS(SELECT 1 FROM cost_audit a WHERE a.before_data->>'receipt_id'=r.id::text
                    OR a.after_data->>'receipt_id'=r.id::text)""", id);
    }
}
