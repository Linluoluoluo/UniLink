package com.unilink.server.service.map;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.unilink.server.common.*;
import com.unilink.server.dto.map.MapDtos.*;
import com.unilink.server.entity.buddy.BuddyModels.Post;
import com.unilink.server.entity.interaction.InteractionModels.*;
import com.unilink.server.map.MapErrorCode;
import com.unilink.server.mapper.interaction.PostInteractionMapper;
import com.unilink.server.mapper.map.MapMapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class MapService {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final List<String> DEFAULT_TAGS = List.of(
            "计算机科学与技术学院", "信息与通信工程学院", "外国语学院", "经济学院", "管理学院",
            "海洋科学与工程学院", "热带农林学院", "人文学院", "法学院", "机电工程学院");

    private final MapMapper mapper;
    private final Clock clock;
    private final int fadeDays;
    @Autowired private PostInteractionMapper interactions;

    @Autowired
    public MapService(MapMapper mapper, @Value("${posts.map-fade-days:7}") int fadeDays) {
        this(mapper, Clock.system(TimeZones.SHANGHAI), fadeDays);
    }

    MapService(MapMapper mapper, Clock clock, int fadeDays) {
        if (fadeDays < 1 || fadeDays > 30) { throw new IllegalArgumentException("map-fade-days must be 1..30"); }
        this.mapper = mapper;
        this.clock = clock;
        this.fadeDays = fadeDays;
    }

    private LocalDateTime now() { return LocalDateTime.now(clock); }

    private Long school() {
        UserContext.requireUserId();
        if (!"approved".equals(UserContext.getAuthStatus())) {
            throw new BizException(ErrorCode.FORBIDDEN, "请先完成校园认证");
        }
        return UserContext.requireSchoolId();
    }

    private void page(int page, int size) {
        if (page < 1 || page > 10000 || size < 1 || size > 50) {
            throw new BizException(ErrorCode.BAD_REQUEST, "page 需为 1..10000，pageSize 需为 1..50");
        }
    }

    public MapPostVO create(CreateReq req) {
        Long schoolId = school();
        Long authorId = UserContext.requireUserId();
        LocalDateTime time = now();
        if (req.tags() != null && req.tags().size() > 5) { throw new BizException(MapErrorCode.TOO_MANY_TAGS); }
        if (req.images() != null && req.images().size() > 3) { throw new BizException(MapErrorCode.TOO_MANY_IMAGES); }
        String mode = req.visibilityMode() == null ? "normal" : req.visibilityMode();
        if (!Set.of("normal", "capsule").contains(mode)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "未知可见模式");
        }
        if ("capsule".equals(mode) && (req.capsuleVisibleAt() == null || !req.capsuleVisibleAt().isAfter(time))) {
            throw new BizException(MapErrorCode.CAPSULE_DATE_INVALID);
        }
        if ("normal".equals(mode) && req.capsuleVisibleAt() != null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "普通地图帖无需解锁时间");
        }
        String locationName = req.locationName() == null ? null : req.locationName().trim();
        String locationText = req.locationText() == null ? null : req.locationText().trim();
        if ((locationName == null || locationName.isEmpty()) && (locationText == null || locationText.isEmpty())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "请选择或填写地点");
        }
        if ((req.lng() == null) != (req.lat() == null)
                || (req.lng() != null && (req.lng().abs().compareTo(BigDecimal.valueOf(180)) > 0
                || req.lat().abs().compareTo(BigDecimal.valueOf(90)) > 0))) {
            throw new BizException(ErrorCode.BAD_REQUEST, "经纬度需成对填写且范围合法");
        }
        Post post = new Post();
        post.setSchoolId(schoolId); post.setAuthorId(authorId); post.setType("map");
        post.setTitle(req.title().trim()); post.setContent(req.content());
        post.setLocationName(locationName == null || locationName.isEmpty() ? null : locationName);
        post.setLocationText(locationText == null || locationText.isEmpty() ? null : locationText);
        post.setLng(req.lng()); post.setLat(req.lat());
        post.setVisibilityMode(mode);
        post.setCapsuleVisibleAt("capsule".equals(mode) ? req.capsuleVisibleAt() : null);
        post.setStatus("capsule".equals(mode) ? "locked" : "visible");
        post.setExpiresAt(("capsule".equals(mode) ? req.capsuleVisibleAt() : time).plusDays(fadeDays));
        post.setTags(writeList(req.tags()));
        post.setImages(writeList(req.images()));
        post.setHidden(false);
        post.setLikeCount(0); post.setCommentCount(0);
        mapper.insert(post);
        return decorate(schoolId, List.of(post)).get(0);
    }

    public PageVO<MapPostVO> list(String mode, String tag, int page, int size) {
        Long schoolId = school();
        if (!Set.of("all", "capsule").contains(mode)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "未知列表类型");
        }
        String cleanTag = tag == null ? null : tag.trim();
        if (cleanTag != null && cleanTag.length() > 32) {
            throw new BizException(ErrorCode.BAD_REQUEST, "标签长度不能超过 32 个字");
        }
        page(page, size);
        List<MapPostVO> items = decorate(schoolId, mapper.posts(schoolId, mode,
                cleanTag == null || cleanTag.isEmpty() ? null : cleanTag, now(), (page - 1) * size, size));
        return new PageVO<>(items, mapper.postCount(schoolId, mode, cleanTag == null || cleanTag.isEmpty() ? null : cleanTag,
                now()), page, size);
    }

    public MapPostVO detail(Long id) {
        Long schoolId = school();
        Post post = mapper.post(schoolId, id);
        if (post == null || Boolean.TRUE.equals(post.getHidden())) {
            throw new BizException(MapErrorCode.POST_NOT_FOUND);
        }
        // 红线：胶囊解锁前对所有人（含作者）不可见
        if ("capsule".equals(post.getVisibilityMode())
                && (post.getCapsuleVisibleAt() == null || post.getCapsuleVisibleAt().isAfter(now()))) {
            throw new BizException(MapErrorCode.POST_NOT_FOUND);
        }
        return decorate(schoolId, List.of(post)).get(0);
    }

    /** 点赞：唯一键 + 先查后插保证幂等，并发重复点赞只计一次 */
    @Transactional
    public MapPostVO like(Long id) {
        Long schoolId = school();
        Long userId = UserContext.requireUserId();
        visiblePost(schoolId, id);
        if (interactions.liked(schoolId, userId, id) == 0) {
            try {
                interactions.insertLike(IdWorker.getId(), schoolId, id, userId, now());
                interactions.incLike(schoolId, id, now());
            } catch (DuplicateKeyException e) {
                // 同人同帖并发重复点赞：唯一键兜底，不重复计数
            }
        }
        return detail(id);
    }

    @Transactional
    public MapPostVO unlike(Long id) {
        Long schoolId = school();
        Long userId = UserContext.requireUserId();
        visiblePost(schoolId, id);
        if (interactions.deleteLike(schoolId, id, userId) == 1) { interactions.decLike(schoolId, id, now()); }
        return detail(id);
    }

    public List<MapCommentVO> comments(Long id) {
        Long schoolId = school();
        Long userId = UserContext.requireUserId();
        visiblePost(schoolId, id);
        return interactions.namedComments(schoolId, id, userId).stream().map(row -> new MapCommentVO(
                row.getId().toString(), row.getNickname(), row.getContent(), row.getReplyToName(),
                Boolean.TRUE.equals(row.getMine()), row.getCreatedAt())).toList();
    }

    @Transactional
    public MapCommentVO comment(Long id, CommentReq req) {
        Long schoolId = school();
        Long userId = UserContext.requireUserId();
        Post post = interactions.lockPost(schoolId, id, "map");
        requireReadable(post);
        String content = req.content().trim();
        if (content.isEmpty()) { throw new BizException(ErrorCode.BAD_REQUEST, "评论内容不能为空"); }
        String replyTo = null;
        if (req.replyToId() != null) {
            CommentRef target = interactions.comment(schoolId, req.replyToId());
            if (target == null || !id.equals(target.getPostId()) || Boolean.TRUE.equals(target.getHidden())) {
                throw new BizException(ErrorCode.BAD_REQUEST, "回复的评论不存在");
            }
            replyTo = nicknameOf(schoolId, target.getAuthorId());
        }
        long commentId = IdWorker.getId();
        LocalDateTime time = now();
        interactions.insertComment(commentId, schoolId, id, userId, content, null, replyTo, time);
        interactions.incComment(schoolId, id, time);
        return new MapCommentVO(Long.toString(commentId), nicknameOf(schoolId, userId), content, replyTo, true, time);
    }

    private Post visiblePost(Long schoolId, Long id) {
        Post post = mapper.post(schoolId, id);
        requireReadable(post);
        return post;
    }

    private void requireReadable(Post post) {
        if (post == null || Boolean.TRUE.equals(post.getHidden())) {
            throw new BizException(MapErrorCode.POST_NOT_FOUND);
        }
        // 红线：胶囊解锁前对所有人（含作者）不可见，也不可互动
        if ("capsule".equals(post.getVisibilityMode())
                && (post.getCapsuleVisibleAt() == null || post.getCapsuleVisibleAt().isAfter(now()))) {
            throw new BizException(MapErrorCode.POST_NOT_FOUND);
        }
    }

    private String nicknameOf(Long schoolId, Long userId) {
        if (interactions == null) { return null; }
        return interactions.nicknames(schoolId, List.of(userId)).stream().findFirst()
                .map(AuthorName::getNickname).orElse(null);
    }

    private List<MapPostVO> decorate(Long schoolId, List<Post> posts) {
        if (posts.isEmpty()) { return List.of(); }
        Long viewer = UserContext.requireUserId();
        Map<Long, String> names = new HashMap<>();
        Set<Long> liked = Set.of();
        if (interactions != null) {
            List<Long> authors = posts.stream().map(Post::getAuthorId).filter(Objects::nonNull).distinct().toList();
            if (!authors.isEmpty()) {
                interactions.nicknames(schoolId, authors).forEach(row -> names.put(row.getUserId(), row.getNickname()));
            }
            liked = new HashSet<>(interactions.likedPostIds(schoolId, viewer, posts.stream().map(Post::getId).toList()));
        }
        Set<Long> likedIds = liked;
        return posts.stream().map(post -> toVO(post, names, likedIds, viewer)).toList();
    }

    public List<MapPlaceVO> places() {
        return mapper.places(school()).stream()
                .map(p -> new MapPlaceVO(p.getId().toString(), p.getName(), p.getLng(), p.getLat())).toList();
    }

    public List<String> tags() {
        List<String> tags = mapper.tags(school());
        return tags.isEmpty() ? DEFAULT_TAGS : tags;
    }

    public List<MapPostVO> unlocked() {
        Long schoolId = school();
        Long userId = UserContext.requireUserId();
        return decorate(schoolId, mapper.unlockedSince(schoolId, userId, now().minusHours(24), now()));
    }

    private MapPostVO toVO(Post post, Map<Long, String> names, Set<Long> liked, Long viewer) {
        return new MapPostVO(post.getId().toString(), post.getTitle(), post.getContent(),
                post.getLocationName(), post.getLocationText(), post.getLng(), post.getLat(),
                readList(post.getTags()), readList(post.getImages()), post.getVisibilityMode(),
                post.getCapsuleVisibleAt(), post.getExpiresAt(), post.getCreatedAt(),
                names.get(post.getAuthorId()), post.getLikeCount() == null ? 0 : post.getLikeCount(),
                liked.contains(post.getId()), post.getCommentCount() == null ? 0 : post.getCommentCount(),
                viewer != null && viewer.equals(post.getAuthorId()));
    }

    private String writeList(List<String> values) {
        if (values == null || values.isEmpty()) { return null; }
        List<String> cleaned = values.stream().map(String::trim).filter(v -> !v.isEmpty()).toList();
        if (cleaned.isEmpty()) { return null; }
        try { return JSON.writeValueAsString(cleaned); } catch (Exception e) { throw new BizException(ErrorCode.INTERNAL_ERROR, "数据序列化失败"); }
    }

    private List<String> readList(String json) {
        if (json == null || json.isBlank()) { return List.of(); }
        try { return JSON.readValue(json, new TypeReference<List<String>>() { }); }
        catch (Exception e) { return List.of(); }
    }
}
