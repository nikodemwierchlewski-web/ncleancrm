package com.example.Ncleanblogapp.services;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

class PanelPhotoTest {
    @TempDir Path dir;

    static byte[] photo(int width, int height, String format) throws Exception {
        var image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        var canvas = image.createGraphics();
        canvas.setColor(Color.RED);
        canvas.fillRect(0, 0, width / 2, height);
        canvas.dispose();
        var out = new ByteArrayOutputStream();
        ImageIO.write(image, format, out);
        return out.toByteArray();
    }

    /** Zdjęcie z telefonu trzymanego pionowo: obrót 90 stopni i położenie GPS w opisie pliku. */
    static byte[] fromPhone(int width, int height) throws Exception {
        byte[] plain = photo(width, height, "jpg"), place = "51.1079,17.0385".getBytes(StandardCharsets.US_ASCII);
        var tiff = ByteBuffer.allocate(38 + place.length);
        tiff.put("MM".getBytes(StandardCharsets.US_ASCII)).putShort((short) 42).putInt(8).putShort((short) 2);
        tiff.putShort((short) 0x0112).putShort((short) 3).putInt(1).putShort((short) 6).putShort((short) 0);
        tiff.putShort((short) 0x9286).putShort((short) 2).putInt(place.length).putInt(38).putInt(0).put(place);
        var file = ByteBuffer.allocate(plain.length + 10 + tiff.capacity());
        file.put(plain, 0, 2).putShort((short) 0xFFE1).putShort((short) (8 + tiff.capacity()));
        file.put("Exif\0\0".getBytes(StandardCharsets.US_ASCII)).put(tiff.array()).put(plain, 2, plain.length - 2);
        return file.array();
    }

    /** Taki sam opis zapisuje deploy/ops/cms_content.py: co widać, autor, prawa i tytuł dla Windows. */
    static byte[] ourNote(String text) {
        byte[][] words = {(text + "\0").getBytes(StandardCharsets.UTF_8), "NCLEAN\0".getBytes(StandardCharsets.UTF_8), "NCLEAN, nclean.pl\0".getBytes(StandardCharsets.UTF_8), (text + "\0").getBytes(StandardCharsets.UTF_16LE)};
        int[] tags = {0x010E, 0x013B, 0x8298, 0x9C9B};
        int at = 62, size = at;
        for (byte[] word : words) size += word.length + (word.length & 1);
        var tiff = ByteBuffer.allocate(size).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        tiff.put("II*\0".getBytes(StandardCharsets.US_ASCII)).putInt(8).putShort((short) 4);
        for (int n = 0; n < 4; n++) {
            tiff.putShort((short) tags[n]).putShort((short) (n == 3 ? 1 : 2)).putInt(words[n].length).putInt(at);
            tiff.put(at, words[n]);
            at += words[n].length + (words[n].length & 1);
        }
        return tiff.array();
    }

    @Test void onlyOurDescriptionGoesToTheThumbnail() throws Exception {
        byte[] plain = photo(900, 600, "jpg"), note = ourNote("Pranie tapicerki Ołbin: fotelik po praniu");
        Files.write(dir.resolve("opis.jpg"), PhotoMetadata.describe(plain, note));
        Files.write(dir.resolve("telefon.jpg"), fromPhone(900, 600));
        var thumbnails = new ThumbnailService(new FileService(dir));
        assertArrayEquals(note, PhotoMetadata.description(Files.readAllBytes(thumbnails.get("opis.jpg", 320))));
        assertEquals(320, ImageIO.read(thumbnails.get("opis.jpg", 320).toFile()).getWidth());
        String small = new String(Files.readAllBytes(thumbnails.get("telefon.jpg", 320)), StandardCharsets.ISO_8859_1);
        assertFalse(small.contains("Exif") || small.contains("51.1079"));
        for (byte[] other : new byte[][] {plain, fromPhone(90, 60), {}, {(byte) 0xFF, (byte) 0xD8}, "RIFF0000WEBPEXIF\1\0\0\0".getBytes(StandardCharsets.ISO_8859_1)})
            assertNull(PhotoMetadata.description(other));
    }

    static MockMultipartFile file(String name, byte[] data) {
        return new MockMultipartFile("file", name, null, data);
    }

    @Test void phonePhotoIsTurnedShrunkAndForgetsThePlace() throws Exception {
        byte[] original = fromPhone(4032, 3024);
        assertTrue(new String(original, StandardCharsets.ISO_8859_1).contains("51.1079"));
        String name = new FileService(dir).savePhoto(file("IMG 2026.JPG", original));
        assertTrue(name.matches("img-2026_[0-9a-f]{8}\\.jpg"), name);
        byte[] saved = Files.readAllBytes(dir.resolve(name));
        var image = ImageIO.read(dir.resolve(name).toFile());
        assertEquals(1920, image.getWidth());
        assertEquals(2560, image.getHeight());
        // Czerwona lewa połowa po obrocie w prawo jest na górze.
        assertTrue(new Color(image.getRGB(960, 200)).getRed() > 200);
        assertTrue(new Color(image.getRGB(960, 2400)).getRed() < 60);
        String content = new String(saved, StandardCharsets.ISO_8859_1);
        assertFalse(content.contains("Exif") || content.contains("51.1079"));
    }

    @Test void smallPhotoWithoutCameraDataStaysExactlyTheSame() throws Exception {
        for (String format : new String[]{"jpg", "png"}) {
            byte[] data = photo(400, 300, format);
            assertArrayEquals(data, Files.readAllBytes(dir.resolve(new FileService(dir).savePhoto(file("kafelek." + format, data)))));
        }
    }

    static byte[] join(byte[]... parts) {
        var out = new ByteArrayOutputStream();
        for (byte[] part : parts) out.writeBytes(part);
        return out.toByteArray();
    }

    static byte[] ascii(String text) {
        return text.getBytes(StandardCharsets.ISO_8859_1);
    }

    @Test void pngAndWebpForgetThePlaceButKeepThePicture() throws Exception {
        byte[] plain = photo(400, 300, "png"), place = ascii("51.1079,17.0385!");
        var note = ByteBuffer.allocate(12 + place.length).putInt(place.length).put(ascii("eXIf")).put(place);
        var crc = new java.util.zip.CRC32();
        crc.update(note.array(), 4, 4 + place.length);
        note.putInt((int) crc.getValue());
        // Opis aparatu wstawiony zaraz za nagłówkiem obrazu, jak robią to telefony.
        byte[] tagged = join(java.util.Arrays.copyOf(plain, 33), note.array(), java.util.Arrays.copyOfRange(plain, 33, plain.length));
        assertArrayEquals(plain, saved("kafelek.png", tagged));

        byte[] logo;
        try (var file = getClass().getResourceAsStream("/static/image/logoM.webp")) {
            logo = file.readAllBytes();
        }
        assertArrayEquals(logo, saved("logo.webp", logo));
        byte[] image = java.util.Arrays.copyOfRange(logo, 12, logo.length);
        boolean extended = new String(image, 0, 4, StandardCharsets.ISO_8859_1).equals("VP8X");
        var size = ImageIO.read(new java.io.ByteArrayInputStream(logo));
        int w = size.getWidth() - 1, h = size.getHeight() - 1;
        byte[] header = extended ? new byte[0] : join(ascii("VP8X"), new byte[]{10, 0, 0, 0, 0x0C, 0, 0, 0,
            (byte) w, (byte) (w >> 8), (byte) (w >> 16), (byte) h, (byte) (h >> 8), (byte) (h >> 16)});
        byte[] body = join(ascii("WEBP"), header, image, ascii("EXIF"), new byte[]{(byte) place.length, 0, 0, 0}, place);
        if (extended) body[12] |= 0x0C;
        byte[] webp = join(ascii("RIFF"), ByteBuffer.allocate(4).order(java.nio.ByteOrder.LITTLE_ENDIAN).putInt(body.length).array(), body);
        byte[] clean = saved("z-telefonu.webp", webp);
        String text = new String(clean, StandardCharsets.ISO_8859_1);
        assertFalse(text.contains("51.1079") || text.contains("EXIF"));
        assertEquals(clean.length - 8, ByteBuffer.wrap(clean).order(java.nio.ByteOrder.LITTLE_ENDIAN).getInt(4));
        assertEquals(0, clean[20] & 0x0C);
        assertEquals(size.getWidth(), ImageIO.read(new java.io.ByteArrayInputStream(clean)).getWidth());

        byte[] avif = join(new byte[]{0, 0, 0, 28}, ascii("ftypavif"), new byte[40]);
        assertArrayEquals(avif, saved("dobry.avif", avif));
        for (String gps : new String[]{"\u0088\u0025\0\4\0\0\0\1", "\u0025\u0088\4\0\1\0\0\0", "exif:GPSLatitude=51"})
            assertTrue(assertThrows(FormRejected.class, () -> saved("z-miejscem.avif", join(avif, ascii(gps)))).getMessage().contains("jako JPG"));
    }

    private byte[] saved(String name, byte[] data) throws Exception {
        return Files.readAllBytes(dir.resolve(new FileService(dir).savePhoto(file(name, data))));
    }

    @Test void sameOrStrangeNameNeverOverwritesAnything() throws Exception {
        var files = new FileService(dir);
        byte[] data = photo(20, 20, "jpg");
        String first = files.savePhoto(file("Kanapa.jpeg", data)), second = files.savePhoto(file("Kanapa.jpeg", data));
        assertNotEquals(first, second);
        assertTrue(files.savePhoto(file("../../Łóżko „piętrowe”.jpg", data)).matches("lozko-pietrowe_[0-9a-f]{8}\\.jpg"));
        assertTrue(files.savePhoto(file("….jpg", data)).startsWith("zdjecie_"));
        try (var list = Files.list(dir)) {
            assertEquals(4, list.count());
        }
        assertFalse(Files.exists(dir.getParent().resolve("lozko-pietrowe.jpg")));
    }

    @Test void onlyRealPhotosAreAccepted() throws Exception {
        var files = new FileService(dir);
        byte[] png = photo(20, 20, "png"), text = "<script>alert(1)</script>".getBytes(StandardCharsets.UTF_8);
        for (var bad : new MockMultipartFile[]{file("strona.html", text), file("rysunek.svg", text), file("bez-rozszerzenia", png), file("jpg", png),
                file("tekst.jpg", text), file("tekst.png", text), file("tekst.avif", text), file("naprawde-png.jpg", png), file("pusty.jpg", new byte[0])}) {
            assertThrows(FormRejected.class, () -> files.savePhoto(bad), bad.getOriginalFilename());
        }
        try (var list = Files.list(dir)) {
            assertEquals(0, list.count());
        }
    }
}
