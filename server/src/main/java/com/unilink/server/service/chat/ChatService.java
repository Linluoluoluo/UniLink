package com.unilink.server.service.chat;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.unilink.server.chat.ChatErrorCode;
import com.unilink.server.chat.ChatRateLimitException;
import com.unilink.server.common.BizException;
import com.unilink.server.common.ErrorCode;
import com.unilink.server.common.TimeZones;
import com.unilink.server.common.UserContext;
import com.unilink.server.dto.chat.ChatDtos.AdminBlockVO;
import com.unilink.server.dto.chat.ChatDtos.AdminConversationVO;
import com.unilink.server.dto.chat.ChatDtos.AdminFriendVO;
import com.unilink.server.dto.chat.ChatDtos.BlockVO;
import com.unilink.server.dto.chat.ChatDtos.ConversationDetailVO;
import com.unilink.server.dto.chat.ChatDtos.ConversationItemVO;
import com.unilink.server.dto.chat.ChatDtos.FriendRequestVO;
import com.unilink.server.dto.chat.ChatDtos.FriendVO;
import com.unilink.server.dto.chat.ChatDtos.MessagePageVO;
import com.unilink.server.dto.chat.ChatDtos.MessageVO;
import com.unilink.server.dto.chat.ChatDtos.PageVO;
import com.unilink.server.dto.chat.ChatDtos.SendLimitVO;
import com.unilink.server.dto.chat.ChatDtos.SendResultVO;
import com.unilink.server.dto.chat.ChatDtos.UserBriefVO;
import com.unilink.server.entity.chat.ChatModels.BlockRow;
import com.unilink.server.entity.chat.ChatModels.ConversationListRow;
import com.unilink.server.entity.chat.ChatModels.ConversationRow;
import com.unilink.server.entity.chat.ChatModels.FriendRequestRow;
import com.unilink.server.entity.chat.ChatModels.FriendshipRow;
import com.unilink.server.entity.chat.ChatModels.IceRow;
import com.unilink.server.entity.chat.ChatModels.MessageRow;
import com.unilink.server.entity.chat.ChatModels.Peer;
import com.unilink.server.mapper.SchoolMapper;
import com.unilink.server.mapper.chat.ChatMapper;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ChatService {

    private static final Logger log = LoggerFactory.getLogger(ChatService.class);
    private static final int MAX_TOPICS = 6;
    private static final List<String> GENERIC_TOPICS = List.of(
            "最近校园里有什么新鲜事？",
            "有没有想一起试试的小计划？",
            "你一般喜欢在校园哪个角落待着？");
    private static final Map<String, String> CATEGORIES = Map.of(
            "meal", "吃饭",
            "sport", "运动",
            "study", "自习",
            "carpool", "拼车",
            "show", "演出",
            "other", "其他");

    private final ChatMapper mapper;
    private final SchoolMapper schools;
    private final ObjectMapper json;
    private final ChatNotifier notifier;
    private final Clock clock;
    @Autowired private ChatFlowService flow;
    @Autowired private com.unilink.server.mapper.chat.ChatFlowMapper delivery;

    @Autowired
    public ChatService(ChatMapper mapper, SchoolMapper schools, ObjectMapper json, ChatNotifier notifier) {
        this(mapper, schools, json, notifier, Clock.system(TimeZones.SHANGHAI));
    }

    ChatService(ChatMapper mapper, SchoolMapper schools, ObjectMapper json, ChatNotifier notifier, Clock clock) {
        this.mapper = mapper;
        this.schools = schools;
        this.json = json;
        this.notifier = notifier;
        this.clock = clock;
    }

    public void bindSocketUser(Long userId) {
        Peer user = mapper.userById(userId);
        if (user == null || user.getSchoolId() == null || !"approved".equals(user.getAuthStatus())) {
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }
        UserContext.set(user.getId(), user.getSchoolId(), user.getRole(), user.getAuthStatus());
    }

    public List<UserBriefVO> searchUsers(String keyword) {
        long schoolId = school();
        String cleaned = cleanKeyword(keyword);
        return mapper.search(schoolId, me(), cleaned, 20).stream().map(this::brief).toList();
    }

    @Transactional
    public FriendRequestVO requestFriend(Long peerUserId) {
        long schoolId = school();
        Peer peer = peerOrThrow(schoolId, peerUserId);
        long self = me();
        ensureNotBlocked(schoolId, self, peer.getId(), "你与对方存在拉黑关系，无法添加好友");
        if (activeFriend(schoolId, self, peer.getId())) {
            throw new BizException(ChatErrorCode.ALREADY_FRIENDS);
        }
        if (mapper.pending(schoolId, self, peer.getId()) != null) {
            throw new BizException(ChatErrorCode.REQUEST_PENDING);
        }
        if (mapper.pending(schoolId, peer.getId(), self) != null) {
            throw new BizException(ChatErrorCode.INCOMING_PENDING);
        }
        LocalDateTime now = now();
        long id = IdWorker.getId();
        mapper.insertRequest(id, schoolId, self, peer.getId(), now);
        return new FriendRequestVO(sid(id), sid(peer.getId()), peer.getNickname(), "pending", now);
    }

    public PageVO<FriendRequestVO> listRequests(String box, int page, int size) {
        long schoolId = school();
        if (!"incoming".equals(box) && !"outgoing".equals(box)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "未知申请列表");
        }
        page(page, size);
        long self = me();
        List<FriendRequestVO> items = mapper.requests(schoolId, self, box, offset(page, size), size).stream()
                .map(row -> new FriendRequestVO(sid(row.getId()), sid(peerOf(row, box)), row.getPeerNickname(),
                        row.getStatus(), row.getCreatedAt()))
                .toList();
        return new PageVO<>(items, mapper.requestCount(schoolId, self, box), page, size);
    }

    @Transactional
    public FriendVO accept(Long requestId) {
        long schoolId = school();
        FriendRequestRow row = requireIncoming(schoolId, requestId);
        ensureNotBlocked(schoolId, row.getToUserId(), row.getFromUserId(), "你与对方存在拉黑关系，无法添加好友");
        activate(schoolId, row.getFromUserId(), row.getToUserId());
        mapper.setRequestStatus(schoolId, row.getId(), "accepted", now());
        Peer peer = mapper.peer(schoolId, row.getFromUserId());
        return new FriendVO(sid(row.getFromUserId()), peer == null ? "同学" : peer.getNickname(), now());
    }

    @Transactional
    public void reject(Long requestId) {
        long schoolId = school();
        FriendRequestRow row = requireIncoming(schoolId, requestId);
        mapper.setRequestStatus(schoolId, row.getId(), "rejected", now());
    }

    public PageVO<FriendVO> listFriends(int page, int size) {
        long schoolId = school();
        page(page, size);
        long self = me();
        List<FriendVO> items = mapper.friends(schoolId, self, offset(page, size), size).stream()
                .map(row -> new FriendVO(sid(row.getPeerId()), row.getPeerNickname(), row.getUpdatedAt()))
                .toList();
        return new PageVO<>(items, mapper.friendCount(schoolId, self), page, size);
    }

    @Transactional
    public void deleteFriend(Long peerUserId) {
        long schoolId = school();
        peerOrThrow(schoolId, peerUserId);
        FriendshipRow row = mapper.lockFriendship(schoolId, low(me(), peerUserId), high(me(), peerUserId));
        if (row == null || !"active".equals(row.getStatus())) {
            throw new BizException(ChatErrorCode.NOT_FRIEND);
        }
        mapper.setFriendshipStatus(schoolId, row.getId(), "dissolved", now());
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
        dissolve(schoolId, self, peer.getId());
        mapper.rejectPendingBetween(schoolId, self, peer.getId(), now);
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
            items.add(new ConversationItemVO(sid(row.getId()), sid(peerId), row.getPeerNickname(),
                    activeFriend(schoolId, self, peerId), blockedByMe, blockedByPeer,
                    row.getLastContent(), row.getLastAt()));
        }
        return new PageVO<>(items, mapper.conversationCount(schoolId, self), page, size);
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
            java.util.Collections.reverse(rows);
        }
        return new MessagePageVO(rows.stream().map(this::message).toList(), hasMore);
    }

    @Transactional
    public SendResultVO send(Long conversationId, String content) { return send(conversationId,content,null); }

    @Transactional
    public SendResultVO send(Long conversationId, String content,String clientId) {
        long schoolId = school();
        ConversationRow conversation = requireMember(schoolId, conversationId, true);
        String clean=normalize(content);
        if(clientId!=null) {
            if(!clientId.matches("[A-Za-z0-9_-]{8,80}")) throw new BizException(ErrorCode.BAD_REQUEST,"消息标识不合法");
            MessageRow previous=delivery.delivered(schoolId,me(),clientId);
            if(previous!=null) {
                if(!conversationId.equals(previous.getConversationId()) || !clean.equals(previous.getContent())) throw new BizException(ErrorCode.BAD_REQUEST,"消息标识与原内容不一致");
                return new SendResultVO(message(previous),limitOf(schoolId,conversationId,me(),peerId(conversation,me()),activeFriend(schoolId,me(),peerId(conversation,me()))),List.of());
            }
        }
        SendResultVO result=doSend(schoolId,conversation,clean);
        if(clientId!=null) delivery.client(schoolId,Long.parseLong(result.message().id()),clientId);
        return result;
    }

    @Transactional
    public SendResultVO sendTopic(Long conversationId, String topic) {
        long schoolId = school();
        ConversationRow conversation = requireMember(schoolId, conversationId, true);
        if (mapper.messageCount(schoolId, conversation.getId()) > 0) {
            throw new BizException(ChatErrorCode.TOPIC_INVALID);
        }
        if (!visibleTopics(schoolId, conversation).contains(topic)) {
            throw new BizException(ChatErrorCode.TOPIC_INVALID);
        }
        return doSend(schoolId, conversation, topic);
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
        mapper.insertMessage(messageId, schoolId, conversation.getId(), senderId, clean, now);
        mapper.touchConversation(schoolId, conversation.getId(), now);
        Peer senderPeer = mapper.peer(schoolId, senderId);
        MessageVO message = new MessageVO(sid(messageId), sid(conversation.getId()), sid(senderId),
                senderPeer == null ? "同学" : senderPeer.getNickname(), clean, now);
        notifier.notifyUser(recipientId, "message", message);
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
        java.util.Collections.reverse(rows);
        return new MessagePageVO(rows.stream().map(this::message).toList(), false);
    }

    public PageVO<AdminFriendVO> adminFriends(Long schoolId, int page, int size) {
        requireSchool(schoolId);
        page(page, size);
        List<AdminFriendVO> items = mapper.adminFriends(schoolId, offset(page, size), size).stream()
                .map(row -> new AdminFriendVO(sid(row.getId()), sid(row.getUserLow()), row.getLowNickname(),
                        sid(row.getUserHigh()), row.getHighNickname(), row.getStatus(), row.getUpdatedAt()))
                .toList();
        return new PageVO<>(items, mapper.adminFriendCount(schoolId), page, size);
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

    private SendResultVO doSend(long schoolId, ConversationRow conversation, String content) {
        long self = me();
        long peer = peerId(conversation, self);
        if (mapper.blockEither(schoolId, self, peer) > 0) {
            throw new BizException(ChatErrorCode.BLOCKED);
        }
        boolean friend = activeFriend(schoolId, self, peer);
        SendLimitVO limit = limitOf(schoolId, conversation.getId(), self, peer, friend);
        if (!limit.allowed()) {
            throw new ChatRateLimitException(limit);
        }
        flow.beforeSend(schoolId,conversation.getId(),self,peer,friend);
        LocalDateTime now = now();
        long messageId = IdWorker.getId();
        mapper.insertMessage(messageId, schoolId, conversation.getId(), self, content, now);
        mapper.touchConversation(schoolId, conversation.getId(), now);
        Peer selfPeer = mapper.peer(schoolId, self);
        MessageVO message = new MessageVO(sid(messageId), sid(conversation.getId()), sid(self),
                selfPeer == null ? "我" : selfPeer.getNickname(), content, now);
        notifier.notifyUser(peer, "message", message);
        notifier.notifyUser(self, "message", message);
        SendLimitVO next = limitOf(schoolId, conversation.getId(), self, peer, friend);
        List<String> topics = mapper.messageCount(schoolId, conversation.getId()) > 0
                ? List.of()
                : visibleTopics(schoolId, conversation);
        return new SendResultVO(message, next, topics);
    }

    private SendLimitVO limitOf(long schoolId, long conversationId, long self, long peer, boolean friend) {
        return new SendLimitVO(flow.allowed(schoolId,conversationId,self,friend),0,friend);
    }

    private ConversationDetailVO detailOf(long schoolId, ConversationRow conversation, Peer peer) {
        long self = me();
        boolean friend = activeFriend(schoolId, self, peer.getId());
        boolean blockedByMe = mapper.findBlock(schoolId, self, peer.getId()) != null;
        boolean blockedByPeer = mapper.findBlock(schoolId, peer.getId(), self) != null;
        SendLimitVO limit = (blockedByMe || blockedByPeer)
                ? new SendLimitVO(false, 0, friend)
                : limitOf(schoolId, conversation.getId(), self, peer.getId(), friend);
        return new ConversationDetailVO(sid(conversation.getId()), sid(peer.getId()), peer.getNickname(), friend,
                blockedByMe, blockedByPeer, limit, visibleTopics(schoolId, conversation));
    }

    private List<String> visibleTopics(long schoolId, ConversationRow conversation) {
        if (mapper.messageCount(schoolId, conversation.getId()) > 0) {
            return List.of();
        }
        IceRow existing = mapper.ice(schoolId, conversation.getId());
        if (existing != null) {
            return readTopics(existing.getTopics());
        }
        List<String> topics = buildTopics(schoolId, conversation.getUserLow(), conversation.getUserHigh());
        try {
            mapper.insertIce(IdWorker.getId(), schoolId, conversation.getId(), writeTopics(topics), now());
        } catch (DuplicateKeyException e) {
            IceRow raced = mapper.ice(schoolId, conversation.getId());
            if (raced == null) {
                throw new IllegalStateException("icebreaker insert failed", e);
            }
            return readTopics(raced.getTopics());
        }
        return topics;
    }

    private List<String> buildTopics(long schoolId, long userLow, long userHigh) {
        List<String> topics = new ArrayList<>();
        for (String title : mapper.sharedBuddyTitles(schoolId, userLow, userHigh)) {
            if (title != null && !title.isBlank()) {
                topics.add("我们一起参加过「" + title.trim() + "」");
            }
        }
        for (String category : mapper.sharedCategories(schoolId, userLow, userHigh)) {
            String label = CATEGORIES.get(category);
            if (label != null) {
                topics.add("我们都参加过" + label + "类搭子");
            }
        }
        Peer left = mapper.peer(schoolId, userLow);
        Peer right = mapper.peer(schoolId, userHigh);
        if (left != null && right != null) {
            addPlace(topics, left.getCollege(), right.getCollege());
            addPlace(topics, left.getAcademy(), right.getAcademy());
            addMajor(topics, left.getMajor(), right.getMajor());
        }
        if (topics.isEmpty()) {
            topics.addAll(GENERIC_TOPICS);
        } else {
            topics.add(GENERIC_TOPICS.get(0));
        }
        if (topics.size() > MAX_TOPICS) {
            return List.copyOf(topics.subList(0, MAX_TOPICS));
        }
        return List.copyOf(topics);
    }

    private void addPlace(List<String> topics, String mine, String theirs) {
        String shared = sharedText(mine, theirs);
        if (shared != null) {
            topics.add("我们都在" + shared);
        }
    }

    private void addMajor(List<String> topics, String mine, String theirs) {
        String shared = sharedText(mine, theirs);
        if (shared != null) {
            topics.add("我们的专业都是" + shared);
        }
    }

    private String sharedText(String mine, String theirs) {
        if (mine == null || theirs == null) {
            return null;
        }
        String left = mine.trim();
        String right = theirs.trim();
        if (left.isEmpty() || !left.equals(right)) {
            return null;
        }
        return left;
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

    private void activate(long schoolId, long userA, long userB) {
        long userLow = low(userA, userB);
        long userHigh = high(userA, userB);
        FriendshipRow row = mapper.lockFriendship(schoolId, userLow, userHigh);
        if (row == null) {
            mapper.insertFriendship(IdWorker.getId(), schoolId, userLow, userHigh, "active", now());
            return;
        }
        if (!"active".equals(row.getStatus())) {
            mapper.setFriendshipStatus(schoolId, row.getId(), "active", now());
        }
    }

    private void dissolve(long schoolId, long userA, long userB) {
        FriendshipRow row = mapper.lockFriendship(schoolId, low(userA, userB), high(userA, userB));
        if (row != null && "active".equals(row.getStatus())) {
            mapper.setFriendshipStatus(schoolId, row.getId(), "dissolved", now());
        }
    }

    private boolean activeFriend(long schoolId, long userA, long userB) {
        FriendshipRow row = mapper.findFriendship(schoolId, low(userA, userB), high(userA, userB));
        return row != null && "active".equals(row.getStatus());
    }

    private void ensureNotBlocked(long schoolId, long userA, long userB, String message) {
        if (mapper.blockEither(schoolId, userA, userB) > 0) {
            throw new BizException(ChatErrorCode.BLOCKED, message);
        }
    }

    private FriendRequestRow requireIncoming(long schoolId, Long requestId) {
        FriendRequestRow row = mapper.lockRequest(schoolId, requestId);
        if (row == null || !Long.valueOf(me()).equals(row.getToUserId()) || !"pending".equals(row.getStatus())) {
            throw new BizException(ChatErrorCode.REQUEST_CLOSED);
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

    private long peerId(ConversationRow conversation, long self) {
        return conversation.getUserLow() == self ? conversation.getUserHigh() : conversation.getUserLow();
    }

    private long peerOf(FriendRequestRow row, String box) {
        return "incoming".equals(box) ? row.getFromUserId() : row.getToUserId();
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

    private UserBriefVO brief(Peer peer) {
        return new UserBriefVO(sid(peer.getId()), peer.getNickname(), peer.getCollege(), peer.getAcademy(), peer.getMajor());
    }

    private MessageVO message(MessageRow row) {
        return new MessageVO(sid(row.getId()), sid(row.getConversationId()), sid(row.getSenderId()),
                row.getSenderNickname(), row.getContent(), row.getCreatedAt());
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

    private String cleanKeyword(String keyword) {
        if (keyword == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "请输入 1 到 32 个字的昵称");
        }
        String cleaned = keyword.trim().replace("%", "").replace("_", "").replace("\\", "");
        if (cleaned.isEmpty() || cleaned.length() > 32) {
            throw new BizException(ErrorCode.BAD_REQUEST, "请输入 1 到 32 个字的昵称");
        }
        return cleaned;
    }

    private List<String> readTopics(String text) {
        try {
            List<String> topics = json.readValue(text, new TypeReference<List<String>>() {
            });
            return topics == null ? List.of() : List.copyOf(topics);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("icebreaker topics invalid", e);
        }
    }

    private String writeTopics(List<String> topics) {
        try {
            return json.writeValueAsString(topics);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("icebreaker topics invalid", e);
        }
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
