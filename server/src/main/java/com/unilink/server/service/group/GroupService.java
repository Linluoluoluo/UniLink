package com.unilink.server.service.group;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.unilink.server.common.BizException;
import com.unilink.server.common.ErrorCode;
import com.unilink.server.common.TimeZones;
import com.unilink.server.common.UserContext;
import com.unilink.server.dto.group.GroupDtos.AdminGroupVO;
import com.unilink.server.dto.group.GroupDtos.GroupDetailVO;
import com.unilink.server.dto.group.GroupDtos.GroupItemVO;
import com.unilink.server.dto.group.GroupDtos.GroupMessageVO;
import com.unilink.server.dto.group.GroupDtos.MemberVO;
import com.unilink.server.dto.group.GroupDtos.MessagePageVO;
import com.unilink.server.dto.group.GroupDtos.PageVO;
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
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class GroupService {

    static final int MEMBER_LIMIT = 50;

    private final GroupMapper mapper;
    private final SchoolMapper schools;
    private final ChatNotifier notifier;
    private final Clock clock;
    @Autowired private com.unilink.server.mapper.team.TeamMapper teams;
    @Autowired private com.unilink.server.mapper.chat.ChatFlowMapper delivery;
    @Autowired private com.unilink.server.service.activity.ActivityService workflows;

    @Autowired
    public GroupService(GroupMapper mapper, SchoolMapper schools, ChatNotifier notifier) {
        this(mapper, schools, notifier, Clock.system(TimeZones.SHANGHAI));
    }

    GroupService(GroupMapper mapper, SchoolMapper schools, ChatNotifier notifier, Clock clock) {
        this.mapper = mapper;
        this.schools = schools;
        this.notifier = notifier;
        this.clock = clock;
    }

    @Transactional
    public GroupDetailVO create(String name, List<Long> memberIds) {
        long schoolId = school();
        Set<Long> members = new LinkedHashSet<>();
        members.add(me());
        if (memberIds != null) {
            members.addAll(memberIds);
        }
        members.remove(null);
        if (members.size() > MEMBER_LIMIT) {
            throw new BizException(GroupErrorCode.LIMIT);
        }
        for (Long memberId : members) {
            if (!memberId.equals(me())) {
                peerOrThrow(schoolId, memberId);
            }
        }
        return persist(schoolId, normalizeName(name), null, new ArrayList<>(members));
    }

    @Transactional
    public GroupDetailVO createFromBuddy(Long postId, String requestedName) {
        long schoolId = school();
        BuddyPost post = mapper.buddy(schoolId, postId);
        if (post == null || Boolean.TRUE.equals(post.getHidden())) {
            throw new BizException(GroupErrorCode.BUDDY);
        }
        List<Long> buddyMembers = mapper.buddyMembers(schoolId, postId);
        if (!buddyMembers.contains(me())) {
            throw new BizException(GroupErrorCode.BUDDY);
        }
        GroupRow existing = mapper.groupByPost(schoolId, postId);
        if (existing != null) {
            if (mapper.membership(schoolId, existing.getId(), me()) == 0) {
                addOne(schoolId, lockOpen(schoolId, existing.getId()), me());
            }
            return detailOf(schoolId, mapper.find(schoolId, existing.getId()));
        }
        if (buddyMembers.size() > MEMBER_LIMIT) {
            throw new BizException(GroupErrorCode.LIMIT);
        }
        return persist(schoolId, buddyGroupName(requestedName, post.getTitle()), postId, buddyMembers);
    }

    @Transactional public void mute(Long id,boolean muted) {long s=school();requireMember(s,id);delivery.mute(s,id,me(),muted);}
    public boolean muted(Long id){long s=school();requireMember(s,id);return Boolean.TRUE.equals(delivery.muted(s,id,me()));}

    @Transactional
    public GroupDetailVO createFromTeam(Long teamId) {
        long s=school();var team=teams.lockTeam(s,teamId);
        if(team==null || Boolean.TRUE.equals(team.getHidden()) || "cancelled".equals(team.getStatus()))throw new BizException(ErrorCode.NOT_FOUND);
        if(teams.memberExists(s,teamId,me())==0)throw new BizException(ErrorCode.FORBIDDEN);
        GroupRow old=mapper.byTeam(s,teamId);
        if(old!=null){if(mapper.membership(s,old.getId(),me())==0)addOne(s,lockOpen(s,old.getId()),me());return detailOf(s,old);}
        var members=teams.members(s,teamId).stream().map(com.unilink.server.entity.team.TeamModels.Member::getUserId).toList();
        if(members.size()>MEMBER_LIMIT)throw new BizException(GroupErrorCode.LIMIT);
        GroupDetailVO created=persist(s,normalizeName(team.getName()),null,members);
        mapper.sourceTeam(s,Long.parseLong(created.id()),teamId);return created;
    }

    public PageVO<GroupItemVO> list(String status, int page, int size) {
        long schoolId = school();
        if (!"active".equals(status) && !"dormant".equals(status)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "未知群列表");
        }
        page(page, size);
        long self = me();
        List<GroupItemVO> items = mapper.groups(schoolId, self, status, offset(page, size), size).stream()
                .map(row -> item(row, self))
                .toList();
        return new PageVO<>(items, mapper.groupCount(schoolId, self, status), page, size);
    }

    public GroupDetailVO detail(Long groupId) {
        long schoolId = school();
        GroupRow group = requireMember(schoolId, groupId);
        return detailOf(schoolId, group);
    }

    @Transactional
    public GroupDetailVO addMembers(Long groupId, List<Long> userIds) {
        long schoolId = school();
        GroupRow group = lockOpen(schoolId, groupId);
        requireMemberRow(schoolId, group);
        Set<Long> incoming = new LinkedHashSet<>();
        if (userIds != null) {
            incoming.addAll(userIds);
        }
        incoming.remove(null);
        incoming.remove(me());
        List<Long> fresh = new ArrayList<>();
        for (Long userId : incoming) {
            if (mapper.membership(schoolId, group.getId(), userId) == 0) {
                peerOrThrow(schoolId, userId);
                fresh.add(userId);
            }
        }
        if (mapper.memberCount(schoolId, group.getId()) + fresh.size() > limitOf(group)) {
            throw new BizException(GroupErrorCode.LIMIT);
        }
        LocalDateTime now = now();
        for (Long userId : fresh) {
            mapper.insertMember(IdWorker.getId(), schoolId, group.getId(), userId, now);
        }
        return detailOf(schoolId, mapper.find(schoolId, group.getId()));
    }

    @Transactional
    public GroupDetailVO join(Long groupId) {
        long schoolId = school();
        GroupRow group = lockOpen(schoolId, groupId);
        if (mapper.membership(schoolId, group.getId(), me()) > 0) {
            return detailOf(schoolId, group);
        }
        addOne(schoolId, group, me());
        return detailOf(schoolId, mapper.find(schoolId, group.getId()));
    }

    @Transactional
    public void leave(Long groupId) {
        long schoolId = school();
        GroupRow group = lockOpen(schoolId, groupId);
        if (me() == group.getOwnerId()) {
            throw new BizException(GroupErrorCode.OWNER_LEAVE);
        }
        if (mapper.deleteMember(schoolId, group.getId(), me()) == 0) {
            throw new BizException(GroupErrorCode.NOT_MEMBER);
        }
        if (mapper.memberCount(schoolId, group.getId()) == 0) {
            mapper.disband(schoolId, group.getId(), now());
        }
    }

    @Transactional
    public void disband(Long groupId) {
        long schoolId = school();
        GroupRow group = lockOpen(schoolId, groupId);
        if (me() != group.getOwnerId()) {
            throw new BizException(GroupErrorCode.NOT_OWNER);
        }
        mapper.disband(schoolId, group.getId(), now());
    }

    public MessagePageVO messages(Long groupId, Long beforeId, Long afterId, int limit) {
        long schoolId = school();
        if (beforeId != null && afterId != null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "beforeId 与 afterId 不能同时使用");
        }
        if (limit < 1 || limit > 50) {
            throw new BizException(ErrorCode.BAD_REQUEST, "limit 需为 1..50");
        }
        GroupRow group = requireMember(schoolId, groupId);
        return pageMessages(schoolId, group.getId(), beforeId, afterId, limit);
    }

    @Transactional
    public GroupMessageVO send(Long groupId,String content){return send(groupId,content,null);}
    @Transactional
    public GroupMessageVO send(Long groupId, String content,String clientId) {
        long schoolId = school();
        GroupRow group = lockOpen(schoolId, groupId);
        requireMemberRow(schoolId, group);
        String text = normalizeContent(content);
        if(clientId!=null) {
            if(!clientId.matches("[A-Za-z0-9_-]{8,80}"))throw new BizException(ErrorCode.BAD_REQUEST,"消息标识不合法");
            MessageRow old=delivery.groupDelivered(schoolId,me(),clientId);
            if(old!=null){if(!groupId.equals(old.getGroupId())||!text.equals(old.getContent()))throw new BizException(ErrorCode.BAD_REQUEST,"消息标识与原内容不一致");return new GroupMessageVO(sid(old.getId()),sid(groupId),sid(me()),old.getSenderNickname(),old.getContent(),old.getCreatedAt());}
        }
        LocalDateTime now = now();
        long messageId = IdWorker.getId();
        mapper.insertMessage(messageId, schoolId, group.getId(), me(), text, now);
        if(clientId!=null)delivery.client(schoolId,messageId,clientId);
        mapper.touch(schoolId, group.getId(), "active", now, now);
        Peer self = mapper.peer(schoolId, me());
        GroupMessageVO message = new GroupMessageVO(sid(messageId), sid(group.getId()), sid(me()),
                self == null ? "我" : self.getNickname(), text, now);
        for (Long memberId : mapper.memberIds(schoolId, group.getId())) {
            if(!Boolean.TRUE.equals(delivery.muted(schoolId,group.getId(),memberId))) notifier.notifyUser(memberId,"group-message",message);
            if(memberId!=me()) workflows.notice(schoolId,memberId,"group-message",group.getId(),group.getName(),text);
        }
        return message;
    }

    public PageVO<AdminGroupVO> adminGroups(Long schoolId, int page, int size) {
        requireSchool(schoolId);
        page(page, size);
        List<AdminGroupVO> items = mapper.adminGroups(schoolId, offset(page, size), size).stream()
                .map(row -> new AdminGroupVO(sid(row.getId()), row.getName(), row.getOwnerNickname(),
                        row.getMemberCount() == null ? 0 : row.getMemberCount(), row.getStatus(),
                        row.getLastActiveAt(), row.getSourceTitle()))
                .toList();
        return new PageVO<>(items, mapper.adminGroupCount(schoolId), page, size);
    }

    public MessagePageVO adminMessages(Long schoolId, Long groupId, int limit) {
        requireSchool(schoolId);
        if (limit < 1 || limit > 50) {
            throw new BizException(ErrorCode.BAD_REQUEST, "limit 需为 1..50");
        }
        if (mapper.find(schoolId, groupId) == null) {
            throw new BizException(GroupErrorCode.NOT_FOUND);
        }
        return pageMessages(schoolId, groupId, null, null, limit);
    }

    public List<MemberVO> adminMembers(Long schoolId, Long groupId) {
        requireSchool(schoolId);
        GroupRow group = mapper.find(schoolId, groupId);
        if (group == null) {
            throw new BizException(GroupErrorCode.NOT_FOUND);
        }
        return membersOf(schoolId, group);
    }

    private GroupDetailVO persist(long schoolId, String name, Long sourcePostId, List<Long> memberIds) {
        LocalDateTime now = now();
        long groupId = IdWorker.getId();
        mapper.insertGroup(groupId, schoolId, name, me(), sourcePostId, now);
        for (Long memberId : memberIds) {
            mapper.insertMember(IdWorker.getId(), schoolId, groupId, memberId, now);
        }
        return detailOf(schoolId, mapper.find(schoolId, groupId));
    }

    private void addOne(long schoolId, GroupRow group, long userId) {
        if (mapper.memberCount(schoolId, group.getId()) >= limitOf(group)) {
            throw new BizException(GroupErrorCode.LIMIT);
        }
        mapper.insertMember(IdWorker.getId(), schoolId, group.getId(), userId, now());
    }

    private GroupDetailVO detailOf(long schoolId, GroupRow group) {
        long self = me();
        List<MemberVO> members = membersOf(schoolId, group);
        return new GroupDetailVO(sid(group.getId()), group.getName(), sid(group.getOwnerId()), members.size(),
                limitOf(group), group.getStatus(), self == group.getOwnerId(), members);
    }

    private List<MemberVO> membersOf(long schoolId, GroupRow group) {
        List<MemberVO> members = new ArrayList<>();
        for (MemberRow row : mapper.members(schoolId, group.getId())) {
            members.add(new MemberVO(sid(row.getUserId()), row.getNickname(), row.getUserId().equals(group.getOwnerId())));
        }
        return members;
    }

    private GroupItemVO item(GroupItemRow row, long self) {
        return new GroupItemVO(sid(row.getId()), row.getName(), sid(row.getOwnerId()),
                row.getMemberCount() == null ? 0 : row.getMemberCount(),
                row.getMemberLimit() == null ? MEMBER_LIMIT : row.getMemberLimit(), row.getStatus(),
                row.getLastContent(), row.getLastActiveAt(), self == row.getOwnerId());
    }

    private MessagePageVO pageMessages(long schoolId, long groupId, Long beforeId, Long afterId, int limit) {
        List<MessageRow> rows = new ArrayList<>(mapper.messages(schoolId, groupId, beforeId, afterId, limit + 1));
        boolean hasMore = rows.size() > limit;
        if (hasMore) {
            rows = new ArrayList<>(rows.subList(0, limit));
        }
        if (afterId == null) {
            java.util.Collections.reverse(rows);
        }
        return new MessagePageVO(rows.stream().map(this::message).toList(), hasMore);
    }

    private GroupMessageVO message(MessageRow row) {
        return new GroupMessageVO(sid(row.getId()), sid(row.getGroupId()), sid(row.getSenderId()),
                row.getSenderNickname(), row.getContent(), row.getCreatedAt());
    }

    private GroupRow requireMember(long schoolId, Long groupId) {
        GroupRow group = mapper.find(schoolId, groupId);
        if (group == null || "disbanded".equals(group.getStatus())) {
            throw new BizException(GroupErrorCode.NOT_FOUND);
        }
        requireMemberRow(schoolId, group);
        return group;
    }

    private void requireMemberRow(long schoolId, GroupRow group) {
        if (mapper.membership(schoolId, group.getId(), me()) == 0) {
            throw new BizException(GroupErrorCode.NOT_MEMBER);
        }
    }

    private GroupRow lockOpen(long schoolId, Long groupId) {
        GroupRow group = mapper.lock(schoolId, groupId);
        if (group == null) {
            throw new BizException(GroupErrorCode.NOT_FOUND);
        }
        if ("disbanded".equals(group.getStatus())) {
            throw new BizException(GroupErrorCode.DISBANDED);
        }
        return group;
    }

    private Peer peerOrThrow(long schoolId, Long userId) {
        Peer peer = mapper.peer(schoolId, userId);
        if (peer == null || !"approved".equals(peer.getAuthStatus())) {
            throw new BizException(GroupErrorCode.PEER);
        }
        return peer;
    }

    private int limitOf(GroupRow group) {
        return group.getMemberLimit() == null ? MEMBER_LIMIT : group.getMemberLimit();
    }

    private String buddyGroupName(String requestedName, String postTitle) {
        if (requestedName != null && !requestedName.isBlank()) {
            return normalizeName(requestedName);
        }
        if (postTitle == null || postTitle.isBlank()) {
            return "搭子群";
        }
        String title = postTitle.trim();
        return title.length() > 40 ? title.substring(0, 40) : title;
    }

    private String normalizeName(String name) {
        if (name == null) {
            throw new BizException(GroupErrorCode.NAME);
        }
        String trimmed = name.trim();
        if (trimmed.isEmpty() || trimmed.length() > 40) {
            throw new BizException(GroupErrorCode.NAME);
        }
        return trimmed;
    }

    private String normalizeContent(String content) {
        if (content == null) {
            throw new BizException(GroupErrorCode.CONTENT);
        }
        String trimmed = content.trim();
        if (trimmed.isEmpty() || trimmed.length() > 500) {
            throw new BizException(GroupErrorCode.CONTENT);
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

    private String sid(Long id) {
        return id == null ? null : id.toString();
    }
}
