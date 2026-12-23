package com.example.Ncleanblogapp.services;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Set;

/**
 * Usuwa z PNG i WebP to, czego nie widać na zdjęciu: miejsce zrobienia, datę i model telefonu.
 * Sam obraz i przezroczystość zostają co do bajta. Pliku AVIF nie umiemy przerobić, więc odmawiamy, gdy ma w środku miejsce.
 */
final class PhotoMetadata {
    private static final Set<String> PNG_NOTES = Set.of("eXIf", "tEXt", "zTXt", "iTXt", "tIME");
    private static final Set<String> WEBP_NOTES = Set.of("EXIF", "XMP ");

    private PhotoMetadata() {}

    static byte[] strip(byte[] data) {
        if (text(data, 1, 3).equals("PNG")) return png(data);
        if (text(data, 0, 4).equals("RIFF") && text(data, 8, 4).equals("WEBP")) return webp(data);
        return data;
    }

    static boolean showsPlace(byte[] data) {
        String content = new String(data, StandardCharsets.ISO_8859_1);
        // Wskaźnik na dane GPS w opisie EXIF, zapisany w jednej albo drugiej kolejności bajtów.
        return content.contains("GPSLatitude") || content.contains("\u0088\u0025\0\4\0\0\0\1") || content.contains("\u0025\u0088\4\0\1\0\0\0");
    }

    private static byte[] png(byte[] data) {
        var file = ByteBuffer.wrap(data);
        var out = new ByteArrayOutputStream(data.length);
        out.write(data, 0, 8);
        for (int at = 8; at + 12 <= data.length; ) {
            int length = file.getInt(at);
            if (length < 0 || length > data.length - at - 12) return data;
            if (!PNG_NOTES.contains(text(data, at + 4, 4))) out.write(data, at, length + 12);
            at += length + 12;
        }
        return out.size() == data.length ? data : out.toByteArray();
    }

    private static byte[] webp(byte[] data) {
        var file = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        var out = new ByteArrayOutputStream(data.length);
        out.write(data, 0, 12);
        boolean notes = false;
        for (int at = 12; at + 8 <= data.length; ) {
            int length = file.getInt(at + 4);
            if (length < 0 || length > data.length - at - 8) return data;
            int next = Math.min(data.length, at + 8 + length + (length & 1));
            if (WEBP_NOTES.contains(text(data, at, 4))) notes = true;
            else out.write(data, at, next - at);
            at = next;
        }
        if (!notes) return data;
        byte[] clean = out.toByteArray();
        ByteBuffer.wrap(clean).order(ByteOrder.LITTLE_ENDIAN).putInt(4, clean.length - 8);
        // Nagłówek zapowiada, co jest w pliku. Bity 8 i 4 to EXIF i XMP.
        if (text(clean, 12, 4).equals("VP8X")) clean[20] &= ~0x0C;
        return clean;
    }

    private static String text(byte[] data, int from, int length) {
        return data.length < from + length ? "" : new String(data, from, length, StandardCharsets.ISO_8859_1);
    }
}
