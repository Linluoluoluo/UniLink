package com.unilink.server.service.chat;
import static org.mockito.ArgumentMatchers.*;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.unilink.server.chat.ChatErrorCode;
import com.unilink.server.chat.ChatRateLimitException;
import com.unilink.server.common.BizException;
import com.unilink.server.common.ErrorCode;
import com.unilink.server.common.TimeZones;
import com.unilink.server.common.UserContext;
import com.unilink.server.controller.chat.ChatExceptionAdvice;
import com.unilink.server.dto.chat.ChatDtos.ConversationDetailVO;
import com.unilink.server.dto.chat.ChatDtos.SendLimitVO;
import com.unilink.server.dto.chat.ChatDtos.SendResultVO;
import com.unilink.server.entity.School;
import com.unilink.server.entity.chat.ChatModels.AdminBlockRow;
import com.unilink.server.entity.chat.ChatModels.AdminConversationRow;
import com.unilink.server.entity.chat.ChatModels.AdminFriendRow;
import com.unilink.server.entity.chat.ChatModels.BlockItemRow;
import com.unilink.server.entity.chat.ChatModels.BlockRow;
import com.unilink.server.entity.chat.ChatModels.ConversationListRow;
import com.unilink.server.entity.chat.ChatModels.ConversationRow;
import com.unilink.server.entity.chat.ChatModels.FriendItemRow;
import com.unilink.server.entity.chat.ChatModels.FriendRequestRow;
import com.unilink.server.entity.chat.ChatModels.FriendshipRow;
import com.unilink.server.entity.chat.ChatModels.IceRow;
import com.unilink.server.entity.chat.ChatModels.MessageRow;
import com.unilink.server.entity.chat.ChatModels.Peer;
import com.unilink.server.mapper.SchoolMapper;
import com.unilink.server.mapper.chat.ChatMapper;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ChatServiceTest {

    private MemoryChatMapper mapper;
    private ChatNotifier notifier;
    private AdjustableClock clock;
    private ChatService service;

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
        service = new ChatService(mapper, schools, new ObjectMapper(), notifier, clock);
        var flowMapper=mock(com.unilink.server.mapper.chat.ChatFlowMapper.class);
        java.util.Map<Long,com.unilink.server.entity.chat.ConversationGate> gates=new java.util.HashMap<>();
        when(flowMapper.gate(anyLong(),anyLong())).thenAnswer(inv -> gates.computeIfAbsent(inv.getArgument(1),id -> {
            var c=mapper.findById(inv.getArgument(0),id);var g=new com.unilink.server.entity.chat.ConversationGate();
            g.setId(id);g.setUserLow(c.getUserLow());g.setUserHigh(c.getUserHigh());g.setRequestState("new");return g;
        }));
        org.mockito.Mockito.doAnswer(inv -> {var g=gates.get((Long)inv.getArgument(1));g.setRequestState(inv.getArgument(2));if(g.getInitiatorId()==null)g.setInitiatorId(inv.getArgument(3));return null;}).when(flowMapper).state(anyLong(),anyLong(),anyString(),anyLong());
        var flow=new ChatFlowService(flowMapper,mapper,mock(com.unilink.server.service.activity.ActivityService.class),mock(com.unilink.server.mapper.activity.ActivityMapper.class));
        org.springframework.test.util.ReflectionTestUtils.setField(service,"flow",flow);
        org.springframework.test.util.ReflectionTestUtils.setField(service,"delivery",flowMapper);

        mapper.add(user(1L, 1L, "甲", "计算机学院", "树人书院", "软件工程"));
        mapper.add(user(2L, 1L, "乙", "计算机学院", "树人书院", "软件工程"));
        mapper.add(user(3L, 1L, "丙", "文学院", null, null));
        mapper.add(user(9L, 2L, "丁", "计算机学院", null, null));
        as(1L);
    }

    @AfterEach
    void clear() {
        UserContext.clear();
    }

    @Test
    void pendingConsultationNeverReopensJustBecauseTimePassed() {
        var c=service.open(2L);long id=Long.parseLong(c.id());service.send(id,"首次咨询");
        assertThrows(ChatRateLimitException.class,()->service.send(id,"重复"));clock.advance(Duration.ofHours(48));
        assertThrows(ChatRateLimitException.class,()->service.send(id,"过期仍不可重复"));as(2L);service.send(id,"回复");
        as(1L);service.send(id,"继续");service.send(id,"正常会话");
    }

    @Test
    void waitingConsultationHasNoMisleadingCountdown() {
        var c=service.open(2L);long id=Long.parseLong(c.id());service.send(id,"首次咨询");
        assertFalse(service.detail(id).sendLimit().allowed());assertEquals(0,service.detail(id).sendLimit().retryAfterSeconds());
    }

    @Test
    void friendsCanSendWithoutLimitAndDeleteDissolvesBothSides() {
        service.requestFriend(2L);
        as(2L);
        service.accept(Long.valueOf(service.listRequests("incoming", 1, 20).items().get(0).id()));
        as(1L);
        ConversationDetailVO opened = service.open(2L);
        assertTrue(opened.friend());
        service.send(Long.valueOf(opened.id()), "1");
        service.send(Long.valueOf(opened.id()), "2");
        service.send(Long.valueOf(opened.id()), "3");
        service.deleteFriend(2L);
        assertEquals(0, service.listFriends(1, 20).total());
        as(2L);
        assertEquals(0, service.listFriends(1, 20).total());
        as(1L);
        assertFalse(service.detail(Long.valueOf(opened.id())).friend());
        assertEquals("已有会话继续交流", service.send(Long.valueOf(opened.id()), "已有会话继续交流").message().content());
    }

    @Test
    void blockDissolvesFriendshipAndUnblockDoesNotRestoreIt() {
        service.requestFriend(2L);
        as(2L);
        var incoming = service.listRequests("incoming", 1, 20).items().get(0);
        service.accept(Long.valueOf(incoming.id()));
        as(1L);
        service.block(2L);
        assertEquals(0, service.listFriends(1, 20).total());
        ConversationDetailVO opened = service.open(2L);
        assertEquals(ChatErrorCode.BLOCKED.getCode(),
                assertThrows(BizException.class, () -> service.send(Long.valueOf(opened.id()), "拉黑后")).getCode());
        as(2L);
        assertEquals(0, service.listFriends(1, 20).total());
        assertEquals(ChatErrorCode.BLOCKED.getCode(),
                assertThrows(BizException.class, () -> service.send(Long.valueOf(opened.id()), "被拉黑也发不出")).getCode());
        as(1L);
        service.unblock(2L);
        assertEquals(0, service.listFriends(1, 20).total());
        as(2L);
        service.requestFriend(1L);
        as(1L);
        assertEquals(0, service.listFriends(1, 20).total());
        service.accept(Long.valueOf(service.listRequests("incoming", 1, 20).items().get(0).id()));
        assertEquals(1, service.listFriends(1, 20).total());
    }

    @Test
    void conversationListRecordsWhoBlockedWhom() {
        service.open(2L);
        service.block(2L);
        var mine = service.listConversations(1, 20).items().get(0);
        assertTrue(mine.blockedByMe());
        assertFalse(mine.blockedByPeer());
        as(2L);
        var theirs = service.listConversations(1, 20).items().get(0);
        assertFalse(theirs.blockedByMe());
        assertTrue(theirs.blockedByPeer());
        service.block(1L);
        var both = service.listConversations(1, 20).items().get(0);
        assertTrue(both.blockedByMe());
        assertTrue(both.blockedByPeer());
    }

    @Test
    void blockCancelsPendingRequest() {
        var request = service.requestFriend(3L);
        as(3L);
        service.block(1L);
        assertEquals(ChatErrorCode.REQUEST_CLOSED.getCode(),
                assertThrows(BizException.class, () -> service.accept(Long.valueOf(request.id()))).getCode());
    }

    @Test
    void icebreakerUsesSharedSignalsAndHidesAfterFirstMessage() {
        mapper.titles.add("夜跑");
        mapper.categories.add("study");
        ConversationDetailVO opened = service.open(2L);
        assertTrue(opened.topics().stream().anyMatch(topic -> topic.contains("夜跑")));
        assertTrue(opened.topics().stream().anyMatch(topic -> topic.contains("自习")));
        assertTrue(opened.topics().stream().anyMatch(topic -> topic.contains("计算机学院")));
        assertTrue(opened.topics().stream().anyMatch(topic -> topic.contains("树人书院")));
        assertTrue(opened.topics().stream().anyMatch(topic -> topic.contains("软件工程")));
        assertTrue(opened.topics().contains("最近校园里有什么新鲜事？"));
        String topic = opened.topics().get(0);
        SendResultVO sent = service.sendTopic(Long.valueOf(opened.id()), topic);
        assertEquals(topic, sent.message().content());
        assertTrue(sent.topics().isEmpty());
        assertTrue(service.detail(Long.valueOf(opened.id())).topics().isEmpty());
        assertEquals(ChatErrorCode.TOPIC_INVALID.getCode(),
                assertThrows(BizException.class, () -> service.sendTopic(Long.valueOf(opened.id()), topic)).getCode());
        assertEquals(1, mapper.ices.size());
    }

    @Test
    void icebreakerFallsBackToGenericTopics() {
        List<String> topics = service.open(3L).topics();
        assertEquals(List.of(
                "最近校园里有什么新鲜事？",
                "有没有想一起试试的小计划？",
                "你一般喜欢在校园哪个角落待着？"), topics);
    }

    @Test
    void crossSchoolConversationIsHidden() {
        String id = service.open(2L).id();
        as(9L);
        assertEquals(ChatErrorCode.CONVERSATION_NOT_FOUND.getCode(),
                assertThrows(BizException.class, () -> service.detail(Long.valueOf(id))).getCode());
        as(1L);
        assertEquals(ChatErrorCode.PEER_NOT_FOUND.getCode(),
                assertThrows(BizException.class, () -> service.requestFriend(9L)).getCode());
    }

    @Test
    void unverifiedUserCannotUseChat() {
        UserContext.set(1L, 1L, "user", "pending");
        assertEquals(ErrorCode.FORBIDDEN.getCode(),
                assertThrows(BizException.class, () -> service.listConversations(1, 20)).getCode());
    }

    @Test
    void friendRequestRules() {
        assertEquals(ChatErrorCode.SELF.getCode(),
                assertThrows(BizException.class, () -> service.requestFriend(1L)).getCode());
        service.requestFriend(2L);
        assertEquals(ChatErrorCode.REQUEST_PENDING.getCode(),
                assertThrows(BizException.class, () -> service.requestFriend(2L)).getCode());
        as(2L);
        assertEquals(ChatErrorCode.INCOMING_PENDING.getCode(),
                assertThrows(BizException.class, () -> service.requestFriend(1L)).getCode());
        service.accept(Long.valueOf(service.listRequests("incoming", 1, 20).items().get(0).id()));
        assertEquals(ChatErrorCode.ALREADY_FRIENDS.getCode(),
                assertThrows(BizException.class, () -> service.requestFriend(1L)).getCode());
    }

    @Test
    void successfulSendPushesBothParticipants() {
        ConversationDetailVO opened = service.open(2L);
        service.send(Long.valueOf(opened.id()), "你好");
        verify(notifier, times(1)).notifyUser(eq(2L), eq("message"), any());
        verify(notifier, times(1)).notifyUser(eq(1L), eq("message"), any());
    }

    @Test
    void adminCanInspectSchoolRecordsOnly() {
        service.requestFriend(2L);
        as(2L);
        service.accept(Long.valueOf(service.listRequests("incoming", 1, 20).items().get(0).id()));
        as(1L);
        service.block(3L);
        service.open(2L);
        assertEquals(1, service.adminFriends(1L, 1, 20).total());
        assertEquals(1, service.adminBlocks(1L, 1, 20).total());
        assertEquals(1, service.adminConversations(1L, 1, 20).total());
        assertEquals(ErrorCode.NOT_FOUND.getCode(),
                assertThrows(BizException.class, () -> service.adminConversations(99L, 1, 20)).getCode());
    }

    @Test
    void rateLimitResponseCarriesRetrySeconds() {
        SendLimitVO limit = new SendLimitVO(false, 90, false);
        var body = new ChatExceptionAdvice().handle(new ChatRateLimitException(limit));
        assertEquals(ChatErrorCode.RATE_LIMIT.getCode(), body.getCode());
        assertEquals("咨询待回应或已拒绝，暂时不能继续发送", body.getMsg());
        assertEquals(90, body.getData().retryAfterSeconds());
    }

    private void as(long userId) {
        Peer user = mapper.userById(userId);
        UserContext.set(user.getId(), user.getSchoolId(), "user", user.getAuthStatus());
    }

    private Peer user(long id, long schoolId, String nickname, String college, String academy, String major) {
        Peer peer = new Peer();
        peer.setId(id);
        peer.setSchoolId(schoolId);
        peer.setNickname(nickname);
        peer.setCollege(college);
        peer.setAcademy(academy);
        peer.setMajor(major);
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

    static final class MemoryChatMapper implements ChatMapper {
        final List<Peer> users = new ArrayList<>();
        final List<FriendRequestRow> requests = new ArrayList<>();
        final List<FriendshipRow> friendships = new ArrayList<>();
        final List<BlockRow> blocks = new ArrayList<>();
        final List<LocalDateTime> blockTimes = new ArrayList<>();
        final List<ConversationRow> conversations = new ArrayList<>();
        final List<MessageRow> messages = new ArrayList<>();
        final List<IceRow> ices = new ArrayList<>();
        final List<String> titles = new ArrayList<>();
        final List<String> categories = new ArrayList<>();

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
        public List<Peer> search(Long schoolId, Long selfId, String keyword, int limit) {
            return users.stream()
                    .filter(user -> schoolId.equals(user.getSchoolId()) && "approved".equals(user.getAuthStatus()))
                    .filter(user -> !user.getId().equals(selfId) && user.getNickname().contains(keyword))
                    .limit(limit)
                    .toList();
        }

        @Override
        public FriendRequestRow pending(Long schoolId, Long fromUserId, Long toUserId) {
            return requests.stream()
                    .filter(row -> schoolId.equals(row.getSchoolId()) && "pending".equals(row.getStatus()))
                    .filter(row -> fromUserId.equals(row.getFromUserId()) && toUserId.equals(row.getToUserId()))
                    .reduce((left, right) -> right)
                    .orElse(null);
        }

        @Override
        public int insertRequest(Long id, Long schoolId, Long fromUserId, Long toUserId, LocalDateTime now) {
            FriendRequestRow row = new FriendRequestRow();
            row.setId(id);
            row.setSchoolId(schoolId);
            row.setFromUserId(fromUserId);
            row.setToUserId(toUserId);
            row.setStatus("pending");
            row.setCreatedAt(now);
            requests.add(row);
            return 1;
        }

        @Override
        public FriendRequestRow lockRequest(Long schoolId, Long id) {
            return requests.stream().filter(row -> schoolId.equals(row.getSchoolId()) && id.equals(row.getId()))
                    .findFirst().orElse(null);
        }

        @Override
        public int setRequestStatus(Long schoolId, Long id, String status, LocalDateTime now) {
            FriendRequestRow row = lockRequest(schoolId, id);
            if (row == null || !"pending".equals(row.getStatus())) {
                return 0;
            }
            row.setStatus(status);
            return 1;
        }

        @Override
        public int rejectPendingBetween(Long schoolId, Long userA, Long userB, LocalDateTime now) {
            int count = 0;
            for (FriendRequestRow row : requests) {
                boolean pair = (userA.equals(row.getFromUserId()) && userB.equals(row.getToUserId()))
                        || (userB.equals(row.getFromUserId()) && userA.equals(row.getToUserId()));
                if (schoolId.equals(row.getSchoolId()) && "pending".equals(row.getStatus()) && pair) {
                    row.setStatus("rejected");
                    count++;
                }
            }
            return count;
        }

        @Override
        public List<FriendRequestRow> requests(Long schoolId, Long userId, String box, int offset, int limit) {
            List<FriendRequestRow> rows = requests.stream()
                    .filter(row -> schoolId.equals(row.getSchoolId()))
                    .filter(row -> "incoming".equals(box) ? userId.equals(row.getToUserId()) : userId.equals(row.getFromUserId()))
                    .sorted(Comparator.comparing(FriendRequestRow::getId).reversed())
                    .map(row -> copyRequest(row, box))
                    .toList();
            return slice(rows, offset, limit);
        }

        @Override
        public long requestCount(Long schoolId, Long userId, String box) {
            return requests(schoolId, userId, box, 0, Integer.MAX_VALUE).size();
        }

        @Override
        public FriendshipRow findFriendship(Long schoolId, Long userLow, Long userHigh) {
            return friendships.stream()
                    .filter(row -> schoolId.equals(row.getSchoolId()) && userLow.equals(row.getUserLow())
                            && userHigh.equals(row.getUserHigh()))
                    .findFirst().orElse(null);
        }

        @Override
        public FriendshipRow lockFriendship(Long schoolId, Long userLow, Long userHigh) {
            return findFriendship(schoolId, userLow, userHigh);
        }

        @Override
        public int insertFriendship(Long id, Long schoolId, Long userLow, Long userHigh, String status, LocalDateTime now) {
            FriendshipRow row = new FriendshipRow();
            row.setId(id);
            row.setSchoolId(schoolId);
            row.setUserLow(userLow);
            row.setUserHigh(userHigh);
            row.setStatus(status);
            row.setUpdatedAt(now);
            friendships.add(row);
            return 1;
        }

        @Override
        public int setFriendshipStatus(Long schoolId, Long id, String status, LocalDateTime now) {
            for (FriendshipRow row : friendships) {
                if (schoolId.equals(row.getSchoolId()) && id.equals(row.getId())) {
                    row.setStatus(status);
                    row.setUpdatedAt(now);
                    return 1;
                }
            }
            return 0;
        }

        @Override
        public List<FriendItemRow> friends(Long schoolId, Long userId, int offset, int limit) {
            List<FriendItemRow> rows = friendships.stream()
                    .filter(row -> schoolId.equals(row.getSchoolId()) && "active".equals(row.getStatus()))
                    .filter(row -> userId.equals(row.getUserLow()) || userId.equals(row.getUserHigh()))
                    .sorted(Comparator.comparing(FriendshipRow::getUpdatedAt).reversed()
                            .thenComparing(Comparator.comparing(FriendshipRow::getId).reversed()))
                    .map(row -> {
                        long peerId = userId.equals(row.getUserLow()) ? row.getUserHigh() : row.getUserLow();
                        FriendItemRow item = new FriendItemRow();
                        item.setPeerId(peerId);
                        item.setPeerNickname(userById(peerId).getNickname());
                        item.setUpdatedAt(row.getUpdatedAt());
                        return item;
                    }).toList();
            return slice(rows, offset, limit);
        }

        @Override
        public long friendCount(Long schoolId, Long userId) {
            return friends(schoolId, userId, 0, Integer.MAX_VALUE).size();
        }

        @Override
        public BlockRow findBlock(Long schoolId, Long blockerId, Long blockedId) {
            for (BlockRow row : blocks) {
                if (blockerId.equals(row.getBlockerId()) && blockedId.equals(row.getBlockedId())) {
                    return row;
                }
            }
            return null;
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
            List<ConversationListRow> rows = conversations.stream()
                    .filter(row -> schoolId.equals(row.getSchoolId()))
                    .filter(row -> userId.equals(row.getUserLow()) || userId.equals(row.getUserHigh()))
                    .sorted(Comparator.comparing(ConversationRow::getUpdatedAt).reversed()
                            .thenComparing(Comparator.comparing(ConversationRow::getId).reversed()))
                    .map(row -> {
                        long peerId = userId.equals(row.getUserLow()) ? row.getUserHigh() : row.getUserLow();
                        MessageRow last = lastMessage(row.getId());
                        ConversationListRow item = new ConversationListRow();
                        item.setId(row.getId());
                        item.setPeerId(peerId);
                        item.setPeerNickname(userById(peerId).getNickname());
                        if (last != null) {
                            item.setLastContent(last.getContent());
                            item.setLastAt(last.getCreatedAt());
                        }
                        return item;
                    }).toList();
            return slice(rows, offset, limit);
        }

        @Override
        public long conversationCount(Long schoolId, Long userId) {
            return conversations(schoolId, userId, 0, Integer.MAX_VALUE).size();
        }

        @Override
        public int insertMessage(Long id, Long schoolId, Long conversationId, Long senderId, String content, LocalDateTime now) {
            MessageRow row = new MessageRow();
            row.setId(id);
            row.setConversationId(conversationId);
            row.setSenderId(senderId);
            row.setContent(content);
            row.setCreatedAt(now);
            Peer sender = userById(senderId);
            row.setSenderNickname(sender == null ? "同学" : sender.getNickname());
            messages.add(row);
            return 1;
        }

        @Override
        public MessageRow lastOwn(Long schoolId, Long conversationId, Long senderId) {
            return messages.stream()
                    .filter(row -> conversationId.equals(row.getConversationId()) && senderId.equals(row.getSenderId()))
                    .max(Comparator.comparing(MessageRow::getId))
                    .orElse(null);
        }

        @Override
        public long repliesAfter(Long schoolId, Long conversationId, Long senderId, Long afterId) {
            return messages.stream()
                    .filter(row -> conversationId.equals(row.getConversationId()) && senderId.equals(row.getSenderId()))
                    .filter(row -> row.getId() > afterId)
                    .count();
        }

        @Override
        public long messageCount(Long schoolId, Long conversationId) {
            return messages.stream().filter(row -> conversationId.equals(row.getConversationId())).count();
        }

        @Override
        public List<MessageRow> messages(Long schoolId, Long conversationId, Long beforeId, Long afterId, int limit) {
            List<MessageRow> rows = messages.stream()
                    .filter(row -> conversationId.equals(row.getConversationId()))
                    .filter(row -> beforeId == null || row.getId() < beforeId)
                    .filter(row -> afterId == null || row.getId() > afterId)
                    .sorted(afterId == null
                            ? Comparator.comparing(MessageRow::getId).reversed()
                            : Comparator.comparing(MessageRow::getId))
                    .limit(limit)
                    .toList();
            return rows;
        }

        @Override
        public IceRow ice(Long schoolId, Long conversationId) {
            return ices.stream().filter(row -> conversationId.equals(row.getConversationId())).findFirst().orElse(null);
        }

        @Override
        public int insertIce(Long id, Long schoolId, Long conversationId, String topics, LocalDateTime now) {
            IceRow row = new IceRow();
            row.setId(id);
            row.setConversationId(conversationId);
            row.setTopics(topics);
            ices.add(row);
            return 1;
        }

        @Override
        public List<String> sharedBuddyTitles(Long schoolId, Long userA, Long userB) {
            return List.copyOf(titles);
        }

        @Override
        public List<String> sharedCategories(Long schoolId, Long userA, Long userB) {
            return List.copyOf(categories);
        }

        @Override
        public List<AdminConversationRow> adminConversations(Long schoolId, int offset, int limit) {
            List<AdminConversationRow> rows = conversations.stream()
                    .filter(row -> schoolId.equals(row.getSchoolId()))
                    .sorted(Comparator.comparing(ConversationRow::getUpdatedAt).reversed())
                    .map(row -> {
                        AdminConversationRow item = new AdminConversationRow();
                        item.setId(row.getId());
                        item.setLowNickname(userById(row.getUserLow()).getNickname());
                        item.setHighNickname(userById(row.getUserHigh()).getNickname());
                        item.setMessageCount(messageCount(schoolId, row.getId()));
                        MessageRow last = lastMessage(row.getId());
                        if (last != null) {
                            item.setLastContent(last.getContent());
                            item.setLastAt(last.getCreatedAt());
                        }
                        return item;
                    }).toList();
            return slice(rows, offset, limit);
        }

        @Override
        public long adminConversationCount(Long schoolId) {
            return conversations.stream().filter(row -> schoolId.equals(row.getSchoolId())).count();
        }

        @Override
        public List<AdminFriendRow> adminFriends(Long schoolId, int offset, int limit) {
            List<AdminFriendRow> rows = friendships.stream()
                    .filter(row -> schoolId.equals(row.getSchoolId()))
                    .sorted(Comparator.comparing(FriendshipRow::getUpdatedAt).reversed())
                    .map(row -> {
                        AdminFriendRow item = new AdminFriendRow();
                        item.setId(row.getId());
                        item.setUserLow(row.getUserLow());
                        item.setUserHigh(row.getUserHigh());
                        item.setLowNickname(userById(row.getUserLow()).getNickname());
                        item.setHighNickname(userById(row.getUserHigh()).getNickname());
                        item.setStatus(row.getStatus());
                        item.setUpdatedAt(row.getUpdatedAt());
                        return item;
                    }).toList();
            return slice(rows, offset, limit);
        }

        @Override
        public long adminFriendCount(Long schoolId) {
            return friendships.stream().filter(row -> schoolId.equals(row.getSchoolId())).count();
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

        private FriendRequestRow copyRequest(FriendRequestRow row, String box) {
            FriendRequestRow copy = new FriendRequestRow();
            copy.setId(row.getId());
            copy.setSchoolId(row.getSchoolId());
            copy.setFromUserId(row.getFromUserId());
            copy.setToUserId(row.getToUserId());
            copy.setStatus(row.getStatus());
            copy.setCreatedAt(row.getCreatedAt());
            long peerId = "incoming".equals(box) ? row.getFromUserId() : row.getToUserId();
            copy.setPeerNickname(userById(peerId).getNickname());
            return copy;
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
