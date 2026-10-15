package com.unilink.server.service.map;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.unilink.server.common.*;
import com.unilink.server.dto.map.MapDtos.*;
import com.unilink.server.entity.buddy.BuddyModels.Post;
import com.unilink.server.map.MapErrorCode;
import com.unilink.server.mapper.map.MapMapper;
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
            "计算机学院", "外国语学院", "经济管理学院", "机械工程学院", "文学院");

    private final MapMapper mapper;
    private final Clock clock;
    private final int fadeDays;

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
        mapper.insert(post);
        return toVO(post);
    }

    public PageVO<MapPostVO> list(String mode, String tag, int page, int size) {
        Long schoolId = school();
        if (!Set.of("all", "capsule").contains(mode)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "未知列表类型");
        }
        String cleanTag = tag == null ? null : tag.trim();
        if (cleanTag != null && (cleanTag.isEmpty() || cleanTag.length() > 32)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "标签长度需为 1..32 个字");
        }
        page(page, size);
        List<MapPostVO> items = mapper.posts(schoolId, mode, cleanTag == null || cleanTag.isEmpty() ? null : cleanTag,
                now(), (page - 1) * size, size).stream().map(this::toVO).toList();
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
        return toVO(post);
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
        return mapper.unlockedSince(schoolId, userId, now().minusHours(24), now()).stream().map(this::toVO).toList();
    }

    private MapPostVO toVO(Post post) {
        return new MapPostVO(post.getId().toString(), post.getTitle(), post.getContent(),
                post.getLocationName(), post.getLocationText(), post.getLng(), post.getLat(),
                readList(post.getTags()), readList(post.getImages()), post.getVisibilityMode(),
                post.getCapsuleVisibleAt(), post.getExpiresAt(), post.getCreatedAt());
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
