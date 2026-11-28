package com.unilink.server.config;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.unilink.server.chat.ChatRateLimitException;
import com.unilink.server.common.BizException;
import com.unilink.server.common.ErrorCode;
import com.unilink.server.common.TokenUtil;
import com.unilink.server.common.UserContext;
import com.unilink.server.dto.chat.ChatDtos.SendLimitVO;
import com.unilink.server.dto.chat.ChatDtos.SendResultVO;
import com.unilink.server.dto.group.GroupDtos.GroupMessageVO;
import com.unilink.server.service.chat.ChatHub;
import com.unilink.server.service.chat.ChatService;
import com.unilink.server.service.group.GroupService;
import jakarta.websocket.CloseReason;
import jakarta.websocket.OnClose;
import jakarta.websocket.OnError;
import jakarta.websocket.OnMessage;
import jakarta.websocket.OnOpen;
import jakarta.websocket.Session;
import jakarta.websocket.server.ServerEndpoint;
import java.io.IOException;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
@ServerEndpoint(value = "/ws/chat", configurator = SpringEndpointConfigurator.class)
public class ChatEndpoint {

    private static final Logger log = LoggerFactory.getLogger(ChatEndpoint.class);

    private final ChatService chatService;
    private final GroupService groupService;
    private final ChatHub hub;
    private final ObjectMapper json;
    private final String secret;

    public ChatEndpoint(ChatService chatService, GroupService groupService, ChatHub hub, ObjectMapper json,
            @Value("${auth.token-secret}") String secret) {
        this.chatService = chatService;
        this.groupService = groupService;
        this.hub = hub;
        this.json = json;
        this.secret = secret;
    }

    @OnOpen
    public void onOpen(Session session) {
        List<String> tokens = session.getRequestParameterMap().get("token");
        String token = tokens == null || tokens.isEmpty() ? null : tokens.get(0);
        Long userId = TokenUtil.parseUserId(token, secret);
        if (userId == null) {
            closeQuietly(session);
            return;
        }
        try {
            chatService.bindSocketUser(userId);
        } catch (BizException exception) {
            log.debug("reject chat socket", exception);
            closeQuietly(session);
            return;
        } finally {
            UserContext.clear();
        }
        hub.register(userId, session);
    }

    @OnMessage
    public void onMessage(Session session, String text) {
        Object rawUserId = session.getUserProperties().get("userId");
        if (!(rawUserId instanceof Long userId) || text == null || text.length() > 4000) {
            return;
        }
        try {
            JsonNode node = json.readTree(text);
            String type = node.path("type").asText();
            if ("group-send".equals(type)) {
                chatService.bindSocketUser(userId);
                GroupMessageVO message = groupService.send(node.path("groupId").asLong(), node.path("content").asText(""),node.hasNonNull("clientId")?node.path("clientId").asText():null);
                reply(session, new GroupAck("group-ack", message));
                return;
            }
            if (!"send".equals(type)) {
                return;
            }
            chatService.bindSocketUser(userId);
            SendResultVO result = chatService.send(node.path("conversationId").asLong(), node.path("content").asText(""),node.hasNonNull("clientId")?node.path("clientId").asText():null);
            reply(session, new Ack("ack", result));
        } catch (JsonProcessingException exception) {
            reply(session, new ErrorEnvelope("error", ErrorCode.BAD_REQUEST.getCode(), "消息格式错误", null));
        } catch (ChatRateLimitException exception) {
            reply(session, new ErrorEnvelope("error", exception.code(), exception.getMessage(), exception.limit()));
        } catch (BizException exception) {
            reply(session, new ErrorEnvelope("error", exception.getCode(), exception.getMessage(), null));
        } catch (RuntimeException exception) {
            log.error("chat websocket send failed", exception);
            reply(session, new ErrorEnvelope("error", ErrorCode.INTERNAL_ERROR.getCode(),
                    ErrorCode.INTERNAL_ERROR.getMsg(), null));
        } finally {
            UserContext.clear();
        }
    }

    @OnClose
    public void onClose(Session session) {
        hub.unregister(session);
    }

    @OnError
    public void onError(Session session, Throwable error) {
        log.warn("chat websocket error", error);
        hub.unregister(session);
    }

    private void reply(Session session, Object payload) {
        try {
            synchronized (session) {
                session.getBasicRemote().sendText(json.writeValueAsString(payload));
            }
        } catch (IOException exception) {
            log.warn("chat socket reply failed", exception);
        }
    }

    private void closeQuietly(Session session) {
        try {
            session.close(new CloseReason(CloseReason.CloseCodes.VIOLATED_POLICY, "unauthorized"));
        } catch (IOException exception) {
            log.warn("close chat socket failed", exception);
        }
    }

    public record Ack(String type, SendResultVO data) {
    }

    public record GroupAck(String type, GroupMessageVO data) {
    }

    public record ErrorEnvelope(String type, int code, String msg, SendLimitVO data) {
    }
}
