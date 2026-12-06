package com.unilink.server.service.chat;

import com.unilink.server.service.media.ImageStorage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 私聊图片的磁盘存储：随机文件名、魔数校验等通用逻辑见 {@link ImageStorage}，文件位于 upload-dir/chat。
 */
@Component
public class ChatImageStorage extends ImageStorage {

    public ChatImageStorage(@Value("${unilink.upload-dir:data/uploads}") String uploadDir) {
        super(uploadDir, "chat", "聊天");
    }
}
