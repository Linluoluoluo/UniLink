package com.unilink.server.dto.group;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;
import java.util.List;

public final class GroupDtos {

    private GroupDtos() {
    }

    public record CreateReq(@NotBlank @Size(max = 40) String name, List<@NotNull @Positive Long> memberIds) {
    }

    public record BuddyReq(@NotNull @Positive Long postId, @Size(max = 40) String name) {
    }

    public record AddReq(@NotNull @Size(min = 1, max = 49) List<@NotNull @Positive Long> userIds) {
    }

    public record SendReq(@NotBlank @Size(max = 500) String content,@Size(max=80) String clientId) {
        public SendReq(String content){this(content,null);}
    }

    public record PageVO<T>(List<T> items, long total, int page, int pageSize) {
    }

    public record MemberVO(String userId, String nickname, boolean owner) {
    }

    public record GroupItemVO(String id, String name, String ownerId, int memberCount, int memberLimit, String status,
            String lastContent, LocalDateTime lastActiveAt, boolean owner) {
    }

    public record GroupDetailVO(String id, String name, String ownerId, int memberCount, int memberLimit, String status,
            boolean owner, List<MemberVO> members) {
    }

    public record GroupMessageVO(String id, String groupId, String senderId, String senderNickname, String content,
            LocalDateTime createdAt) {
    }

    public record MessagePageVO(List<GroupMessageVO> items, boolean hasMore) {
    }

    public record AdminGroupVO(String id, String name, String ownerNickname, int memberCount, String status,
            LocalDateTime lastActiveAt, String sourceTitle) {
    }
}
