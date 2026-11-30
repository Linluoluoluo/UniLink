package com.unilink.server.service.chat;

import com.unilink.server.common.BizException;
import com.unilink.server.common.ErrorCode;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

/**
 * 私聊图片的磁盘存储，做法参照 Mattermost / Rocket.Chat 等自建 IM：先上传文件拿到随机文件名，
 * 消息只引用文件名；文件名是 128 位随机数，不可枚举；按文件头魔数校验真实类型，不信任扩展名和 Content-Type。
 * 目录由 unilink.upload-dir 配置（默认工作目录下 data/uploads），部署时请挂到持久化磁盘。
 */
@Component
public class ChatImageStorage {

    static final long MAX_BYTES = 5L * 1024 * 1024;
    private static final Pattern NAME = Pattern.compile("^[0-9a-f]{32}\\.(jpg|png|gif|webp)$");

    private final Path directory;

    public ChatImageStorage(@Value("${unilink.upload-dir:data/uploads}") String uploadDir) {
        this.directory = Path.of(uploadDir).toAbsolutePath().normalize().resolve("chat");
    }

    public record StoredImage(byte[] bytes, String contentType) {
    }

    /** 保存图片并返回文件名。 */
    public String store(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "请选择图片");
        }
        if (file.getSize() > MAX_BYTES) {
            throw new BizException(ErrorCode.BAD_REQUEST, "图片不能超过 5MB");
        }
        byte[] bytes;
        try (InputStream in = file.getInputStream()) {
            bytes = in.readNBytes((int) MAX_BYTES + 1);
        } catch (IOException e) {
            throw new IllegalStateException("读取上传图片失败", e);
        }
        if (bytes.length > MAX_BYTES) {
            throw new BizException(ErrorCode.BAD_REQUEST, "图片不能超过 5MB");
        }
        String extension = sniffExtension(bytes);
        if (extension == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "仅支持 JPG、PNG、GIF、WEBP 图片");
        }
        String name = UUID.randomUUID().toString().replace("-", "") + "." + extension;
        try {
            Files.createDirectories(directory);
            Files.write(directory.resolve(name), bytes, StandardOpenOption.CREATE_NEW);
        } catch (IOException e) {
            throw new IllegalStateException("保存聊天图片失败", e);
        }
        return name;
    }

    /** 文件名合法且文件确实存在（发送图片消息前校验，防止引用任意路径）。 */
    public boolean exists(String name) {
        return name != null && NAME.matcher(name).matches() && Files.isRegularFile(directory.resolve(name));
    }

    public StoredImage load(String name) {
        if (!exists(name)) {
            throw new BizException(ErrorCode.NOT_FOUND, "图片不存在");
        }
        try {
            return new StoredImage(Files.readAllBytes(directory.resolve(name)), contentType(name));
        } catch (IOException e) {
            throw new IllegalStateException("读取聊天图片失败", e);
        }
    }

    private static String contentType(String name) {
        if (name.endsWith(".png")) return "image/png";
        if (name.endsWith(".gif")) return "image/gif";
        if (name.endsWith(".webp")) return "image/webp";
        return "image/jpeg";
    }

    static String sniffExtension(byte[] b) {
        if (b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) {
            return "jpg";
        }
        if (b.length >= 8 && Arrays.equals(Arrays.copyOf(b, 8),
                new byte[] {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'})) {
            return "png";
        }
        if (b.length >= 6 && b[0] == 'G' && b[1] == 'I' && b[2] == 'F' && b[3] == '8') {
            return "gif";
        }
        if (b.length >= 12 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') {
            return "webp";
        }
        return null;
    }
}
