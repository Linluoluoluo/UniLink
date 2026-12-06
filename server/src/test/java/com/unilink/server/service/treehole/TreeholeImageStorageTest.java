package com.unilink.server.service.treehole;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

class TreeholeImageStorageTest {

    @TempDir
    Path dir;

    private static byte[] concat(byte[]... parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] part : parts) out.writeBytes(part);
        return out.toByteArray();
    }

    private static byte[] segment(int marker, byte[] payload) {
        int length = payload.length + 2;
        return concat(new byte[] {(byte) 0xFF, (byte) marker, (byte) (length >> 8), (byte) length}, payload);
    }

    private static byte[] ascii(String value) {
        return value.getBytes(StandardCharsets.US_ASCII);
    }

    private static boolean contains(byte[] haystack, byte[] needle) {
        outer:
        for (int i = 0; i + needle.length <= haystack.length; i++) {
            for (int j = 0; j < needle.length; j++) {
                if (haystack[i + j] != needle[j]) continue outer;
            }
            return true;
        }
        return false;
    }

    private static final byte[] SOI = {(byte) 0xFF, (byte) 0xD8};
    private static final byte[] SCAN = {(byte) 0xFF, (byte) 0xDA, 0, 4, 1, 2, 9, 9, 9, (byte) 0xFF, (byte) 0xD9};

    @Test
    void stripsExifAndCommentsButKeepsImageSegments() {
        byte[] jfif = segment(0xE0, ascii("JFIF\0"));
        byte[] exif = segment(0xE1, ascii("Exif\0\0GPS 20.06N 110.32E iPhone"));
        byte[] comment = segment(0xFE, ascii("taken by someone"));
        byte[] quant = segment(0xDB, new byte[] {0, 1, 2, 3});
        byte[] jpeg = concat(SOI, jfif, exif, comment, quant, SCAN);

        byte[] cleaned = TreeholeImageStorage.stripJpegMetadata(jpeg);

        assertArrayEquals(concat(SOI, jfif, quant, SCAN), cleaned);
        assertFalse(contains(cleaned, ascii("GPS")));
        assertFalse(contains(cleaned, ascii("someone")));
    }

    @Test
    void keepsMalformedJpegUntouched() {
        byte[] broken = concat(SOI, new byte[] {(byte) 0xFF, (byte) 0xE1, 0x7F, 0x7F, 1, 2});
        assertArrayEquals(broken, TreeholeImageStorage.stripJpegMetadata(broken));
    }

    private static byte[] chunk(String type, byte[] data) {
        int n = data.length;
        return concat(new byte[] {(byte) (n >> 24), (byte) (n >> 16), (byte) (n >> 8), (byte) n}, ascii(type), data,
                new byte[] {0, 0, 0, 0});
    }

    @Test
    void stripsPngTextAndExifChunks() {
        byte[] signature = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};
        byte[] ihdr = chunk("IHDR", new byte[13]);
        byte[] text = chunk("tEXt", ascii("Author\0Real Name"));
        byte[] exif = chunk("eXIf", ascii("GPS"));
        byte[] idat = chunk("IDAT", new byte[] {1, 2, 3});
        byte[] iend = chunk("IEND", new byte[0]);
        byte[] png = concat(signature, ihdr, text, exif, idat, iend);

        byte[] cleaned = TreeholeImageStorage.stripPngMetadata(png);

        assertArrayEquals(concat(signature, ihdr, idat, iend), cleaned);
    }

    @Test
    void storedFileHasNoMetadataAndUsesTreeholeFolder() {
        TreeholeImageStorage storage = new TreeholeImageStorage(dir.toString());
        byte[] jpeg = concat(SOI, segment(0xE1, ascii("Exif\0\0GPS")), SCAN);
        String name = storage.store(new MockMultipartFile("file", "photo.jpg", "image/jpeg", jpeg));
        assertTrue(name.matches("[0-9a-f]{32}\\.jpg"));
        assertTrue(dir.resolve("treehole").resolve(name).toFile().isFile());
        assertFalse(contains(storage.load(name).bytes(), ascii("GPS")));
    }
}
