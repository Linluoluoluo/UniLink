package com.unilink.server.service.chat;

public interface ChatNotifier {

    void notifyUser(Long userId, String type, Object data);
}
