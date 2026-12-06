package com.unilink.server.service.treehole;

import com.unilink.server.service.media.ImageStorage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 树洞配图存储（upload-dir/treehole）。树洞是匿名场景，手机原图的 EXIF 里常带拍摄地点、设备型号和时间，
 * 足以反推发帖人，所以落盘前去掉 JPEG 的 APP1(Exif/XMP)、APP12、APP13(IPTC) 与注释段，以及 PNG 的
 * eXIf / tEXt / iTXt / zTXt / tIME 块；图像数据本身原样保留。客户端网页端上传前已用 Compressor.js 重新编码，
 * 这里是服务端兜底，保证无论哪个客户端上传都不留元数据。
 */
@Component
public class TreeholeImageStorage extends ImageStorage {

    private static final Set<String> PNG_PRIVATE_CHUNKS = Set.of("eXIf", "tEXt", "iTXt", "zTXt", "tIME");

    public TreeholeImageStorage(@Value("${unilink.upload-dir:data/uploads}") String uploadDir) {
        super(uploadDir, "treehole", "树洞");
    }

    @Override
    protected byte[] sanitize(byte[] bytes, String extension) {
        if ("jpg".equals(extension)) {
            return stripJpegMetadata(bytes);
        }
        if ("png".equals(extension)) {
            return stripPngMetadata(bytes);
        }
        return bytes;
    }

    /** 逐段复制 JPEG，跳过元数据段；遇到扫描数据（SOS）后其余字节原样复制。结构异常时保留原文件，不破坏图片。 */
    static byte[] stripJpegMetadata(byte[] b) {
        if (b.length < 4 || (b[0] & 0xFF) != 0xFF || (b[1] & 0xFF) != 0xD8) {
            return b;
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream(b.length);
        out.write(b, 0, 2);
        int i = 2;
        while (i + 1 < b.length) {
            if ((b[i] & 0xFF) != 0xFF) {
                return b;
            }
            int marker = b[i + 1] & 0xFF;
            if (marker == 0xFF) {
                i++;
                continue;
            }
            if (marker == 0xDA || marker == 0xD9) {
                out.write(b, i, b.length - i);
                return out.toByteArray();
            }
            if ((marker >= 0xD0 && marker <= 0xD7) || marker == 0x01) {
                out.write(b, i, 2);
                i += 2;
                continue;
            }
            if (i + 3 >= b.length) {
                return b;
            }
            int length = ((b[i + 2] & 0xFF) << 8) | (b[i + 3] & 0xFF);
            if (length < 2 || i + 2 + length > b.length) {
                return b;
            }
            boolean metadata = marker == 0xE1 || marker == 0xEC || marker == 0xED || marker == 0xFE;
            if (!metadata) {
                out.write(b, i, 2 + length);
            }
            i += 2 + length;
        }
        return b;
    }

    /** 逐块复制 PNG，跳过可能携带拍摄信息或文字说明的辅助块。结构异常时保留原文件。 */
    static byte[] stripPngMetadata(byte[] b) {
        if (b.length < 8) {
            return b;
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream(b.length);
        out.write(b, 0, 8);
        int i = 8;
        while (i + 12 <= b.length) {
            long length = ((long) (b[i] & 0xFF) << 24) | ((b[i + 1] & 0xFF) << 16) | ((b[i + 2] & 0xFF) << 8) | (b[i + 3] & 0xFF);
            if (length > b.length - i - 12) {
                return b;
            }
            int total = (int) length + 12;
            String type = new String(b, i + 4, 4, StandardCharsets.US_ASCII);
            if (!PNG_PRIVATE_CHUNKS.contains(type)) {
                out.write(b, i, total);
            }
            i += total;
            if ("IEND".equals(type)) {
                return out.toByteArray();
            }
        }
        return b;
    }
}
