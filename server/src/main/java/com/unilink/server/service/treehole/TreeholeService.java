package com.unilink.server.service.treehole;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.unilink.server.common.*;
import com.unilink.server.dto.treehole.TreeholeDtos.*;
import com.unilink.server.entity.buddy.BuddyModels.Post;
import com.unilink.server.entity.treehole.TreeholeModels.*;
import com.unilink.server.entity.interaction.InteractionModels.*;
import com.unilink.server.mapper.SchoolMapper;
import com.unilink.server.mapper.interaction.PostInteractionMapper;
import com.unilink.server.mapper.treehole.TreeholeMapper;
import com.unilink.server.treehole.TreeholeErrorCode;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class TreeholeService {
    private static final List<String> LOCATIONS = List.of(
            "池塘边", "图书馆", "教学楼", "操场", "食堂", "湖边", "天台", "林荫道", "体育馆", "实验室");
    private static final List<String> ANIMALS = List.of(
            "鲨鱼", "猫", "刺猬", "企鹅", "狐狸", "考拉", "兔子", "海豚", "猫头鹰", "水獭");
    private static final Set<String> ACTIONS = Set.of("hide", "warn", "ban", "dismiss");
    /** 参考北大树洞的话题标签：发帖时可选，列表可按话题筛选 */
    public static final List<String> TOPICS = List.of("日常", "学业", "情感", "求助", "吐槽", "失物招领");
    private static final Set<String> SORTS = Set.of("latest", "hot", "replied");
    private static final String HOST_NAME = "洞主";
    static final String IMAGE_PATH = "/treehole/images/";
    static final int MAX_IMAGES = 3;

    private final TreeholeMapper mapper;
    private final SchoolMapper schools;
    private final Clock clock;
    private final Random random;
    @Autowired private com.unilink.server.service.activity.ActivityService workflows;
    @Autowired private PostInteractionMapper interactions;
    @Autowired(required = false) private com.unilink.server.service.UserModerationService moderation;
    @Autowired(required = false) private TreeholeImageStorage images;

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
        if (moderation != null) { moderation.requireCanSpeak(authorId); }
        if(Boolean.TRUE.equals(mapper.banned(schoolId,authorId))) throw new BizException(ErrorCode.FORBIDDEN,"你的树洞发言权限已暂停，其他模块不受影响");
        String content = req.content() == null ? "" : req.content().trim();
        List<String> imageNames = imageNames(req.images());
        if (content.isEmpty() && imageNames.isEmpty()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "写点什么或配一张图片吧");
        }
        Post post = new Post();
        post.setSchoolId(schoolId); post.setAuthorId(authorId); post.setType("treehole");
        post.setTitle(""); post.setContent(content);
        post.setImages(imagesJson(imageNames));
        post.setTopic(topic(req.topic()));
        post.setStatus("visible"); post.setHidden(false); post.setHugCount(0); post.setCommentCount(0);
        post.setAnonymousNickname(nickname());
        mapper.insert(post);
        return toVO(post, false);
    }

    /** 树洞配图先上传拿到地址再随帖子提交；被暂停树洞发言的同学同样不能上传。 */
    public ImageVO uploadImage(MultipartFile file) {
        Long schoolId = school();
        Long userId = UserContext.requireUserId();
        if (moderation != null) { moderation.requireCanSpeak(userId); }
        if (Boolean.TRUE.equals(mapper.banned(schoolId, userId))) {
            throw new BizException(ErrorCode.FORBIDDEN, "你的树洞发言权限已暂停，其他模块不受影响");
        }
        return new ImageVO(IMAGE_PATH + requireImages().store(file));
    }

    public TreeholeImageStorage.StoredImage image(String name) {
        return requireImages().load(name);
    }

    private TreeholeImageStorage requireImages() {
        if (images == null) { throw new BizException(ErrorCode.BAD_REQUEST, "图片服务未启用"); }
        return images;
    }

    /** 接受上传接口返回的地址或纯文件名，去重后校验文件确实存在，防止引用任意路径。 */
    private List<String> imageNames(List<String> raw) {
        if (raw == null || raw.isEmpty()) { return List.of(); }
        LinkedHashSet<String> names = new LinkedHashSet<>();
        for (String value : raw) {
            if (value == null || value.isBlank()) { continue; }
            String name = value.trim();
            int slash = name.lastIndexOf('/');
            if (slash >= 0) { name = name.substring(slash + 1); }
            if (!requireImages().exists(name)) {
                throw new BizException(ErrorCode.BAD_REQUEST, "图片不存在，请重新上传");
            }
            names.add(name);
        }
        if (names.size() > MAX_IMAGES) { throw new BizException(ErrorCode.BAD_REQUEST, "最多上传 3 张图片"); }
        return List.copyOf(names);
    }

    /** 文件名只含 [0-9a-f.] 与扩展名，直接拼成 JSON 数组无需转义。 */
    static String imagesJson(List<String> names) {
        if (names.isEmpty()) { return null; }
        StringJoiner json = new StringJoiner("\",\"", "[\"", "\"]");
        names.forEach(json::add);
        return json.toString();
    }

    /** 从 images 列解析出合法文件名并转成可访问地址；只认严格的文件名格式，其他内容一律忽略。 */
    static List<String> imageUrls(String json) {
        if (json == null || json.isBlank()) { return List.of(); }
        List<String> urls = new ArrayList<>();
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("[0-9a-f]{32}\\.(?:jpg|png|gif|webp)").matcher(json);
        while (m.find()) { urls.add(IMAGE_PATH + m.group()); }
        return urls;
    }

    public PageVO<TreeholePostVO> list(int page, int size) { return list(page, size, null, "latest"); }

    public PageVO<TreeholePostVO> list(int page, int size, String topic, String sort) {
        Long schoolId = school();
        Long userId = UserContext.requireUserId();
        page(page, size);
        String cleanTopic = topic(topic);
        String cleanSort = sort == null || sort.isBlank() ? "latest" : sort.trim();
        if (!SORTS.contains(cleanSort)) { throw new BizException(ErrorCode.BAD_REQUEST, "未知排序方式"); }
        List<TreeholeRow> rows = mapper.feed(schoolId, cleanTopic, cleanSort, (page - 1) * size, size);
        Set<Long> hugged = rows.isEmpty()?Set.of():new HashSet<>(mapper.huggedPostIds(schoolId, userId,
                rows.stream().map(TreeholeRow::getId).toList()));
        List<TreeholePostVO> items = rows.stream().map(row -> toVO(row, hugged)).toList();
        return new PageVO<>(items, mapper.feedCount(schoolId, cleanTopic), page, size);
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

    public List<String> topics() { return TOPICS; }

    public List<TreeholeCommentVO> comments(Long postId) {
        Long schoolId = school();
        Long userId = UserContext.requireUserId();
        requireVisible(schoolId, postId);
        return interactions.anonymousComments(schoolId, postId, userId).stream().map(this::toCommentVO).toList();
    }

    /**
     * 匿名评论（参考北大树洞「洞主 / Alice / Bob」）：同一帖子内同一人的称呼固定，
     * 帖主显示为「洞主」，其他人按首次评论顺序依次为「同学A、同学B…」。锁帖子行保证并发下编号不重复。
     */
    @Transactional
    public TreeholeCommentVO comment(Long postId, CommentReq req) {
        Long schoolId = school();
        Long userId = UserContext.requireUserId();
        if (moderation != null) { moderation.requireCanSpeak(userId); }
        if (Boolean.TRUE.equals(mapper.banned(schoolId, userId))) {
            throw new BizException(ErrorCode.FORBIDDEN, "你的树洞发言权限已暂停，其他模块不受影响");
        }
        Post post = interactions.lockPost(schoolId, postId, "treehole");
        if (post == null || Boolean.TRUE.equals(post.getHidden())) { throw new BizException(TreeholeErrorCode.POST_NOT_FOUND); }
        String content = req.content().trim();
        if (content.isEmpty()) { throw new BizException(ErrorCode.BAD_REQUEST, "评论内容不能为空"); }
        String replyTo = null;
        if (req.replyToId() != null) {
            CommentRef target = interactions.comment(schoolId, req.replyToId());
            if (target == null || !postId.equals(target.getPostId()) || Boolean.TRUE.equals(target.getHidden())) {
                throw new BizException(ErrorCode.BAD_REQUEST, "回复的评论不存在");
            }
            replyTo = target.getAnonymousName();
        }
        String name = anonymousName(schoolId, post, userId);
        long id = IdWorker.getId();
        LocalDateTime time = now();
        interactions.insertComment(id, schoolId, postId, userId, content, name, replyTo, time);
        interactions.incComment(schoolId, postId, time);
        return new TreeholeCommentVO(Long.toString(id), name, content, replyTo, HOST_NAME.equals(name), true, time);
    }

    private String anonymousName(Long schoolId, Post post, Long userId) {
        if (userId.equals(post.getAuthorId())) { return HOST_NAME; }
        String existing = interactions.existingAnonymousName(schoolId, post.getId(), userId);
        if (existing != null) { return existing; }
        int index = interactions.guestCommenters(schoolId, post.getId(), post.getAuthorId());
        return index < 26 ? "同学" + (char) ('A' + index) : "同学" + (index + 1);
    }

    private String topic(String value) {
        if (value == null || value.isBlank()) { return null; }
        String clean = value.trim();
        if (!TOPICS.contains(clean)) { throw new BizException(ErrorCode.BAD_REQUEST, "未知树洞话题"); }
        return clean;
    }

    public void report(Long postId, ReportReq req) {
        Long schoolId = school();
        Long userId = UserContext.requireUserId();
        requireVisible(schoolId, postId);
        if (mapper.pendingReport(postId, userId) > 0) { throw new BizException(TreeholeErrorCode.REPORT_DUPLICATE); }
        mapper.insertReport(IdWorker.getId(), schoolId, postId, userId, req.reason().trim(), now());
    }

    /** 举报帖下某条回复：回复与所在帖子都须可见，同一人对同一回复只能有一条待处理举报。 */
    public void reportComment(Long commentId, ReportReq req) {
        Long schoolId = school();
        Long userId = UserContext.requireUserId();
        CommentRef comment = interactions.comment(schoolId, commentId);
        if (comment == null || Boolean.TRUE.equals(comment.getHidden())) {
            throw new BizException(ErrorCode.NOT_FOUND, "回复不存在或已下架");
        }
        requireVisible(schoolId, comment.getPostId());
        if (userId.equals(comment.getAuthorId())) { throw new BizException(ErrorCode.BAD_REQUEST, "不能举报自己的回复"); }
        if (mapper.pendingCommentReport(commentId, userId) > 0) {
            throw new BizException(TreeholeErrorCode.REPORT_DUPLICATE, "你已举报过这条回复，请等待处理");
        }
        mapper.insertCommentReport(IdWorker.getId(), schoolId, comment.getPostId(), commentId, userId,
                req.reason().trim(), now());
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
        if (report.getCommentId() != null) {
            // 举报的是回复：下架 / 封禁只作用于这条回复及其作者，不动帖子本身。
            CommentRef comment = interactions.comment(schoolId, report.getCommentId());
            if (comment == null) { throw new BizException(ErrorCode.NOT_FOUND, "回复不存在"); }
            if ("ban".equals(req.action())) { mapper.updateBan(schoolId, comment.getAuthorId(), now()); }
            if (("hide".equals(req.action()) || "ban".equals(req.action()))
                    && interactions.hideComment(schoolId, comment.getId()) == 1) {
                interactions.decComment(schoolId, comment.getPostId(), now());
            }
        } else if ("hide".equals(req.action())) {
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

    public List<TreeholeAdminCommentVO> adminComments(Long schoolId, Long postId) {
        adminSchool(schoolId);
        return interactions.adminComments(schoolId, postId).stream().map(row -> new TreeholeAdminCommentVO(
                row.getId().toString(), row.getPostId().toString(), row.getAuthorId().toString(),
                row.getAuthorNickname(), row.getAuthorEmail(), row.getAnonymousName(), row.getContent(),
                Boolean.TRUE.equals(row.getHidden()), row.getCreatedAt())).toList();
    }

    @Transactional
    public void adminHideComment(Long schoolId, Long commentId) {
        adminSchool(schoolId);
        CommentRef ref = interactions.comment(schoolId, commentId);
        if (ref == null) { throw new BizException(ErrorCode.NOT_FOUND, "评论不存在"); }
        if (interactions.hideComment(schoolId, commentId) == 1) {
            interactions.decComment(schoolId, ref.getPostId(), now());
            workflows.audit(schoolId, "treehole-comment-hide", commentId, "管理员下架评论", "visible", "hidden");
        }
    }

    private TreeholeCommentVO toCommentVO(AnonymousCommentRow row) {
        return new TreeholeCommentVO(row.getId().toString(), row.getAnonymousName(), row.getContent(),
                row.getReplyToName(), HOST_NAME.equals(row.getAnonymousName()), Boolean.TRUE.equals(row.getMine()),
                row.getCreatedAt());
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
                row.getHugCount() == null ? 0 : row.getHugCount(), hugged.contains(row.getId()), row.getCreatedAt(),
                row.getTopic(), row.getCommentCount() == null ? 0 : row.getCommentCount(), imageUrls(row.getImages()));
    }

    private TreeholePostVO toVO(Post post, boolean huggedByMe) {
        return new TreeholePostVO(post.getId().toString(), post.getAnonymousNickname(), post.getContent(),
                post.getHugCount() == null ? 0 : post.getHugCount(), huggedByMe, post.getCreatedAt(),
                post.getTopic(), post.getCommentCount() == null ? 0 : post.getCommentCount(), imageUrls(post.getImages()));
    }

    private TreeholeReportVO toReportVO(ReportRow row) {
        return new TreeholeReportVO(row.getId().toString(), row.getPostId().toString(),
                row.getReporterId().toString(), row.getReporterNickname(), row.getAnonymousNickname(),
                row.getReason(), row.getStatus(), row.getAction(), row.getNote(), row.getCreatedAt(),
                row.getPostContent(), row.getPostTopic(), Boolean.TRUE.equals(row.getPostHidden()),
                row.getPostModerationReason(), row.getPostCreatedAt(),
                row.getPostAuthorId() == null ? null : row.getPostAuthorId().toString(),
                row.getPostAuthorNickname(), row.getPostAuthorEmail(),
                row.getReportCount() == null ? 0 : row.getReportCount(),
                row.getCommentId() == null ? "post" : "comment",
                row.getCommentId() == null ? null : row.getCommentId().toString(),
                row.getCommentContent(), row.getCommentAnonymousName(), Boolean.TRUE.equals(row.getCommentHidden()),
                row.getCommentCreatedAt(), row.getCommentAuthorNickname(), row.getCommentAuthorEmail(),
                imageUrls(row.getPostImages()));
    }

    private TreeholeAdminPostVO toAdminPostVO(AdminPostRow row) {
        return new TreeholeAdminPostVO(row.getId().toString(), row.getAuthorId().toString(),
                row.getAuthorNickname(), row.getAuthorEmail(), row.getAnonymousNickname(), row.getContent(),
                row.getHugCount() == null ? 0 : row.getHugCount(), Boolean.TRUE.equals(row.getHidden()),
                row.getModerationReason(), row.getCreatedAt(), row.getTopic(),
                row.getCommentCount() == null ? 0 : row.getCommentCount(), imageUrls(row.getImages()));
    }
}
