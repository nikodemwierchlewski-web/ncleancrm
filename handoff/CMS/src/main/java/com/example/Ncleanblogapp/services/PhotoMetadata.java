package com.example.Ncleanblogapp.services;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Set;

/**
 * Usuwa z PNG i WebP to, czego nie widać na zdjęciu: miejsce zrobienia, datę i model telefonu.
 * Sam obraz i przezroczystość zostają co do bajta. Pliku AVIF nie umiemy przerobić, więc odmawiamy, gdy ma w środku miejsce.
 * Zdjęcia osiedli mają własny opis (EXIF) z cms_content.py: co widać, autor i prawa. Miniatura dostaje go od oryginału.
 */
final class PhotoMetadata {
    private static final Set<String> PNG_NOTES = Set.of("eXIf", "tEXt", "zTXt", "iTXt", "tIME");
    private static final Set<String> WEBP_NOTES = Set.of("EXIF", "XMP ");
    /** Opis, autor, prawa i tytuł dla Windows, w tej kolejności. */
    private static final int[] OUR_TAGS = {0x010E, 0x013B, 0x8298, 0x9C9B};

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

    /** Nasz opis zdjęcia JPEG albo WebP. null, gdy go nie ma albo gdy obok niego jest cokolwiek innego, na przykład dane z telefonu. */
    static byte[] description(byte[] data) {
        byte[] note = null;
        if (data.length > 4 && data[0] == (byte) 0xFF && data[1] == (byte) 0xD8) {
            for (int at = 2; at + 10 < data.length && data[at] == (byte) 0xFF && data[at + 1] != (byte) 0xDA; ) {
                int length = ByteBuffer.wrap(data).getShort(at + 2) & 0xFFFF;
                if (length < 2 || at + 2 + length > data.length) return null;
                if (data[at + 1] == (byte) 0xE1 && text(data, at + 4, 6).equals("Exif\0\0")) note = Arrays.copyOfRange(data, at + 10, at + 2 + length);
                at += 2 + length;
            }
        } else if (text(data, 0, 4).equals("RIFF") && text(data, 8, 4).equals("WEBP")) {
            var file = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
            for (int at = 12; at + 8 <= data.length; ) {
                int length = file.getInt(at + 4);
                if (length < 0 || length > data.length - at - 8) return null;
                if (text(data, at, 4).equals("EXIF")) note = Arrays.copyOfRange(data, at + 8, at + 8 + length);
                at += 8 + length + (length & 1);
            }
        }
        return note != null && ours(note) ? note : null;
    }

    private static boolean ours(byte[] note) {
        int size = 10 + 12 * OUR_TAGS.length;
        if (note.length < size + 4 || !text(note, 0, 4).equals("II*\0")) return false;
        var file = ByteBuffer.wrap(note).order(ByteOrder.LITTLE_ENDIAN);
        if (file.getInt(4) != 8 || file.getShort(8) != OUR_TAGS.length || file.getInt(size) != 0) return false;
        for (int n = 0; n < OUR_TAGS.length; n++) if ((file.getShort(10 + 12 * n) & 0xFFFF) != OUR_TAGS[n]) return false;
        return true;
    }

    /** JPEG z opisem na samym początku, tam gdzie szukają go programy i wyszukiwarki. */
    static byte[] describe(byte[] jpeg, byte[] note) {
        return ByteBuffer.allocate(jpeg.length + note.length + 10).put(jpeg, 0, 2).putShort((short) 0xFFE1).putShort((short) (note.length + 8))
            .put("Exif\0\0".getBytes(StandardCharsets.ISO_8859_1)).put(note).put(jpeg, 2, jpeg.length - 2).array();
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
