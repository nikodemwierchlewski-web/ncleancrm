package com.example.Ncleanblogapp;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.FileSystemResource;

import com.example.Ncleanblogapp.services.FileService;
import com.example.Ncleanblogapp.services.ThumbnailService;

class ThumbnailTest {
    @TempDir Path dir;
    FileService files=mock(FileService.class);
    ThumbnailService service=new ThumbnailService(files);

    void photo(String name,int width,int height,String format) throws Exception {
        ImageIO.write(new BufferedImage(width,height,BufferedImage.TYPE_INT_RGB),format,dir.resolve(name).toFile());
        when(files.load(name)).thenReturn(new FileSystemResource(dir.resolve(name)));
    }

    @Test void largePhotoShrinksOnceAndOriginalStays() throws Exception {
        photo("a.jpg",1600,1200,"jpg");
        byte[] before=Files.readAllBytes(dir.resolve("a.jpg"));
        Path small=service.get("a.jpg",320);
        var image=ImageIO.read(small.toFile());
        assertEquals(320,image.getWidth());
        assertEquals(240,image.getHeight());
        assertEquals(small,service.get("a.jpg",320));
        assertArrayEquals(before,Files.readAllBytes(dir.resolve("a.jpg")));
    }

    @Test void webpIsSupported() throws Exception {
        when(files.load("logo.webp")).thenReturn(new ClassPathResource("static/image/logoM.webp"));
        assertEquals(320,ImageIO.read(service.get("logo.webp",320).toFile()).getWidth());
    }

    @Test void smallOrDamagedPhotoUsesOriginal() throws Exception {
        photo("small.png",100,80,"png");
        assertNull(service.get("small.png",320));
        Files.write(dir.resolve("bad.jpg"),new byte[]{1,2,3});
        when(files.load("bad.jpg")).thenReturn(new FileSystemResource(dir.resolve("bad.jpg")));
        assertNull(service.get("bad.jpg",320));
    }

    @Test void panelPhotosGetTheirSizeSoThePageDoesNotJump() throws Exception {
        photo("a b.jpg",300,200,"jpg");
        when(files.load("brak.jpg")).thenThrow(new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND));
        assertEquals("<p><img width=\"300\" height=\"200\" src=\"https://nclean.pl/images/a%20b.jpg\" alt=\"x\"></p>",service.sized("<p><img src=\"https://nclean.pl/images/a%20b.jpg\" alt=\"x\"></p>"));
        for(String same:java.util.List.of("<img src=\"/uploads/brak.jpg\">","<img src=\"https://example.com/uploads/a.jpg\">","<img src=\"/uploads/%zz.jpg\">","<img width=\"9\" src=\"/uploads/a%20b.jpg\">","<p>$1</p>"))
            assertEquals(same,service.sized(same));
        assertNull(service.sized(null));
        assertNull(service.size(" "));
    }

    /** Telefon trzymany pionowo zapisuje zdjęcie na boku i dopisuje obrót. */
    @Test void turnedPhonePhotoHasTheSizeSeenOnScreen() throws Exception {
        photo("a.jpg",300,200,"jpg");
        byte[] plain=Files.readAllBytes(dir.resolve("a.jpg"));
        byte[] turn=java.util.HexFormat.of().parseHex("ffe10022457869660000"+"4d4d002a00000008"+"0001"+"011200030000000100060000"+"00000000");
        int start=4+((plain[4]&255)<<8|plain[5]&255);
        var turned=new java.io.ByteArrayOutputStream();
        turned.write(plain,0,start);
        turned.write(turn);
        turned.write(plain,start,plain.length-start);
        Files.write(dir.resolve("bok.jpg"),turned.toByteArray());
        when(files.load("bok.jpg")).thenReturn(new FileSystemResource(dir.resolve("bok.jpg")));
        assertEquals(new ThumbnailService.Size(200,300),service.size("bok.jpg"));
        assertEquals(new ThumbnailService.Size(300,200),service.size("a.jpg"));
    }

    @Test void heavierCopyGivesWayToOriginal() throws Exception {
        var noise=new BufferedImage(900,600,BufferedImage.TYPE_INT_RGB);
        var random=new java.util.Random(1);
        for (int i=0;i<900*600;i++) noise.setRGB(i%900,i/900,random.nextInt(0xffffff));
        net.coobird.thumbnailator.Thumbnails.of(noise).scale(1).outputFormat("jpg").outputQuality(0.05).toFile(dir.resolve("a.jpg").toFile());
        when(files.load("a.jpg")).thenReturn(new FileSystemResource(dir.resolve("a.jpg")));
        for (int i=0;i<2;i++) assertNull(service.get("a.jpg",800));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"a.jpg,image/jpeg","a.webp,image/webp","a.avif,image/avif","a.html,application/octet-stream"})
    void blogImageHasItsOwnTypeAndIsCached(String name, String type) {
        when(files.load(name)).thenReturn(new org.springframework.core.io.ByteArrayResource(new byte[]{1}));
        var answer = new com.example.Ncleanblogapp.controllers.ImageController(files, null).getImage(name);
        assertEquals(type, String.valueOf(answer.getHeaders().getContentType()));
        assertEquals("max-age=2592000, public", answer.getHeaders().getCacheControl());
    }
}
