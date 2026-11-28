package com.unilink.server.service.group;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.unilink.server.common.BizException;
import com.unilink.server.common.ErrorCode;
import com.unilink.server.common.TimeZones;
import com.unilink.server.common.UserContext;
import com.unilink.server.dto.group.GroupDtos.GroupDetailVO;
import com.unilink.server.entity.School;
import com.unilink.server.entity.group.GroupModels.AdminGroupRow;
import com.unilink.server.entity.group.GroupModels.BuddyPost;
import com.unilink.server.entity.group.GroupModels.GroupItemRow;
import com.unilink.server.entity.group.GroupModels.GroupRow;
import com.unilink.server.entity.group.GroupModels.MemberRow;
import com.unilink.server.entity.group.GroupModels.MessageRow;
import com.unilink.server.entity.group.GroupModels.Peer;
import com.unilink.server.group.GroupErrorCode;
import com.unilink.server.mapper.SchoolMapper;
import com.unilink.server.mapper.group.GroupMapper;
import com.unilink.server.service.chat.ChatNotifier;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class GroupServiceTest {

    private MemoryGroupMapper mapper;
    private GroupService service;
    private GroupLifecycle lifecycle;
    private LocalDateTime now;

    @BeforeEach
    void setup() {
        mapper = new MemoryGroupMapper();
        Clock clock = Clock.fixed(Instant.parse("2026-10-10T02:00:00Z"), TimeZones.SHANGHAI);
        now = LocalDateTime.now(clock);
        SchoolMapper schools = mock(SchoolMapper.class);
        School school = new School();
        school.setId(1L);
        when(schools.selectById(1L)).thenReturn(school);
        service = new GroupService(mapper, schools, mock(ChatNotifier.class), clock);
        org.springframework.test.util.ReflectionTestUtils.setField(service,"workflows",mock(com.unilink.server.service.activity.ActivityService.class));
        org.springframework.test.util.ReflectionTestUtils.setField(service,"delivery",mock(com.unilink.server.mapper.chat.ChatFlowMapper.class));
        lifecycle = new GroupLifecycle(mapper);
        for (int id = 1; id <= 51; id++) {
            mapper.add(user(id, id == 51 ? 1L : 1L, "成员" + id));
        }
        mapper.add(user(9, 2L, "外校"));
        as(1L);
    }

    @AfterEach
    void clear() {
        UserContext.clear();
    }

    @Test
    void fiftyFirstPersonCannotJoin() {
        List<Long> members = new ArrayList<>();
        for (long id = 2; id <= 50; id++) {
            members.add(id);
        }
        GroupDetailVO group = service.create("晚自习群", members);
        assertEquals(50, group.memberCount());
        as(51L);
        assertEquals(GroupErrorCode.LIMIT.getCode(),
                assertThrows(BizException.class, () -> service.join(Long.valueOf(group.id()))).getCode());
        as(1L);
        assertEquals(50, service.detail(Long.valueOf(group.id())).memberCount());
    }

    @Test
    void buddyGroupPullsMembersAndDoesNotDuplicate() {
        mapper.posts.put(8L, post("夜跑"));
        mapper.postMembers.put(8L, List.of(1L, 2L, 3L));
        GroupDetailVO created = service.createFromBuddy(8L, "  ");
        assertEquals(3, created.memberCount());
        assertEquals("夜跑", created.name());
        assertEquals(created.id(), service.createFromBuddy(8L, "别的名字").id());
        assertEquals("夜跑", service.detail(Long.valueOf(created.id())).name());
        as(4L);
        assertEquals(GroupErrorCode.BUDDY.getCode(),
                assertThrows(BizException.class, () -> service.createFromBuddy(8L, null)).getCode());
    }

    @Test
    void oversizedBuddyCannotCreateGroup() {
        mapper.posts.put(8L, post("大群"));
        List<Long> members = new ArrayList<>();
        for (long id = 1; id <= 51; id++) {
            members.add(id);
        }
        mapper.postMembers.put(8L, members);
        assertEquals(GroupErrorCode.LIMIT.getCode(),
                assertThrows(BizException.class, () -> service.createFromBuddy(8L, "自定义群名")).getCode());
    }

    @Test
    void dormantGroupLeavesActiveListUntilSomeoneSpeaks() {
        GroupDetailVO group = service.create("暂时安静", List.of(2L));
        lifecycle.scan(1L, now.plusDays(30));
        assertEquals(0, service.list("active", 1, 20).total());
        assertEquals(1, service.list("dormant", 1, 20).total());
        service.send(Long.valueOf(group.id()), "还在吗");
        assertEquals(1, service.list("active", 1, 20).total());
        assertEquals(0, service.list("dormant", 1, 20).total());
        lifecycle.scan(1L, now.plusDays(29));
        GroupDetailVO fresh = service.create("还活跃", List.of(2L));
        assertEquals("active", service.detail(Long.valueOf(fresh.id())).status());
    }

    @Test
    void ownerDisbandsAndMemberCanLeave() {
        GroupDetailVO group = service.create("小组", List.of(2L, 3L));
        as(2L);
        service.leave(Long.valueOf(group.id()));
        assertEquals(0, service.list("active", 1, 20).total());
        as(1L);
        assertEquals(GroupErrorCode.OWNER_LEAVE.getCode(),
                assertThrows(BizException.class, () -> service.leave(Long.valueOf(group.id()))).getCode());
        service.disband(Long.valueOf(group.id()));
        assertEquals(GroupErrorCode.DISBANDED.getCode(),
                assertThrows(BizException.class, () -> service.send(Long.valueOf(group.id()), "还有人吗")).getCode());
        assertEquals(0, service.list("active", 1, 20).total());
    }

    @Test
    void outsiderAndOtherSchoolCannotRead() {
        GroupDetailVO group = service.create("本校群", List.of(2L));
        as(3L);
        assertEquals(GroupErrorCode.NOT_MEMBER.getCode(),
                assertThrows(BizException.class, () -> service.detail(Long.valueOf(group.id()))).getCode());
        as(9L);
        assertEquals(GroupErrorCode.NOT_FOUND.getCode(),
                assertThrows(BizException.class, () -> service.detail(Long.valueOf(group.id()))).getCode());
    }

    @Test
    void unverifiedUserCannotUseGroups() {
        UserContext.set(1L, 1L, "user", "pending");
        assertEquals(ErrorCode.FORBIDDEN.getCode(),
                assertThrows(BizException.class, () -> service.list("active", 1, 20)).getCode());
    }

    @Test
    void recentActivityDoesNotSleep() {
        service.create("新群", List.of(2L));
        lifecycle.scan(1L, now.plusDays(29));
        assertEquals(1, service.list("active", 1, 20).total());
        assertTrue(service.list("active", 1, 20).items().get(0).owner());
        assertFalse(service.list("dormant", 1, 20).items().stream().findAny().isPresent());
    }

    private void as(long userId) {
        Peer user = mapper.peer(userId == 9 ? 2L : 1L, userId);
        UserContext.set(user.getId(), user.getSchoolId(), "user", user.getAuthStatus());
    }

    private Peer user(long id, long schoolId, String nickname) {
        Peer peer = new Peer();
        peer.setId(id);
        peer.setSchoolId(schoolId);
        peer.setNickname(nickname);
        peer.setAuthStatus("approved");
        return peer;
    }

    private BuddyPost post(String title) {
        BuddyPost post = new BuddyPost();
        post.setTitle(title);
        post.setHidden(false);
        return post;
    }

    static final class MemoryGroupMapper implements GroupMapper {
        @Override public GroupRow byTeam(long school,long team){return null;}
        @Override public void sourceTeam(long school,long id,long team){}
        final List<Peer> users = new ArrayList<>();
        final Map<Long, BuddyPost> posts = new HashMap<>();
        final Map<Long, List<Long>> postMembers = new HashMap<>();
        final List<GroupRow> groups = new ArrayList<>();
        final List<long[]> members = new ArrayList<>();
        final List<LocalDateTime> memberTimes = new ArrayList<>();
        final List<MessageRow> messages = new ArrayList<>();

        void add(Peer peer) {
            users.add(peer);
        }

        @Override
        public Peer peer(Long schoolId, Long id) {
            return users.stream().filter(user -> schoolId.equals(user.getSchoolId()) && id.equals(user.getId()))
                    .findFirst().orElse(null);
        }

        @Override
        public BuddyPost buddy(Long schoolId, Long id) {
            return posts.get(id);
        }

        @Override
        public List<Long> buddyMembers(Long schoolId, Long postId) {
            return postMembers.getOrDefault(postId, List.of());
        }

        @Override
        public GroupRow groupByPost(Long schoolId, Long postId) {
            return groups.stream()
                    .filter(group -> schoolId.equals(group.getSchoolId()) && postId.equals(group.getSourcePostId()))
                    .filter(group -> !"disbanded".equals(group.getStatus()))
                    .reduce((left, right) -> right)
                    .orElse(null);
        }

        @Override
        public GroupRow lock(Long schoolId, Long id) {
            return find(schoolId, id);
        }

        @Override
        public GroupRow find(Long schoolId, Long id) {
            return groups.stream().filter(group -> schoolId.equals(group.getSchoolId()) && id.equals(group.getId()))
                    .findFirst().orElse(null);
        }

        @Override
        public int insertGroup(Long id, Long schoolId, String name, Long ownerId, Long sourcePostId, LocalDateTime now) {
            GroupRow row = new GroupRow();
            row.setId(id);
            row.setSchoolId(schoolId);
            row.setName(name);
            row.setOwnerId(ownerId);
            row.setSourcePostId(sourcePostId);
            row.setMemberLimit(50);
            row.setLastActiveAt(now);
            row.setStatus("active");
            groups.add(row);
            return 1;
        }

        @Override
        public int insertMember(Long id, Long schoolId, Long groupId, Long userId, LocalDateTime now) {
            members.add(new long[] {groupId, userId});
            memberTimes.add(now);
            return 1;
        }

        @Override
        public int deleteMember(Long schoolId, Long groupId, Long userId) {
            for (int index = 0; index < members.size(); index++) {
                long[] row = members.get(index);
                if (row[0] == groupId && row[1] == userId) {
                    members.remove(index);
                    memberTimes.remove(index);
                    return 1;
                }
            }
            return 0;
        }

        @Override
        public long membership(Long schoolId, Long groupId, Long userId) {
            return members.stream().filter(row -> row[0] == groupId && row[1] == userId).count();
        }

        @Override
        public int memberCount(Long schoolId, Long groupId) {
            return (int) members.stream().filter(row -> row[0] == groupId).count();
        }

        @Override
        public List<Long> memberIds(Long schoolId, Long groupId) {
            return members.stream().filter(row -> row[0] == groupId).map(row -> row[1]).toList();
        }

        @Override
        public List<MemberRow> members(Long schoolId, Long groupId) {
            List<MemberRow> rows = new ArrayList<>();
            for (long[] row : members) {
                if (row[0] != groupId) {
                    continue;
                }
                MemberRow member = new MemberRow();
                member.setUserId(row[1]);
                Peer peer = peer(schoolId, row[1]);
                member.setNickname(peer == null ? "同学" : peer.getNickname());
                rows.add(member);
            }
            return rows;
        }

        @Override
        public int touch(Long schoolId, Long id, String status, LocalDateTime activeAt, LocalDateTime now) {
            GroupRow group = find(schoolId, id);
            if (group == null) {
                return 0;
            }
            group.setStatus(status);
            group.setLastActiveAt(activeAt);
            return 1;
        }

        @Override
        public int disband(Long schoolId, Long id, LocalDateTime now) {
            GroupRow group = find(schoolId, id);
            if (group == null) {
                return 0;
            }
            group.setStatus("disbanded");
            return 1;
        }

        @Override
        public int dormant(Long schoolId, LocalDateTime deadline, LocalDateTime now) {
            int count = 0;
            for (GroupRow group : groups) {
                if (schoolId.equals(group.getSchoolId()) && "active".equals(group.getStatus())
                        && !group.getLastActiveAt().isAfter(deadline)) {
                    group.setStatus("dormant");
                    count++;
                }
            }
            return count;
        }

        @Override
        public List<GroupItemRow> groups(Long schoolId, Long userId, String status, int offset, int limit) {
            List<GroupItemRow> rows = groups.stream()
                    .filter(group -> schoolId.equals(group.getSchoolId()) && status.equals(group.getStatus()))
                    .filter(group -> membership(schoolId, group.getId(), userId) > 0)
                    .sorted(Comparator.comparing(GroupRow::getLastActiveAt).reversed())
                    .map(group -> {
                        GroupItemRow item = new GroupItemRow();
                        item.setId(group.getId());
                        item.setName(group.getName());
                        item.setOwnerId(group.getOwnerId());
                        item.setMemberCount(memberCount(schoolId, group.getId()));
                        item.setMemberLimit(group.getMemberLimit());
                        item.setStatus(group.getStatus());
                        item.setLastActiveAt(group.getLastActiveAt());
                        messages.stream().filter(message -> group.getId().equals(message.getGroupId()))
                                .max(Comparator.comparing(MessageRow::getId))
                                .ifPresent(message -> item.setLastContent(message.getContent()));
                        return item;
                    }).toList();
            if (offset >= rows.size()) {
                return List.of();
            }
            return rows.subList(offset, Math.min(rows.size(), offset + limit));
        }

        @Override
        public long groupCount(Long schoolId, Long userId, String status) {
            return groups(schoolId, userId, status, 0, Integer.MAX_VALUE).size();
        }

        @Override
        public int insertMessage(Long id, Long schoolId, Long groupId, Long senderId, String content, LocalDateTime now) {
            MessageRow row = new MessageRow();
            row.setId(id);
            row.setGroupId(groupId);
            row.setSenderId(senderId);
            row.setContent(content);
            row.setCreatedAt(now);
            Peer sender = peer(schoolId, senderId);
            row.setSenderNickname(sender == null ? "我" : sender.getNickname());
            messages.add(row);
            return 1;
        }

        @Override
        public List<MessageRow> messages(Long schoolId, Long groupId, Long beforeId, Long afterId, int limit) {
            return messages.stream()
                    .filter(row -> groupId.equals(row.getGroupId()))
                    .filter(row -> beforeId == null || row.getId() < beforeId)
                    .filter(row -> afterId == null || row.getId() > afterId)
                    .sorted(afterId == null ? Comparator.comparing(MessageRow::getId).reversed()
                            : Comparator.comparing(MessageRow::getId))
                    .limit(limit)
                    .toList();
        }

        @Override
        public List<AdminGroupRow> adminGroups(Long schoolId, int offset, int limit) {
            return List.of();
        }

        @Override
        public long adminGroupCount(Long schoolId) {
            return groups.stream().filter(group -> schoolId.equals(group.getSchoolId())).count();
        }
    }
}
