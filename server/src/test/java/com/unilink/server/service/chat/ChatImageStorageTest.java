package com.unilink.server.service.chat;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.unilink.server.common.BizException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

class ChatImageStorageTest {

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n', 0, 0, 0, 0x0D};

    @TempDir
    Path dir;

    @Test
    void storesByMagicBytesNotByClaimedType() {
        ChatImageStorage storage = new ChatImageStorage(dir.toString());
        String name = storage.store(new MockMultipartFile("file", "photo.jpg", "image/jpeg", PNG));
        assertTrue(name.matches("[0-9a-f]{32}\\.png"));
        assertTrue(storage.exists(name));
        ChatImageStorage.StoredImage loaded = storage.load(name);
        assertEquals("image/png", loaded.contentType());
        assertArrayEquals(PNG, loaded.bytes());
    }

    @Test
    void rejectsNonImagesAndUnsafeNames() {
        ChatImageStorage storage = new ChatImageStorage(dir.toString());
        byte[] html = "<html><script>alert(1)</script>".getBytes(StandardCharsets.UTF_8);
        assertThrows(BizException.class,
                () -> storage.store(new MockMultipartFile("file", "x.png", "image/png", html)));
        assertThrows(BizException.class, () -> storage.store(new MockMultipartFile("file", "x.png", "image/png", new byte[0])));
        assertFalse(storage.exists("../application.yml"));
        assertFalse(storage.exists("0123456789abcdef0123456789abcdef.exe"));
        assertThrows(BizException.class, () -> storage.load("../../etc/passwd"));
    }

    @Test
    void sniffsSupportedFormats() {
        assertEquals("jpg", ChatImageStorage.sniffExtension(new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0}));
        assertEquals("gif", ChatImageStorage.sniffExtension("GIF89a".getBytes(StandardCharsets.US_ASCII)));
        assertEquals("webp", ChatImageStorage.sniffExtension("RIFF0000WEBPVP8 ".getBytes(StandardCharsets.US_ASCII)));
        assertNull(ChatImageStorage.sniffExtension("hello".getBytes(StandardCharsets.US_ASCII)));
    }
}
