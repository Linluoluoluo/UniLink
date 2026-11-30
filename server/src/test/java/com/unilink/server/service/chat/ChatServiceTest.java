package com.unilink.server.service.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.unilink.server.chat.ChatErrorCode;
import com.unilink.server.chat.ChatRateLimitException;
import com.unilink.server.common.BizException;
import com.unilink.server.common.ErrorCode;
import com.unilink.server.common.TimeZones;
import com.unilink.server.common.UserContext;
import com.unilink.server.controller.chat.ChatExceptionAdvice;
import com.unilink.server.dto.chat.ChatDtos.ConversationItemVO;
import com.unilink.server.dto.chat.ChatDtos.SendLimitVO;
import com.unilink.server.dto.chat.ChatDtos.SendResultVO;
import com.unilink.server.dto.chat.ChatDtos.UnreadVO;
import com.unilink.server.entity.School;
import com.unilink.server.entity.chat.ChatModels.AdminBlockRow;
import com.unilink.server.entity.chat.ChatModels.AdminConversationRow;
import com.unilink.server.entity.chat.ChatModels.BlockItemRow;
import com.unilink.server.entity.chat.ChatModels.BlockRow;
import com.unilink.server.entity.chat.ChatModels.ConversationListRow;
import com.unilink.server.entity.chat.ChatModels.ConversationRow;
import com.unilink.server.entity.chat.ChatModels.MessageRow;
import com.unilink.server.entity.chat.ChatModels.Peer;
import com.unilink.server.entity.chat.ConversationGate;
import com.unilink.server.mapper.SchoolMapper;
import com.unilink.server.mapper.activity.ActivityMapper;
import com.unilink.server.mapper.chat.ChatFlowMapper;
import com.unilink.server.mapper.chat.ChatMapper;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

class ChatServiceTest {

    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0x10, 'J', 'F', 'I', 'F'};

    @TempDir
    Path uploads;

    private MemoryChatMapper mapper;
    private ChatNotifier notifier;
    private AdjustableClock clock;
    private ChatService service;
    private ChatFlowService flow;

    @BeforeEach
    void setup() {
        mapper = new MemoryChatMapper();
        notifier = mock(ChatNotifier.class);
        clock = new AdjustableClock(Instant.parse("2026-10-09T02:00:00Z"), TimeZones.SHANGHAI);
        SchoolMapper schools = mock(SchoolMapper.class);
        School school = new School();
        school.setId(1L);
        when(schools.selectById(1L)).thenReturn(school);
        when(schools.selectById(2L)).thenReturn(school);
        service = new ChatService(mapper, schools, notifier, clock);

        ChatFlowMapper flowMapper = mock(ChatFlowMapper.class);
        Map<Long, ConversationGate> gates = mapper.gates;
        when(flowMapper.gate(anyLong(), anyLong())).thenAnswer(inv -> gates.computeIfAbsent(inv.getArgument(1), id -> {
            ConversationRow c = mapper.findById(inv.getArgument(0), id);
            ConversationGate g = new ConversationGate();
            g.setId(id);
            g.setUserLow(c.getUserLow());
            g.setUserHigh(c.getUserHigh());
            g.setRequestState(ChatFlowService.NEW);
            return g;
        }));
        doAnswer(inv -> {
            ConversationGate g = gates.get((Long) inv.getArgument(1));
            g.setRequestState(inv.getArgument(2));
            if (g.getInitiatorId() == null) {
                g.setInitiatorId(inv.getArgument(3));
            }
            return null;
        }).when(flowMapper).state(anyLong(), anyLong(), anyString(), anyLong());
        flow = new ChatFlowService(flowMapper, mapper, mock(ActivityMapper.class));
        ReflectionTestUtils.setField(service, "flow", flow);
        ReflectionTestUtils.setField(service, "delivery", flowMapper);
        ReflectionTestUtils.setField(service, "images", new ChatImageStorage(uploads.toString()));

        mapper.add(user(1L, 1L, "甲"));
        mapper.add(user(2L, 1L, "乙"));
        mapper.add(user(3L, 1L, "丙"));
        mapper.add(user(9L, 2L, "丁"));
        as(1L);
    }

    @AfterEach
    void clear() {
        UserContext.clear();
    }

    @Test
    void strangerSendsOnlyOneMessageUntilPeerRepliesOrAccepts() {
        long id = Long.parseLong(service.open(2L).id());
        service.send(id, "你好，想问下活动");
        assertThrows(ChatRateLimitException.class, () -> service.send(id, "重复"));
        clock.advance(Duration.ofHours(48));
        assertThrows(ChatRateLimitException.class, () -> service.send(id, "过期也不能重复"));
        SendLimitVO waiting = service.detail(id).sendLimit();
        assertFalse(waiting.allowed());
        assertEquals(ChatFlowService.PENDING, waiting.state());

        as(2L);
        service.send(id, "回复即视为接受");
        as(1L);
        service.send(id, "继续");
        SendResultVO next = service.send(id, "正常会话");
        assertTrue(next.sendLimit().allowed());
        assertTrue(next.sendLimit().imageAllowed());
        assertEquals(ChatFlowService.ACCEPTED, next.sendLimit().state());
    }

    @Test
    void rejectedStrangerCannotKeepSending() {
        long id = Long.parseLong(service.open(2L).id());
        service.send(id, "首次私聊");
        as(2L);
        flow.respond(id, "reject");
        as(1L);
        assertThrows(ChatRateLimitException.class, () -> service.send(id, "被拒后"));
        assertEquals(ChatFlowService.REJECTED, service.detail(id).sendLimit().state());
    }

    @Test
    void strangersCanOnlySendTextUntilAccepted() {
        long id = Long.parseLong(service.open(2L).id());
        String image = service.uploadImage(new MockMultipartFile("file", "a.jpg", "image/jpeg", JPEG)).imageUrl();
        assertFalse(service.detail(id).sendLimit().imageAllowed());
        BizException blocked = assertThrows(BizException.class, () -> service.send(id, null, image, null));
        assertEquals(ErrorCode.FORBIDDEN.getCode(), blocked.getCode());

        service.send(id, "先打个招呼");
        as(2L);
        assertThrows(BizException.class, () -> service.send(id, null, image, null));
        flow.respond(id, "accept");
        SendResultVO sent = service.send(id, null, image, null);
        assertEquals(ChatService.IMAGE_PREVIEW, sent.message().content());
        assertEquals(image, sent.message().imageUrl());
        assertEquals(image, service.messages(id, null, null, 30).items().get(1).imageUrl());
    }

    @Test
    void imageMessageMustReferenceUploadedFile() {
        long id = Long.parseLong(service.open(2L).id());
        service.send(id, "你好");
        as(2L);
        flow.respond(id, "accept");
        assertThrows(BizException.class,
                () -> service.send(id, null, "/chat/images/0123456789abcdef0123456789abcdef.jpg", null));
        assertThrows(BizException.class, () -> service.send(id, null, "../../application.yml", null));
    }

    @Test
    void unreadCountsFollowReadMarkers() {
        long id = Long.parseLong(service.open(2L).id());
        service.send(id, "第一条");
        assertEquals(0, service.unread().total());

        as(2L);
        assertEquals(1, service.unread().total());
        ConversationItemVO item = service.listConversations(1, 20).items().get(0);
        assertEquals(1, item.unreadCount());
        assertTrue(item.awaitingMyReply());
        UnreadVO afterRead = service.markRead(id, null);
        assertEquals(0, afterRead.total());
        verify(notifier).notifyUser(eq(2L), eq("unread"), eq(new UnreadVO(0)));
        service.send(id, "回复");

        as(1L);
        assertEquals(1, service.unread().total());
        assertFalse(service.listConversations(1, 20).items().get(0).awaitingMyReply());
        service.send(id, "我回了就算读过");
        assertEquals(0, service.unread().total());
    }

    @Test
    void blockStopsBothSidesAndUnblockRestores() {
        long id = Long.parseLong(service.open(2L).id());
        service.send(id, "你好");
        as(2L);
        service.send(id, "你好呀");
        as(1L);
        service.block(2L);
        assertEquals(ChatErrorCode.BLOCKED.getCode(),
                assertThrows(BizException.class, () -> service.send(id, "拉黑后")).getCode());
        assertFalse(service.detail(id).sendLimit().allowed());
        as(2L);
        assertEquals(ChatErrorCode.BLOCKED.getCode(),
                assertThrows(BizException.class, () -> service.send(id, "被拉黑也发不出")).getCode());
        as(1L);
        service.unblock(2L);
        assertEquals("恢复", service.send(id, "恢复").message().content());
    }

    @Test
    void conversationListRecordsWhoBlockedWhomAndHidesEmptyConversations() {
        service.open(3L);
        long id = Long.parseLong(service.open(2L).id());
        service.send(id, "你好");
        service.block(2L);
        List<ConversationItemVO> mine = service.listConversations(1, 20).items();
        assertEquals(1, mine.size());
        assertTrue(mine.get(0).blockedByMe());
        assertFalse(mine.get(0).blockedByPeer());
        as(2L);
        ConversationItemVO theirs = service.listConversations(1, 20).items().get(0);
        assertFalse(theirs.blockedByMe());
        assertTrue(theirs.blockedByPeer());
    }

    @Test
    void crossSchoolConversationIsHidden() {
        String id = service.open(2L).id();
        as(9L);
        assertEquals(ChatErrorCode.CONVERSATION_NOT_FOUND.getCode(),
                assertThrows(BizException.class, () -> service.detail(Long.valueOf(id))).getCode());
        as(1L);
        assertEquals(ChatErrorCode.PEER_NOT_FOUND.getCode(),
                assertThrows(BizException.class, () -> service.open(9L)).getCode());
        assertEquals(ChatErrorCode.SELF.getCode(),
                assertThrows(BizException.class, () -> service.open(1L)).getCode());
    }

    @Test
    void unverifiedUserCannotUseChat() {
        UserContext.set(1L, 1L, "user", "pending");
        assertEquals(ErrorCode.FORBIDDEN.getCode(),
                assertThrows(BizException.class, () -> service.listConversations(1, 20)).getCode());
    }

    @Test
    void successfulSendPushesBothParticipantsAndPeerUnread() {
        long id = Long.parseLong(service.open(2L).id());
        service.send(id, "你好");
        verify(notifier, times(1)).notifyUser(eq(2L), eq("message"), any());
        verify(notifier, times(1)).notifyUser(eq(1L), eq("message"), any());
        verify(notifier).notifyUser(eq(2L), eq("unread"), eq(new UnreadVO(1)));
    }

    @Test
    void adminCanInspectSchoolRecordsOnly() {
        service.block(3L);
        long id = Long.parseLong(service.open(2L).id());
        service.send(id, "你好");
        assertEquals(1, service.adminBlocks(1L, 1, 20).total());
        assertEquals(1, service.adminConversations(1L, 1, 20).total());
        assertNull(service.adminMessages(1L, id, 20).items().get(0).imageUrl());
        assertEquals(ErrorCode.NOT_FOUND.getCode(),
                assertThrows(BizException.class, () -> service.adminConversations(99L, 1, 20)).getCode());
    }

    @Test
    void rateLimitResponseCarriesGateState() {
        SendLimitVO limit = new SendLimitVO(false, false, ChatFlowService.PENDING);
        var body = new ChatExceptionAdvice().handle(new ChatRateLimitException(limit));
        assertEquals(ChatErrorCode.RATE_LIMIT.getCode(), body.getCode());
        assertEquals("陌生人只能先发一条，等对方确认后才能继续聊", body.getMsg());
        assertEquals(ChatFlowService.PENDING, body.getData().state());
    }

    private void as(long userId) {
        Peer user = mapper.userById(userId);
        UserContext.set(user.getId(), user.getSchoolId(), "user", user.getAuthStatus());
    }

    private Peer user(long id, long schoolId, String nickname) {
        Peer peer = new Peer();
        peer.setId(id);
        peer.setSchoolId(schoolId);
        peer.setNickname(nickname);
        peer.setAuthStatus("approved");
        peer.setRole("user");
        return peer;
    }

    static final class AdjustableClock extends Clock {
        private final ZoneId zone;
        private Instant current;

        AdjustableClock(Instant current, ZoneId zone) {
            this.current = current;
            this.zone = zone;
        }

        void advance(Duration duration) {
            current = current.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return zone;
        }

        @Override
        public Clock withZone(ZoneId zoneId) {
            return new AdjustableClock(current, zoneId);
        }

        @Override
        public Instant instant() {
            return current;
        }
    }

    /** 内存版 ChatMapper，按 SQL 语义模拟会话、消息、已读位置与拉黑。 */
    static final class MemoryChatMapper implements ChatMapper {
        final List<Peer> users = new ArrayList<>();
        final List<BlockRow> blocks = new ArrayList<>();
        final List<LocalDateTime> blockTimes = new ArrayList<>();
        final List<ConversationRow> conversations = new ArrayList<>();
        final List<MessageRow> messages = new ArrayList<>();
        /** 会话的陌生人确认状态（真实 SQL 从 conversation 表同一行读出）。 */
        final Map<Long, ConversationGate> gates = new HashMap<>();

        void add(Peer peer) {
            users.add(peer);
        }

        @Override
        public Peer userById(Long id) {
            return users.stream().filter(user -> user.getId().equals(id)).findFirst().orElse(null);
        }

        @Override
        public Peer peer(Long schoolId, Long id) {
            Peer user = userById(id);
            return user != null && schoolId.equals(user.getSchoolId()) ? user : null;
        }

        @Override
        public BlockRow findBlock(Long schoolId, Long blockerId, Long blockedId) {
            return blocks.stream()
                    .filter(row -> blockerId.equals(row.getBlockerId()) && blockedId.equals(row.getBlockedId()))
                    .findFirst().orElse(null);
        }

        @Override
        public long blockEither(Long schoolId, Long userA, Long userB) {
            return (findBlock(schoolId, userA, userB) == null ? 0 : 1) + (findBlock(schoolId, userB, userA) == null ? 0 : 1);
        }

        @Override
        public int insertBlock(Long id, Long schoolId, Long blockerId, Long blockedId, LocalDateTime now) {
            BlockRow row = new BlockRow();
            row.setId(id);
            row.setBlockerId(blockerId);
            row.setBlockedId(blockedId);
            blocks.add(row);
            blockTimes.add(now);
            return 1;
        }

        @Override
        public int deleteBlock(Long schoolId, Long blockerId, Long blockedId) {
            for (int index = 0; index < blocks.size(); index++) {
                BlockRow row = blocks.get(index);
                if (blockerId.equals(row.getBlockerId()) && blockedId.equals(row.getBlockedId())) {
                    blocks.remove(index);
                    blockTimes.remove(index);
                    return 1;
                }
            }
            return 0;
        }

        @Override
        public List<BlockItemRow> blocks(Long schoolId, Long userId, int offset, int limit) {
            List<BlockItemRow> rows = new ArrayList<>();
            for (int index = blocks.size() - 1; index >= 0; index--) {
                BlockRow row = blocks.get(index);
                if (!userId.equals(row.getBlockerId())) {
                    continue;
                }
                BlockItemRow item = new BlockItemRow();
                item.setId(row.getId());
                item.setPeerId(row.getBlockedId());
                item.setPeerNickname(userById(row.getBlockedId()).getNickname());
                item.setCreatedAt(blockTimes.get(index));
                rows.add(item);
            }
            return slice(rows, offset, limit);
        }

        @Override
        public long blockCount(Long schoolId, Long userId) {
            return blocks(schoolId, userId, 0, Integer.MAX_VALUE).size();
        }

        @Override
        public ConversationRow lockPair(Long schoolId, Long userLow, Long userHigh) {
            return conversations.stream()
                    .filter(row -> schoolId.equals(row.getSchoolId()) && userLow.equals(row.getUserLow())
                            && userHigh.equals(row.getUserHigh()))
                    .findFirst().orElse(null);
        }

        @Override
        public ConversationRow lockById(Long schoolId, Long id) {
            return findById(schoolId, id);
        }

        @Override
        public ConversationRow findById(Long schoolId, Long id) {
            return conversations.stream().filter(row -> schoolId.equals(row.getSchoolId()) && id.equals(row.getId()))
                    .findFirst().orElse(null);
        }

        @Override
        public int insertConversation(Long id, Long schoolId, Long userLow, Long userHigh, LocalDateTime now) {
            ConversationRow row = new ConversationRow();
            row.setId(id);
            row.setSchoolId(schoolId);
            row.setUserLow(userLow);
            row.setUserHigh(userHigh);
            row.setLowReadId(0L);
            row.setHighReadId(0L);
            row.setCreatedAt(now);
            row.setUpdatedAt(now);
            conversations.add(row);
            return 1;
        }

        @Override
        public int touchConversation(Long schoolId, Long id, LocalDateTime now) {
            ConversationRow row = findById(schoolId, id);
            if (row == null) {
                return 0;
            }
            row.setUpdatedAt(now);
            return 1;
        }

        @Override
        public List<ConversationListRow> conversations(Long schoolId, Long userId, int offset, int limit) {
            List<ConversationListRow> rows = visible(schoolId, userId).stream()
                    .map(row -> {
                        long peerId = userId.equals(row.getUserLow()) ? row.getUserHigh() : row.getUserLow();
                        MessageRow last = lastMessage(row.getId());
                        ConversationListRow item = new ConversationListRow();
                        item.setId(row.getId());
                        item.setPeerId(peerId);
                        item.setPeerNickname(userById(peerId).getNickname());
                        item.setLastContent(last.getContent());
                        item.setLastAt(last.getCreatedAt());
                        item.setUnreadCount(unreadIn(row, userId));
                        ConversationGate gate = gates.get(row.getId());
                        if (gate != null) {
                            item.setRequestState(gate.getRequestState());
                            item.setInitiatorId(gate.getInitiatorId());
                        }
                        return item;
                    }).toList();
            return slice(rows, offset, limit);
        }

        @Override
        public long visibleConversationCount(Long schoolId, Long userId) {
            return visible(schoolId, userId).size();
        }

        @Override
        public long unreadTotal(Long schoolId, Long userId) {
            return conversations.stream()
                    .filter(row -> schoolId.equals(row.getSchoolId()))
                    .filter(row -> userId.equals(row.getUserLow()) || userId.equals(row.getUserHigh()))
                    .mapToLong(row -> unreadIn(row, userId)).sum();
        }

        @Override
        public int markLowRead(Long schoolId, Long id, Long messageId) {
            ConversationRow row = findById(schoolId, id);
            row.setLowReadId(Math.max(row.getLowReadId(), messageId));
            return 1;
        }

        @Override
        public int markHighRead(Long schoolId, Long id, Long messageId) {
            ConversationRow row = findById(schoolId, id);
            row.setHighReadId(Math.max(row.getHighReadId(), messageId));
            return 1;
        }

        @Override
        public long latestMessageId(Long schoolId, Long conversationId) {
            MessageRow last = lastMessage(conversationId);
            return last == null ? 0 : last.getId();
        }

        @Override
        public int insertMessage(Long id, Long schoolId, Long conversationId, Long senderId, String content,
                String imageUrl, LocalDateTime now) {
            MessageRow row = new MessageRow();
            row.setId(id);
            row.setConversationId(conversationId);
            row.setSenderId(senderId);
            row.setContent(content);
            row.setImageUrl(imageUrl);
            row.setCreatedAt(now);
            Peer sender = userById(senderId);
            row.setSenderNickname(sender == null ? "同学" : sender.getNickname());
            messages.add(row);
            return 1;
        }

        @Override
        public List<MessageRow> messages(Long schoolId, Long conversationId, Long beforeId, Long afterId, int limit) {
            return messages.stream()
                    .filter(row -> conversationId.equals(row.getConversationId()))
                    .filter(row -> beforeId == null || row.getId() < beforeId)
                    .filter(row -> afterId == null || row.getId() > afterId)
                    .sorted(afterId == null
                            ? Comparator.comparing(MessageRow::getId).reversed()
                            : Comparator.comparing(MessageRow::getId))
                    .limit(limit)
                    .toList();
        }

        @Override
        public List<AdminConversationRow> adminConversations(Long schoolId, int offset, int limit) {
            List<AdminConversationRow> rows = conversations.stream()
                    .filter(row -> schoolId.equals(row.getSchoolId()))
                    .map(row -> {
                        AdminConversationRow item = new AdminConversationRow();
                        item.setId(row.getId());
                        item.setLowNickname(userById(row.getUserLow()).getNickname());
                        item.setHighNickname(userById(row.getUserHigh()).getNickname());
                        item.setMessageCount(messages.stream().filter(m -> row.getId().equals(m.getConversationId())).count());
                        return item;
                    }).toList();
            return slice(rows, offset, limit);
        }

        @Override
        public long adminConversationCount(Long schoolId) {
            return conversations.stream().filter(row -> schoolId.equals(row.getSchoolId())).count();
        }

        @Override
        public List<AdminBlockRow> adminBlocks(Long schoolId, int offset, int limit) {
            List<AdminBlockRow> rows = new ArrayList<>();
            for (int index = blocks.size() - 1; index >= 0; index--) {
                BlockRow row = blocks.get(index);
                AdminBlockRow item = new AdminBlockRow();
                item.setId(row.getId());
                item.setBlockerId(row.getBlockerId());
                item.setBlockedId(row.getBlockedId());
                item.setBlockerNickname(userById(row.getBlockerId()).getNickname());
                item.setBlockedNickname(userById(row.getBlockedId()).getNickname());
                item.setCreatedAt(blockTimes.get(index));
                rows.add(item);
            }
            return slice(rows, offset, limit);
        }

        @Override
        public long adminBlockCount(Long schoolId) {
            return blocks.size();
        }

        private List<ConversationRow> visible(Long schoolId, Long userId) {
            return conversations.stream()
                    .filter(row -> schoolId.equals(row.getSchoolId()))
                    .filter(row -> userId.equals(row.getUserLow()) || userId.equals(row.getUserHigh()))
                    .filter(row -> lastMessage(row.getId()) != null)
                    .sorted(Comparator.comparing(ConversationRow::getUpdatedAt).reversed()
                            .thenComparing(Comparator.comparing(ConversationRow::getId).reversed()))
                    .toList();
        }

        private long unreadIn(ConversationRow row, Long userId) {
            long readId = Objects.equals(userId, row.getUserLow()) ? row.getLowReadId() : row.getHighReadId();
            return messages.stream()
                    .filter(m -> row.getId().equals(m.getConversationId()) && !userId.equals(m.getSenderId()))
                    .filter(m -> m.getId() > readId)
                    .count();
        }

        private MessageRow lastMessage(Long conversationId) {
            return messages.stream().filter(row -> conversationId.equals(row.getConversationId()))
                    .max(Comparator.comparing(MessageRow::getId)).orElse(null);
        }

        private <T> List<T> slice(List<T> rows, int offset, int limit) {
            if (offset >= rows.size()) {
                return List.of();
            }
            return List.copyOf(rows.subList(offset, Math.min(rows.size(), offset + limit)));
        }
    }
}
