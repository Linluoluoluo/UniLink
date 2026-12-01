package com.unilink.server.service.chat;

import com.unilink.server.common.BizException;
import com.unilink.server.common.ErrorCode;
import com.unilink.server.common.UserContext;
import com.unilink.server.entity.chat.ConversationGate;
import com.unilink.server.mapper.activity.ActivityMapper;
import com.unilink.server.mapper.chat.ChatFlowMapper;
import com.unilink.server.mapper.chat.ChatMapper;
import com.unilink.server.service.activity.ActivityService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 陌生人私聊确认：会话状态 new → pending（发起方已发一条）→ accepted（对方接受或回复）/ rejected。
 * pending 期间发起方不能再发；对方回复即视为接受。只有 accepted 后才能发图片。
 */
@Service
public class ChatFlowService {

    public static final String NEW = "new";
    public static final String PENDING = "pending";
    public static final String ACCEPTED = "accepted";
    public static final String REJECTED = "rejected";

    private final ChatFlowMapper mapper;
    private final ChatMapper chat;
    private final ActivityMapper notices;

    public ChatFlowService(ChatFlowMapper mapper, ChatMapper chat, ActivityMapper notices) {
        this.mapper = mapper;
        this.chat = chat;
        this.notices = notices;
    }

    public ConversationGate gate(long s, long id) {
        ConversationGate g = mapper.gate(s, id);
        if (g == null) {
            throw new BizException(ErrorCode.NOT_FOUND);
        }
        return g;
    }

    public boolean allowed(ConversationGate g, long user) {
        if (REJECTED.equals(g.getRequestState())) {
            return false;
        }
        return !PENDING.equals(g.getRequestState()) || g.getInitiatorId() == null || g.getInitiatorId() != user;
    }

    public boolean imageAllowed(ConversationGate g) {
        return ACCEPTED.equals(g.getRequestState());
    }

    public void beforeSend(long s, long id, long self, boolean image) {
        ConversationGate g = gate(s, id);
        if (!allowed(g, self)) {
            throw new BizException(ErrorCode.FORBIDDEN, REJECTED.equals(g.getRequestState())
                    ? "对方已拒绝私聊" : "陌生人只能先发一条，等对方确认后才能继续聊");
        }
        if (image && !imageAllowed(g)) {
            throw new BizException(ErrorCode.FORBIDDEN, "对方确认后才能发图片，陌生人仅能发文字");
        }
        if (PENDING.equals(g.getRequestState())) {
            mapper.state(s, id, ACCEPTED, self);
            notices.finish(s, "consultation", id, ActivityService.now());
        } else if (NEW.equals(g.getRequestState())) {
            mapper.state(s, id, PENDING, self);
        }
    }

    public ConversationGate detail(long id) {
        long s = ActivityService.school();
        ConversationGate g = mapper.gate(s, id);
        long me = UserContext.requireUserId();
        if (g == null || (g.getUserLow() != me && g.getUserHigh() != me)) {
            throw new BizException(ErrorCode.NOT_FOUND);
        }
        return g;
    }

    @Transactional
    public void attach(long id, long postId) {
        long s = ActivityService.school();
        ConversationGate g = detail(id);
        var p = mapper.post(s, postId);
        long me = UserContext.requireUserId();
        long peer = g.getUserLow() == me ? g.getUserHigh() : g.getUserLow();
        if (p == null || p.getAuthorId() != peer) {
            throw new BizException(ErrorCode.BAD_REQUEST, "咨询对象不是该活动发起人");
        }
        if (NEW.equals(g.getRequestState())) {
            mapper.attach(s, id, postId, p.getTitle(), p.getActivityTime() + " · " + p.getLocationText());
        }
    }

    @Transactional
    public void respond(long id, String action) {
        long s = ActivityService.school();
        chat.lockById(s, id);
        ConversationGate g = detail(id);
        long me = UserContext.requireUserId();
        if (g.getInitiatorId() == null || g.getInitiatorId() == me) {
            throw new BizException(ErrorCode.FORBIDDEN);
        }
        if (!PENDING.equals(g.getRequestState())) {
            return;
        }
        if (chat.blockEither(s, g.getUserLow(), g.getUserHigh()) > 0) {
            throw new BizException(ErrorCode.FORBIDDEN);
        }
        mapper.state(s, id, "accept".equals(action) ? ACCEPTED : REJECTED, me);
        notices.finish(s, "consultation", id, ActivityService.now());
    }

    /** 同伴邀约成员之间（如临期退局说明）直接开放会话，不走陌生人确认。 */
    public void openForMember(long s, long id, long senderId, Long postId, String title, String summary) {
        ConversationGate g = mapper.gate(s, id);
        if (g == null) {
            return;
        }
        if (NEW.equals(g.getRequestState()) && postId != null && title != null) {
            mapper.attach(s, id, postId, title, summary);
        }
        if (!ACCEPTED.equals(g.getRequestState())) {
            mapper.state(s, id, ACCEPTED, senderId);
            notices.finish(s, "consultation", id, ActivityService.now());
        }
    }
}
