package com.unilink.server.service.treehole;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.unilink.server.common.*;
import com.unilink.server.dto.treehole.TreeholeDtos.*;
import com.unilink.server.entity.buddy.BuddyModels.Post;
import com.unilink.server.entity.treehole.TreeholeModels.*;
import com.unilink.server.mapper.SchoolMapper;
import com.unilink.server.mapper.treehole.TreeholeMapper;
import com.unilink.server.treehole.TreeholeErrorCode;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TreeholeService {
    private static final List<String> LOCATIONS = List.of(
            "池塘边", "图书馆", "教学楼", "操场", "食堂", "湖边", "天台", "林荫道", "体育馆", "实验室");
    private static final List<String> ANIMALS = List.of(
            "鲨鱼", "猫", "刺猬", "企鹅", "狐狸", "考拉", "兔子", "海豚", "猫头鹰", "水獭");
    private static final Set<String> ACTIONS = Set.of("hide", "warn", "ban", "dismiss");

    private final TreeholeMapper mapper;
    private final SchoolMapper schools;
    private final Clock clock;
    private final Random random;
    @Autowired private com.unilink.server.service.activity.ActivityService workflows;

    @Autowired
    public TreeholeService(TreeholeMapper mapper, SchoolMapper schools) {
        this(mapper, schools, Clock.system(TimeZones.SHANGHAI), new Random());
    }

    TreeholeService(TreeholeMapper mapper, SchoolMapper schools, Clock clock, Random random) {
        this.mapper = mapper;
        this.schools = schools;
        this.clock = clock;
        this.random = random;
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

    private void adminSchool(Long schoolId) {
        if (!"admin".equals(UserContext.getRole())) { throw new BizException(ErrorCode.FORBIDDEN); }
        if (schoolId == null || schools.selectById(schoolId) == null) { throw new BizException(ErrorCode.BAD_REQUEST, "请选择有效学校"); }
    }

    private String nickname() {
        return "「" + LOCATIONS.get(random.nextInt(LOCATIONS.size())) + "的"
                + ANIMALS.get(random.nextInt(ANIMALS.size())) + " #"
                + String.format("%03d", random.nextInt(1000)) + "」";
    }

    public TreeholePostVO create(CreateReq req) {
        Long schoolId = school();
        Long authorId = UserContext.requireUserId();
        if(Boolean.TRUE.equals(mapper.banned(schoolId,authorId))) throw new BizException(ErrorCode.FORBIDDEN,"你的树洞发言权限已暂停，其他模块不受影响");
        Post post = new Post();
        post.setSchoolId(schoolId); post.setAuthorId(authorId); post.setType("treehole");
        post.setTitle(""); post.setContent(req.content());
        post.setStatus("visible"); post.setHidden(false); post.setHugCount(0);
        post.setAnonymousNickname(nickname());
        mapper.insert(post);
        return toVO(post, false);
    }

    public PageVO<TreeholePostVO> list(int page, int size) {
        Long schoolId = school();
        Long userId = UserContext.requireUserId();
        page(page, size);
        List<TreeholeRow> rows = mapper.feed(schoolId, (page - 1) * size, size);
        Set<Long> hugged = rows.isEmpty()?Set.of():new HashSet<>(mapper.huggedPostIds(schoolId, userId,
                rows.stream().map(TreeholeRow::getId).toList()));
        List<TreeholePostVO> items = rows.stream().map(row -> toVO(row, hugged)).toList();
        return new PageVO<>(items, mapper.feedCount(schoolId), page, size);
    }

    public TreeholePostVO detail(Long id) {
        Long schoolId = school();
        Long userId = UserContext.requireUserId();
        Post post = requireVisible(schoolId, id);
        return toVO(post, mapper.hugged(schoolId, userId, id) > 0);
    }

    @Transactional
    public TreeholePostVO hug(Long id) {
        Long schoolId = school();
        Long userId = UserContext.requireUserId();
        requireVisible(schoolId, id);
        if (mapper.hugged(schoolId, userId, id) == 0) {
            try {
                mapper.insertHug(IdWorker.getId(), schoolId, id, userId, now());
                mapper.incHug(schoolId, id, now());
            } catch (DuplicateKeyException e) {
                // 并发下同帖同人重复抱抱，唯一键兜底：忽略，不重复计数
            }
        }
        return toVO(requireVisible(schoolId, id), true);
    }

    @Transactional
    public TreeholePostVO unhug(Long id) {
        Long schoolId = school();
        Long userId = UserContext.requireUserId();
        requireVisible(schoolId, id);
        int removed = mapper.deleteHug(schoolId, id, userId);
        if (removed == 1) { mapper.decHug(schoolId, id, now()); }
        return toVO(requireVisible(schoolId, id), false);
    }

    public void report(Long postId, ReportReq req) {
        Long schoolId = school();
        Long userId = UserContext.requireUserId();
        requireVisible(schoolId, postId);
        if (mapper.pendingReport(postId, userId) > 0) { throw new BizException(TreeholeErrorCode.REPORT_DUPLICATE); }
        mapper.insertReport(IdWorker.getId(), schoolId, postId, userId, req.reason().trim(), now());
    }

    public PageVO<TreeholeReportVO> adminReports(Long schoolId, String status, int page, int size) {
        adminSchool(schoolId); page(page, size);
        String clean = status == null ? null : status.trim();
        if (clean != null && !Set.of("pending", "handled").contains(clean)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "未知举报状态");
        }
        List<TreeholeReportVO> items = mapper.reports(schoolId, clean == null || clean.isEmpty() ? null : clean,
                (page - 1) * size, size).stream().map(this::toReportVO).toList();
        return new PageVO<>(items, mapper.reportCount(schoolId, clean == null || clean.isEmpty() ? null : clean), page, size);
    }

    @Transactional
    public void adminResolve(Long id, ResolveReq req) {
        Long schoolId = req.schoolId();
        adminSchool(schoolId);
        if (!ACTIONS.contains(req.action())) { throw new BizException(TreeholeErrorCode.UNKNOWN_ACTION); }
        ReportRow report = mapper.lockReport(schoolId, id);
        if (report == null) { throw new BizException(TreeholeErrorCode.REPORT_NOT_FOUND); }
        if (!"pending".equals(report.getStatus())) { throw new BizException(TreeholeErrorCode.REPORT_HANDLED); }
        Post post = mapper.post(schoolId, report.getPostId());
        if (post == null) { throw new BizException(TreeholeErrorCode.POST_NOT_FOUND); }
        String reason = "举报处理：" + report.getReason();
        if ("hide".equals(req.action())) {
            mapper.hidePost(schoolId, post.getId(), reason, now());
        } else if ("ban".equals(req.action())) {
            mapper.updateBan(schoolId, post.getAuthorId(), now());
            mapper.hidePost(schoolId, post.getId(), reason, now());
        }
        mapper.resolvedBy(schoolId,id,UserContext.requireUserId());
        workflows.audit(schoolId,"treehole-resolve",id,req.note()==null?req.action():req.note(),"pending",req.action());
        if (mapper.resolveReport(schoolId, id, req.action(), req.note(), now()) != 1) {
            throw new BizException(TreeholeErrorCode.REPORT_HANDLED);
        }
    }

    public PageVO<TreeholeAdminPostVO> adminPosts(Long schoolId, int page, int size) {
        adminSchool(schoolId); page(page, size);
        List<TreeholeAdminPostVO> items = mapper.adminPosts(schoolId, (page - 1) * size, size).stream()
                .map(this::toAdminPostVO).toList();
        return new PageVO<>(items, mapper.adminPostCount(schoolId), page, size);
    }

    private Post requireVisible(Long schoolId, Long id) {
        Post post = mapper.post(schoolId, id);
        if (post == null || Boolean.TRUE.equals(post.getHidden())) {
            throw new BizException(TreeholeErrorCode.POST_NOT_FOUND);
        }
        return post;
    }

    private TreeholePostVO toVO(TreeholeRow row, Set<Long> hugged) {
        return new TreeholePostVO(row.getId().toString(), row.getAnonymousNickname(), row.getContent(),
                row.getHugCount() == null ? 0 : row.getHugCount(), hugged.contains(row.getId()), row.getCreatedAt());
    }

    private TreeholePostVO toVO(Post post, boolean huggedByMe) {
        return new TreeholePostVO(post.getId().toString(), post.getAnonymousNickname(), post.getContent(),
                post.getHugCount() == null ? 0 : post.getHugCount(), huggedByMe, post.getCreatedAt());
    }

    private TreeholeReportVO toReportVO(ReportRow row) {
        return new TreeholeReportVO(row.getId().toString(), row.getPostId().toString(),
                row.getReporterId().toString(), row.getReporterNickname(), row.getAnonymousNickname(),
                row.getReason(), row.getStatus(), row.getAction(), row.getNote(), row.getCreatedAt());
    }

    private TreeholeAdminPostVO toAdminPostVO(AdminPostRow row) {
        return new TreeholeAdminPostVO(row.getId().toString(), row.getAuthorId().toString(),
                row.getAuthorNickname(), row.getAuthorEmail(), row.getAnonymousNickname(), row.getContent(),
                row.getHugCount() == null ? 0 : row.getHugCount(), Boolean.TRUE.equals(row.getHidden()),
                row.getModerationReason(), row.getCreatedAt());
    }
}
