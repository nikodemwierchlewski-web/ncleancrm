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
