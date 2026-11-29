package com.unilink.server.service.info;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.unilink.server.common.*;
import com.unilink.server.dto.info.InfoDtos.*;
import com.unilink.server.entity.info.InfoModels.*;
import com.unilink.server.mapper.SchoolMapper;
import com.unilink.server.mapper.info.InfoMapper;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 功能 7：校园信息聚合。参考 PKU Helper 一类校园聚合应用：教务 / 讲座 / 招聘 / 后勤分类信息流，
 * 支持关键词搜索与收藏；信息流每 5 条混排 1 张「此刻的校园」卡片（由前端按 moments 接口插入）。
 */
@Service
public class InfoService {
    public static final Set<String> CATEGORIES = Set.of("academic", "lecture", "job", "logistics");
    private static final DateTimeFormatter MOMENT_TIME = DateTimeFormatter.ofPattern("M月d日 HH:mm");

    private final InfoMapper mapper;
    private final SchoolMapper schools;
    private final Clock clock;

    @Autowired
    public InfoService(InfoMapper mapper, SchoolMapper schools) {
        this(mapper, schools, Clock.system(TimeZones.SHANGHAI));
    }

    InfoService(InfoMapper mapper, SchoolMapper schools, Clock clock) {
        this.mapper = mapper;
        this.schools = schools;
        this.clock = clock;
    }

    private LocalDateTime now() { return LocalDateTime.now(clock); }

    private Long school() {
        UserContext.requireUserId();
        if (!"approved".equals(UserContext.getAuthStatus())) {
            throw new BizException(ErrorCode.FORBIDDEN, "请先完成校园认证");
        }
        return UserContext.requireSchoolId();
    }

    private void adminSchool(Long schoolId) {
        if (!"admin".equals(UserContext.getRole())) { throw new BizException(ErrorCode.FORBIDDEN); }
        if (schoolId == null || schools.selectById(schoolId) == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "请选择有效学校");
        }
    }

    private void page(int page, int size) {
        if (page < 1 || page > 10000 || size < 1 || size > 50) {
            throw new BizException(ErrorCode.BAD_REQUEST, "page 需为 1..10000，pageSize 需为 1..50");
        }
    }

    private String category(String value) {
        if (value == null || value.isBlank()) { return null; }
        String clean = value.trim();
        if (!CATEGORIES.contains(clean)) { throw new BizException(ErrorCode.BAD_REQUEST, "未知信息分类"); }
        return clean;
    }

    private String keyword(String value) {
        if (value == null || value.isBlank()) { return null; }
        String clean = value.trim();
        if (clean.length() > 40) { throw new BizException(ErrorCode.BAD_REQUEST, "搜索词不能超过 40 个字"); }
        return clean;
    }

    public PageVO<InfoItemVO> list(String category, String keyword, boolean favoritesOnly, int page, int size) {
        Long schoolId = school();
        Long userId = UserContext.requireUserId();
        page(page, size);
        String cleanCategory = category(category);
        String cleanKeyword = keyword(keyword);
        Long favoriteOf = favoritesOnly ? userId : null;
        List<InfoItem> rows = mapper.items(schoolId, cleanCategory, cleanKeyword, favoriteOf, false, (page - 1) * size, size);
        Set<Long> favorited = rows.isEmpty() ? Set.of()
                : new HashSet<>(mapper.favoritedIds(schoolId, userId, rows.stream().map(InfoItem::getId).toList()));
        return new PageVO<>(rows.stream().map(row -> toVO(row, favorited.contains(row.getId()))).toList(),
                mapper.count(schoolId, cleanCategory, cleanKeyword, favoriteOf, false), page, size);
    }

    public InfoItemVO detail(Long id) {
        Long schoolId = school();
        Long userId = UserContext.requireUserId();
        InfoItem item = visible(schoolId, id);
        return toVO(item, !mapper.favoritedIds(schoolId, userId, List.of(id)).isEmpty());
    }

    /** 收藏幂等：先查后插 + 唯一键兜底，重复收藏不重复计数 */
    @Transactional
    public InfoItemVO favorite(Long id) {
        Long schoolId = school();
        Long userId = UserContext.requireUserId();
        visible(schoolId, id);
        if (mapper.favoritedIds(schoolId, userId, List.of(id)).isEmpty()) {
            try {
                mapper.insertFavorite(IdWorker.getId(), schoolId, id, userId, now());
                mapper.addFavoriteCount(schoolId, id, 1, now());
            } catch (DuplicateKeyException e) {
                // 并发重复收藏：唯一键兜底，忽略且不重复计数
            }
        }
        return detail(id);
    }

    @Transactional
    public InfoItemVO unfavorite(Long id) {
        Long schoolId = school();
        Long userId = UserContext.requireUserId();
        visible(schoolId, id);
        if (mapper.deleteFavorite(schoolId, id, userId) == 1) { mapper.addFavoriteCount(schoolId, id, -1, now()); }
        return detail(id);
    }

    /** 「此刻的校园」：在校生看招募中的搭子局，校友看回校局（校友不能参与找搭子），两者都看地图新帖 */
    public List<MomentVO> moments() {
        Long schoolId = school();
        Long userId = UserContext.requireUserId();
        LocalDateTime time = now();
        boolean alumni = "alumni".equals(mapper.identity(schoolId, userId));
        List<MomentRow> activities = alumni ? mapper.activeReunions(schoolId, time, 4) : mapper.recruitingBuddies(schoolId, time, 4);
        List<MomentRow> maps = mapper.recentMapPosts(schoolId, time, 4);
        List<MomentVO> result = new ArrayList<>();
        int max = Math.max(activities.size(), maps.size());
        for (int i = 0; i < max; i++) {
            if (i < activities.size()) { result.add(toMoment(activities.get(i))); }
            if (i < maps.size()) { result.add(toMoment(maps.get(i))); }
        }
        return result;
    }

    public PageVO<InfoItemVO> adminList(Long schoolId, String category, String keyword, int page, int size) {
        adminSchool(schoolId);
        page(page, size);
        String cleanCategory = category(category);
        String cleanKeyword = keyword(keyword);
        List<InfoItemVO> items = mapper.items(schoolId, cleanCategory, cleanKeyword, null, true, (page - 1) * size, size)
                .stream().map(row -> toVO(row, false)).toList();
        return new PageVO<>(items, mapper.count(schoolId, cleanCategory, cleanKeyword, null, true), page, size);
    }

    public InfoItemVO adminCreate(SaveReq req) {
        adminSchool(req.schoolId());
        InfoItem item = new InfoItem();
        item.setId(IdWorker.getId());
        item.setSchoolId(req.schoolId());
        item.setFavoriteCount(0);
        item.setPublishedAt(now());
        item.setCreatedBy(UserContext.requireUserId());
        apply(item, req);
        mapper.insert(item);
        return toVO(item, false);
    }

    public InfoItemVO adminUpdate(Long id, SaveReq req) {
        adminSchool(req.schoolId());
        InfoItem item = mapper.item(req.schoolId(), id);
        if (item == null) { throw new BizException(ErrorCode.NOT_FOUND, "信息不存在"); }
        apply(item, req);
        mapper.updateById(item);
        return toVO(item, false);
    }

    @Transactional
    public void adminDelete(Long schoolId, Long id) {
        adminSchool(schoolId);
        InfoItem item = mapper.item(schoolId, id);
        if (item == null) { throw new BizException(ErrorCode.NOT_FOUND, "信息不存在"); }
        mapper.deleteFavorites(schoolId, id);
        mapper.deleteById(id);
    }

    private void apply(InfoItem item, SaveReq req) {
        item.setCategory(category(req.category()));
        item.setSource(req.source().trim());
        item.setTitle(req.title().trim());
        item.setContent(req.content() == null || req.content().isBlank() ? null : req.content().trim());
        item.setLink(req.link() == null || req.link().isBlank() ? null : req.link().trim());
        item.setLocationText(req.locationText() == null || req.locationText().isBlank() ? null : req.locationText().trim());
        item.setEventTime(req.eventTime());
        item.setPinned(Boolean.TRUE.equals(req.pinned()));
        item.setHidden(Boolean.TRUE.equals(req.hidden()));
    }

    private InfoItem visible(Long schoolId, Long id) {
        InfoItem item = mapper.item(schoolId, id);
        if (item == null || Boolean.TRUE.equals(item.getHidden())) {
            throw new BizException(ErrorCode.NOT_FOUND, "信息不存在或已下架");
        }
        return item;
    }

    private MomentVO toMoment(MomentRow row) {
        String when = row.getTime() == null ? "" : row.getTime().format(MOMENT_TIME);
        String place = row.getLocationText() == null ? "" : " · " + row.getLocationText();
        String subtitle = switch (row.getType()) {
            case "buddy", "reunion" -> when + place + " · " + Objects.requireNonNullElse(row.getJoinedCount(), 0)
                    + "/" + Objects.requireNonNullElse(row.getCapacity(), 0) + " 人";
            default -> "新足迹" + place;
        };
        return new MomentVO(row.getType(), row.getId().toString(), row.getTitle(), subtitle, row.getTime());
    }

    private InfoItemVO toVO(InfoItem item, boolean favorited) {
        return new InfoItemVO(item.getId().toString(), item.getCategory(), item.getSource(), item.getTitle(),
                item.getContent(), item.getLink(), item.getLocationText(), item.getEventTime(),
                Boolean.TRUE.equals(item.getPinned()), Boolean.TRUE.equals(item.getHidden()),
                item.getFavoriteCount() == null ? 0 : item.getFavoriteCount(), favorited, item.getPublishedAt());
    }
}
