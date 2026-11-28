package com.unilink.server.service.chat;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.websocket.Session;
import java.io.IOException;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class ChatHub implements ChatNotifier {

    private static final Logger log = LoggerFactory.getLogger(ChatHub.class);

    private final ObjectMapper json;
    private final ConcurrentMap<Long, Set<Session>> online = new ConcurrentHashMap<>();

    public ChatHub(ObjectMapper json) {
        this.json = json;
    }

    public void register(Long userId, Session session) {
        online.computeIfAbsent(userId, id -> ConcurrentHashMap.newKeySet()).add(session);
        session.getUserProperties().put("userId", userId);
    }

    public void unregister(Session session) {
        Object userId = session.getUserProperties().get("userId");
        if (!(userId instanceof Long id)) {
            return;
        }
        Set<Session> group = online.get(id);
        if (group == null) {
            return;
        }
        group.remove(session);
        if (group.isEmpty()) {
            online.remove(id, group);
        }
    }

    @Override
    public void notifyUser(Long userId, String type, Object data) {
        if(org.springframework.transaction.support.TransactionSynchronizationManager.isSynchronizationActive()) {
            org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(new org.springframework.transaction.support.TransactionSynchronization() {
                @Override public void afterCommit() { deliver(userId,type,data); }
            });
        } else deliver(userId,type,data);
    }

    private void deliver(Long userId,String type,Object data) {
        Set<Session> group = online.get(userId);
        if (group == null || group.isEmpty()) {
            return;
        }
        String payload;
        try {
            payload = json.writeValueAsString(new Envelope(type, data));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("chat push serialize failed", e);
        }
        for (Session session : List.copyOf(group)) {
            if (!session.isOpen()) {
                group.remove(session);
                continue;
            }
            try {
                synchronized (session) {
                    session.getBasicRemote().sendText(payload);
                }
            } catch (IOException e) {
                log.warn("chat push failed, drop session", e);
                group.remove(session);
            }
        }
    }

    public record Envelope(String type, Object data) {
    }
}
