package com.unilink.server.service.chat;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.unilink.server.chat.ChatErrorCode;
import com.unilink.server.chat.ChatRateLimitException;
import com.unilink.server.common.BizException;
import com.unilink.server.common.ErrorCode;
import com.unilink.server.common.TimeZones;
import com.unilink.server.common.UserContext;
import com.unilink.server.dto.chat.ChatDtos.AdminBlockVO;
import com.unilink.server.dto.chat.ChatDtos.AdminConversationVO;
import com.unilink.server.dto.chat.ChatDtos.BlockVO;
import com.unilink.server.dto.chat.ChatDtos.ConversationDetailVO;
import com.unilink.server.dto.chat.ChatDtos.ConversationItemVO;
import com.unilink.server.dto.chat.ChatDtos.ImageVO;
import com.unilink.server.dto.chat.ChatDtos.MessagePageVO;
import com.unilink.server.dto.chat.ChatDtos.MessageVO;
import com.unilink.server.dto.chat.ChatDtos.PageVO;
import com.unilink.server.dto.chat.ChatDtos.SendLimitVO;
import com.unilink.server.dto.chat.ChatDtos.SendResultVO;
import com.unilink.server.dto.chat.ChatDtos.UnreadVO;
import com.unilink.server.entity.chat.ChatModels.BlockRow;
import com.unilink.server.entity.chat.ChatModels.ConversationListRow;
import com.unilink.server.entity.chat.ChatModels.ConversationRow;
import com.unilink.server.entity.chat.ChatModels.MessageRow;
import com.unilink.server.entity.chat.ChatModels.Peer;
import com.unilink.server.entity.chat.ConversationGate;
import com.unilink.server.mapper.SchoolMapper;
import com.unilink.server.mapper.chat.ChatFlowMapper;
import com.unilink.server.mapper.chat.ChatMapper;
import com.unilink.server.service.UserModerationService;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/** 一对一私聊：陌生人先发一条、对方确认后互聊；支持拉黑、未读红点与图片消息。 */
@Service
public class ChatService {

    private static final Logger log = LoggerFactory.getLogger(ChatService.class);
    static final String IMAGE_PREVIEW = "[图片]";
    static final String IMAGE_PATH = "/chat/images/";

    private final ChatMapper mapper;
    private final SchoolMapper schools;
    private final ChatNotifier notifier;
    private final Clock clock;
    @Autowired private ChatFlowService flow;
    @Autowired private ChatFlowMapper delivery;
    @Autowired private ChatImageStorage images;
    @Autowired(required = false) private UserModerationService moderation;

    @Autowired
    public ChatService(ChatMapper mapper, SchoolMapper schools, ChatNotifier notifier) {
        this(mapper, schools, notifier, Clock.system(TimeZones.SHANGHAI));
    }

    ChatService(ChatMapper mapper, SchoolMapper schools, ChatNotifier notifier, Clock clock) {
        this.mapper = mapper;
        this.schools = schools;
        this.notifier = notifier;
        this.clock = clock;
    }

    public void bindSocketUser(Long userId) {
        Peer user = mapper.userById(userId);
        if (user == null || user.getSchoolId() == null || !"approved".equals(user.getAuthStatus())) {
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }
        if (moderation != null) {
            moderation.requireNotBanned(userId);
        }
        UserContext.set(user.getId(), user.getSchoolId(), user.getRole(), user.getAuthStatus());
    }

    @Transactional
    public BlockVO block(Long peerUserId) {
        long schoolId = school();
        Peer peer = peerOrThrow(schoolId, peerUserId);
        long self = me();
        BlockRow existing = mapper.findBlock(schoolId, self, peer.getId());
        LocalDateTime now = now();
        long id = existing == null ? IdWorker.getId() : existing.getId();
        if (existing == null) {
            mapper.insertBlock(id, schoolId, self, peer.getId(), now);
        }
        return new BlockVO(sid(id), sid(peer.getId()), peer.getNickname(), existing == null ? now : null);
    }

    public PageVO<BlockVO> listBlocks(int page, int size) {
        long schoolId = school();
        page(page, size);
        long self = me();
        List<BlockVO> items = mapper.blocks(schoolId, self, offset(page, size), size).stream()
                .map(row -> new BlockVO(sid(row.getId()), sid(row.getPeerId()), row.getPeerNickname(), row.getCreatedAt()))
                .toList();
        return new PageVO<>(items, mapper.blockCount(schoolId, self), page, size);
    }

    @Transactional
    public void unblock(Long peerUserId) {
        long schoolId = school();
        peerOrThrow(schoolId, peerUserId);
        if (mapper.deleteBlock(schoolId, me(), peerUserId) == 0) {
            throw new BizException(ChatErrorCode.NOT_BLOCKED);
        }
    }

    @Transactional
    public ConversationDetailVO open(Long peerUserId) {
        long schoolId = school();
        Peer peer = peerOrThrow(schoolId, peerUserId);
        ConversationRow conversation = ensurePair(schoolId, low(me(), peer.getId()), high(me(), peer.getId()));
        return detailOf(schoolId, conversation, peer);
    }

    public PageVO<ConversationItemVO> listConversations(int page, int size) {
        long schoolId = school();
        page(page, size);
        long self = me();
        List<ConversationItemVO> items = new ArrayList<>();
        for (ConversationListRow row : mapper.conversations(schoolId, self, offset(page, size), size)) {
            long peerId = row.getPeerId();
            boolean blockedByMe = mapper.findBlock(schoolId, self, peerId) != null;
            boolean blockedByPeer = mapper.findBlock(schoolId, peerId, self) != null;
            boolean awaitingMyReply = ChatFlowService.PENDING.equals(row.getRequestState())
                    && row.getInitiatorId() != null && row.getInitiatorId() != self;
            items.add(new ConversationItemVO(sid(row.getId()), sid(peerId), row.getPeerNickname(), row.getPeerAvatar(),
                    blockedByMe, blockedByPeer, row.getRequestState(), awaitingMyReply,
                    row.getLastContent(), row.getLastAt(), row.getUnreadCount() == null ? 0 : Math.toIntExact(row.getUnreadCount())));
        }
        return new PageVO<>(items, mapper.visibleConversationCount(schoolId, self), page, size);
    }

    public UnreadVO unread() {
        long schoolId = school();
        return new UnreadVO(unreadTotal(schoolId, me()));
    }

    @Transactional
    public ConversationDetailVO detail(Long conversationId) {
        long schoolId = school();
        ConversationRow conversation = requireMember(schoolId, conversationId, false);
        return detailOf(schoolId, conversation, peerOrThrow(schoolId, peerId(conversation, me())));
    }

    public MessagePageVO messages(Long conversationId, Long beforeId, Long afterId, int limit) {
        long schoolId = school();
        if (beforeId != null && afterId != null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "beforeId 与 afterId 不能同时使用");
        }
        if (limit < 1 || limit > 50) {
            throw new BizException(ErrorCode.BAD_REQUEST, "limit 需为 1..50");
        }
        ConversationRow conversation = requireMember(schoolId, conversationId, false);
        List<MessageRow> rows = new ArrayList<>(mapper.messages(schoolId, conversation.getId(), beforeId, afterId, limit + 1));
        boolean hasMore = rows.size() > limit;
        if (hasMore) {
            rows = new ArrayList<>(rows.subList(0, limit));
        }
        if (afterId == null) {
            Collections.reverse(rows);
        }
        return new MessagePageVO(rows.stream().map(this::message).toList(), hasMore);
    }

    /** 把会话标记为已读到 messageId（为空则到最新一条），并推送新的未读总数。 */
    @Transactional
    public UnreadVO markRead(Long conversationId, Long messageId) {
        long schoolId = school();
        long self = me();
        ConversationRow conversation = requireMember(schoolId, conversationId, false);
        long latest = mapper.latestMessageId(schoolId, conversation.getId());
        long target = messageId == null ? latest : Math.min(messageId, latest);
        advanceRead(schoolId, conversation, self, target);
        UnreadVO unread = new UnreadVO(unreadTotal(schoolId, self));
        notifier.notifyUser(self, "unread", unread);
        return unread;
    }

    public ImageVO uploadImage(MultipartFile file) {
        school();
        return new ImageVO(IMAGE_PATH + images.store(file));
    }

    public ChatImageStorage.StoredImage image(String name) {
        return images.load(name);
    }

    @Transactional
    public SendResultVO send(Long conversationId, String content) {
        return send(conversationId, content, null, null);
    }

    @Transactional
    public SendResultVO send(Long conversationId, String content, String imageUrl, String clientId) {
        long schoolId = school();
        if (moderation != null) {
            moderation.requireCanSpeak(me());
        }
        ConversationRow conversation = requireMember(schoolId, conversationId, true);
        String imageName = imageName(imageUrl);
        String clean = imageName != null ? IMAGE_PREVIEW : normalize(content);
        if (clientId != null) {
            if (!clientId.matches("[A-Za-z0-9_-]{8,80}")) {
                throw new BizException(ErrorCode.BAD_REQUEST, "消息标识不合法");
            }
            MessageRow previous = delivery.delivered(schoolId, me(), clientId);
            if (previous != null) {
                if (!conversationId.equals(previous.getConversationId()) || !clean.equals(previous.getContent())) {
                    throw new BizException(ErrorCode.BAD_REQUEST, "消息标识与原内容不一致");
                }
                return new SendResultVO(message(previous), limitOf(schoolId, conversation, me()));
            }
        }
        SendResultVO result = doSend(schoolId, conversation, clean, imageName);
        if (clientId != null) {
            delivery.client(schoolId, Long.parseLong(result.message().id()), clientId);
        }
        return result;
    }

    @Transactional
    public void sendBuddyLeaveMessage(long schoolId, long senderId, long recipientId,
            Long postId, String postTitle, String postSummary, String content) {
        if (senderId == recipientId || mapper.blockEither(schoolId, senderId, recipientId) > 0) {
            return;
        }
        String clean = normalize(content);
        ConversationRow conversation = ensurePair(schoolId, low(senderId, recipientId), high(senderId, recipientId));
        if (flow != null) {
            flow.openForMember(schoolId, conversation.getId(), senderId, postId, postTitle, postSummary);
        }
        LocalDateTime now = now();
        long messageId = IdWorker.getId();
        mapper.insertMessage(messageId, schoolId, conversation.getId(), senderId, clean, null, now);
        mapper.touchConversation(schoolId, conversation.getId(), now);
        advanceRead(schoolId, conversation, senderId, messageId);
        Peer senderPeer = mapper.peer(schoolId, senderId);
        MessageVO message = new MessageVO(sid(messageId), sid(conversation.getId()), sid(senderId),
                senderPeer == null ? "同学" : senderPeer.getNickname(), clean, null, now);
        notifier.notifyUser(recipientId, "message", message);
        notifier.notifyUser(recipientId, "unread", new UnreadVO(unreadTotal(schoolId, recipientId)));
        notifier.notifyUser(senderId, "message", message);
    }

    public PageVO<AdminConversationVO> adminConversations(Long schoolId, int page, int size) {
        requireSchool(schoolId);
        page(page, size);
        List<AdminConversationVO> items = mapper.adminConversations(schoolId, offset(page, size), size).stream()
                .map(row -> new AdminConversationVO(sid(row.getId()), row.getLowNickname(), row.getHighNickname(),
                        row.getLastContent(), row.getLastAt(), row.getMessageCount() == null ? 0 : row.getMessageCount()))
                .toList();
        return new PageVO<>(items, mapper.adminConversationCount(schoolId), page, size);
    }

    public MessagePageVO adminMessages(Long schoolId, Long conversationId, int limit) {
        requireSchool(schoolId);
        if (limit < 1 || limit > 50) {
            throw new BizException(ErrorCode.BAD_REQUEST, "limit 需为 1..50");
        }
        if (mapper.findById(schoolId, conversationId) == null) {
            throw new BizException(ChatErrorCode.CONVERSATION_NOT_FOUND);
        }
        List<MessageRow> rows = new ArrayList<>(mapper.messages(schoolId, conversationId, null, null, limit));
        Collections.reverse(rows);
        return new MessagePageVO(rows.stream().map(this::message).toList(), false);
    }

    public PageVO<AdminBlockVO> adminBlocks(Long schoolId, int page, int size) {
        requireSchool(schoolId);
        page(page, size);
        List<AdminBlockVO> items = mapper.adminBlocks(schoolId, offset(page, size), size).stream()
                .map(row -> new AdminBlockVO(sid(row.getId()), sid(row.getBlockerId()), row.getBlockerNickname(),
                        sid(row.getBlockedId()), row.getBlockedNickname(), row.getCreatedAt()))
                .toList();
        return new PageVO<>(items, mapper.adminBlockCount(schoolId), page, size);
    }

    private SendResultVO doSend(long schoolId, ConversationRow conversation, String content, String imageName) {
        long self = me();
        long peer = peerId(conversation, self);
        if (mapper.blockEither(schoolId, self, peer) > 0) {
            throw new BizException(ChatErrorCode.BLOCKED);
        }
        ConversationGate gate = flow.gate(schoolId, conversation.getId());
        if (!flow.allowed(gate, self)) {
            throw new ChatRateLimitException(limitOf(schoolId, conversation, self));
        }
        flow.beforeSend(schoolId, conversation.getId(), self, imageName != null);
        LocalDateTime now = now();
        long messageId = IdWorker.getId();
        mapper.insertMessage(messageId, schoolId, conversation.getId(), self, content, imageName, now);
        mapper.touchConversation(schoolId, conversation.getId(), now);
        advanceRead(schoolId, conversation, self, messageId);
        Peer selfPeer = mapper.peer(schoolId, self);
        MessageVO message = new MessageVO(sid(messageId), sid(conversation.getId()), sid(self),
                selfPeer == null ? "我" : selfPeer.getNickname(), content, imageUrl(imageName), now);
        notifier.notifyUser(peer, "message", message);
        notifier.notifyUser(peer, "unread", new UnreadVO(unreadTotal(schoolId, peer)));
        notifier.notifyUser(self, "message", message);
        return new SendResultVO(message, limitOf(schoolId, conversation, self));
    }

    private int unreadTotal(long schoolId, long userId) {
        return (int) Math.min(Integer.MAX_VALUE, mapper.unreadTotal(schoolId, userId));
    }

    private void advanceRead(long schoolId, ConversationRow conversation, long user, long messageId) {
        if (messageId <= 0) {
            return;
        }
        if (conversation.getUserLow() == user) {
            mapper.markLowRead(schoolId, conversation.getId(), messageId);
        } else {
            mapper.markHighRead(schoolId, conversation.getId(), messageId);
        }
    }

    private SendLimitVO limitOf(long schoolId, ConversationRow conversation, long self) {
        ConversationGate gate = flow.gate(schoolId, conversation.getId());
        boolean blocked = mapper.blockEither(schoolId, self, peerId(conversation, self)) > 0;
        boolean allowed = !blocked && flow.allowed(gate, self);
        return new SendLimitVO(allowed, allowed && flow.imageAllowed(gate), gate.getRequestState());
    }

    private ConversationDetailVO detailOf(long schoolId, ConversationRow conversation, Peer peer) {
        long self = me();
        boolean blockedByMe = mapper.findBlock(schoolId, self, peer.getId()) != null;
        boolean blockedByPeer = mapper.findBlock(schoolId, peer.getId(), self) != null;
        return new ConversationDetailVO(sid(conversation.getId()), sid(peer.getId()), peer.getNickname(), peer.getAvatar(),
                blockedByMe, blockedByPeer, limitOf(schoolId, conversation, self));
    }

    private ConversationRow ensurePair(long schoolId, long userLow, long userHigh) {
        ConversationRow row = mapper.lockPair(schoolId, userLow, userHigh);
        if (row != null) {
            return row;
        }
        try {
            mapper.insertConversation(IdWorker.getId(), schoolId, userLow, userHigh, now());
        } catch (DuplicateKeyException e) {
            log.debug("conversation already created", e);
        }
        row = mapper.lockPair(schoolId, userLow, userHigh);
        if (row == null) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "会话创建失败");
        }
        return row;
    }

    private ConversationRow requireMember(long schoolId, Long conversationId, boolean lock) {
        ConversationRow row = lock ? mapper.lockById(schoolId, conversationId) : mapper.findById(schoolId, conversationId);
        if (row == null || (row.getUserLow() != me() && row.getUserHigh() != me())) {
            throw new BizException(ChatErrorCode.CONVERSATION_NOT_FOUND);
        }
        return row;
    }

    private String imageName(String imageUrl) {
        if (imageUrl == null || imageUrl.isBlank()) {
            return null;
        }
        String name = imageUrl.startsWith(IMAGE_PATH) ? imageUrl.substring(IMAGE_PATH.length()) : imageUrl;
        if (!images.exists(name)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "图片不存在，请重新上传");
        }
        return name;
    }

    private static String imageUrl(String imageName) {
        return imageName == null ? null : IMAGE_PATH + imageName;
    }

    private long peerId(ConversationRow conversation, long self) {
        return conversation.getUserLow() == self ? conversation.getUserHigh() : conversation.getUserLow();
    }

    private Peer peerOrThrow(long schoolId, Long peerUserId) {
        if (peerUserId == null || peerUserId == me()) {
            throw new BizException(ChatErrorCode.SELF);
        }
        Peer peer = mapper.peer(schoolId, peerUserId);
        if (peer == null || !"approved".equals(peer.getAuthStatus())) {
            throw new BizException(ChatErrorCode.PEER_NOT_FOUND);
        }
        return peer;
    }

    private MessageVO message(MessageRow row) {
        return new MessageVO(sid(row.getId()), sid(row.getConversationId()), sid(row.getSenderId()),
                row.getSenderNickname(), row.getContent(), imageUrl(row.getImageUrl()), row.getCreatedAt());
    }

    private String normalize(String content) {
        if (content == null) {
            throw new BizException(ChatErrorCode.CONTENT_INVALID);
        }
        String trimmed = content.trim();
        if (trimmed.isEmpty() || trimmed.length() > 500) {
            throw new BizException(ChatErrorCode.CONTENT_INVALID);
        }
        return trimmed;
    }

    private void requireSchool(Long schoolId) {
        if (schoolId == null || schoolId < 1 || schools.selectById(schoolId) == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "学校不存在");
        }
    }

    private void page(int page, int size) {
        if (page < 1 || page > 10000 || size < 1 || size > 50) {
            throw new BizException(ErrorCode.BAD_REQUEST, "page 需为 1..10000，pageSize 需为 1..50");
        }
    }

    private int offset(int page, int size) {
        return (page - 1) * size;
    }

    private long school() {
        me();
        if (!"approved".equals(UserContext.getAuthStatus())) {
            throw new BizException(ErrorCode.FORBIDDEN, "请先完成校园认证");
        }
        return UserContext.requireSchoolId();
    }

    private long me() {
        return UserContext.requireUserId();
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }

    private long low(long left, long right) {
        return Math.min(left, right);
    }

    private long high(long left, long right) {
        return Math.max(left, right);
    }

    private String sid(Long id) {
        return id == null ? null : id.toString();
    }
}
