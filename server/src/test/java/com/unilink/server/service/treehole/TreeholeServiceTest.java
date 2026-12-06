package com.unilink.server.service.treehole;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.unilink.server.common.*;
import com.unilink.server.dto.treehole.TreeholeDtos.*;
import com.unilink.server.entity.School;
import com.unilink.server.entity.buddy.BuddyModels.Post;
import com.unilink.server.entity.treehole.TreeholeModels.*;
import com.unilink.server.mapper.SchoolMapper;
import com.unilink.server.mapper.interaction.PostInteractionMapper;
import com.unilink.server.mapper.treehole.TreeholeMapper;
import java.lang.reflect.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DuplicateKeyException;

class TreeholeServiceTest {
    TreeholeMapper mapper;
    SchoolMapper schools;
    TreeholeService service;
    Post post;
    LocalDateTime now;

    @BeforeEach
    void setup() {
        mapper = mock(TreeholeMapper.class);
        schools = mock(SchoolMapper.class);
        Clock clock = Clock.fixed(Instant.parse("2026-10-03T04:00:00Z"), TimeZones.SHANGHAI);
        now = LocalDateTime.now(clock);
        service = new TreeholeService(mapper, schools, clock, new Random(42));
        org.springframework.test.util.ReflectionTestUtils.setField(service,"workflows",mock(com.unilink.server.service.activity.ActivityService.class));
        UserContext.set(2L, 1L, "user", "approved");
        post = new Post(); post.setId(10L); post.setSchoolId(1L); post.setAuthorId(2L);
        post.setType("treehole"); post.setTitle(""); post.setHidden(false);
        post.setStatus("visible"); post.setContent("深夜 emo");
        post.setAnonymousNickname("「池塘边的鲨鱼 #007」"); post.setHugCount(3); post.setCreatedAt(now);
        when(mapper.post(1L, 10L)).thenReturn(post);
        when(schools.selectById(1L)).thenReturn(new School());
        doAnswer(call -> { Post p = call.getArgument(0); p.setId(10L); return 1; }).when(mapper).insert(any(Post.class));
    }
    @AfterEach void clear() { UserContext.clear(); }

    private Post createdPost() {
        ArgumentCaptor<Post> cap = ArgumentCaptor.forClass(Post.class);
        verify(mapper).insert(cap.capture());
        return cap.getValue();
    }

    /** 红线：前台 VO 只允许匿名字段，用反射断言不含任何真实身份字段 */
    private void assertNoIdentityFields(Class<?> vo) {
        for (RecordComponent c : vo.getRecordComponents()) {
            String name = c.getName();
            assertFalse(name.contains("author") || name.contains("user") || name.contains("email")
                    || name.contains("phone") || name.contains("realName"), "VO 泄露真实身份字段: " + name);
        }
    }

    @Test void createGeneratesAnonymousNicknameAndTreeholeDefaults() {
        TreeholePostVO vo = service.create(new CreateReq("好想家"));
        Post saved = createdPost();
        assertTrue(saved.getAnonymousNickname().matches("「[^」]+的[^」]+ #\\d{3}」"), saved.getAnonymousNickname());
        assertEquals("treehole", saved.getType());
        assertEquals("", saved.getTitle());
        assertEquals("visible", saved.getStatus());
        assertFalse(saved.getHidden());
        assertEquals(0, saved.getHugCount());
        assertEquals(saved.getAnonymousNickname(), vo.anonymousNickname());
        assertNoIdentityFields(TreeholePostVO.class);
    }

    @Test void createKeepsUploadedImagesAndAllowsImageOnlyPost() {
        TreeholeImageStorage storage = mock(TreeholeImageStorage.class);
        String name = "0123456789abcdef0123456789abcdef.jpg";
        when(storage.exists(name)).thenReturn(true);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "images", storage);

        TreeholePostVO vo = service.create(new CreateReq("  ", "日常", List.of("/treehole/images/" + name, name)));

        Post saved = createdPost();
        assertEquals("", saved.getContent());
        assertEquals("[\"" + name + "\"]", saved.getImages());
        assertEquals(List.of("/treehole/images/" + name), vo.images());
        assertNoIdentityFields(TreeholePostVO.class);
    }

    @Test void createRejectsEmptyPostAndUnknownImages() {
        TreeholeImageStorage storage = mock(TreeholeImageStorage.class);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "images", storage);
        assertThrows(BizException.class, () -> service.create(new CreateReq(" ", null, List.of())));
        assertThrows(BizException.class,
                () -> service.create(new CreateReq("看图", null, List.of("../../etc/passwd"))));
        verify(mapper, never()).insert(any(Post.class));
    }

    @Test void imageUrlsIgnoreAnythingButStrictFileNames() {
        assertEquals(List.of(), TreeholeService.imageUrls(null));
        assertEquals(List.of("/treehole/images/0123456789abcdef0123456789abcdef.png"),
                TreeholeService.imageUrls("[\"0123456789abcdef0123456789abcdef.png\",\"../x.exe\"]"));
    }

    @Test void unverifiedUserCannotPost() {
        UserContext.set(2L, 1L, "user", "pending");
        assertEquals(40300, assertThrows(BizException.class, () -> service.create(new CreateReq("x"))).getCode());
    }

    @Test void listOnlyCarriesAnonymousFields() {
        TreeholeRow row = new TreeholeRow();
        row.setId(10L); row.setAnonymousNickname("「池塘边的鲨鱼 #007」");
        row.setContent("深夜 emo"); row.setHugCount(3); row.setHidden(false); row.setCreatedAt(now);
        when(mapper.feed(1L, null, "latest", 0, 20)).thenReturn(List.of(row));
        when(mapper.huggedPostIds(eq(1L), eq(2L), any())).thenReturn(List.of());
        when(mapper.feedCount(1L, null)).thenReturn(1L);
        PageVO<TreeholePostVO> page = service.list(1, 20);
        assertEquals(1, page.total());
        TreeholePostVO vo = page.items().get(0);
        assertEquals("「池塘边的鲨鱼 #007」", vo.anonymousNickname());
        assertFalse(vo.huggedByMe());
        assertNoIdentityFields(TreeholePostVO.class);
    }

    @Test void listMarksHuggedByMe() {
        TreeholeRow row = new TreeholeRow();
        row.setId(10L); row.setAnonymousNickname("「池塘边的鲨鱼 #007」"); row.setContent("x"); row.setCreatedAt(now);
        when(mapper.feed(1L, null, "latest", 0, 20)).thenReturn(List.of(row));
        when(mapper.huggedPostIds(eq(1L), eq(2L), any())).thenReturn(List.of(10L));
        when(mapper.feedCount(1L, null)).thenReturn(1L);
        assertTrue(service.list(1, 20).items().get(0).huggedByMe());
    }

    @Test void hiddenPostIsInvisible() {
        post.setHidden(true);
        assertEquals(30901, assertThrows(BizException.class, () -> service.detail(10L)).getCode());
        assertEquals(30901, assertThrows(BizException.class, () -> service.hug(10L)).getCode());
    }

    @Test void crossSchoolPostIsNotFound() {
        UserContext.set(2L, 2L, "user", "approved");
        assertEquals(30901, assertThrows(BizException.class, () -> service.detail(10L)).getCode());
    }

    @Test void detailExposesHugState() {
        when(mapper.hugged(1L, 2L, 10L)).thenReturn(1);
        TreeholePostVO vo = service.detail(10L);
        assertTrue(vo.huggedByMe());
        assertEquals(3, vo.hugCount());
    }

    @Test void hugCountsOnlyOnFirstHug() {
        when(mapper.hugged(1L, 2L, 10L)).thenReturn(0);
        service.hug(10L);
        verify(mapper).insertHug(anyLong(), eq(1L), eq(10L), eq(2L), any());
        verify(mapper).incHug(eq(1L), eq(10L), any());
        when(mapper.hugged(1L, 2L, 10L)).thenReturn(1);
        service.hug(10L);
        verify(mapper, times(1)).insertHug(anyLong(), eq(1L), eq(10L), eq(2L), any());
        verify(mapper, times(1)).incHug(eq(1L), eq(10L), any());
    }

    @Test void hugDuplicateRaceIsIgnored() {
        when(mapper.hugged(1L, 2L, 10L)).thenReturn(0);
        doThrow(new DuplicateKeyException("dup")).when(mapper)
                .insertHug(anyLong(), eq(1L), eq(10L), eq(2L), any());
        TreeholePostVO vo = service.hug(10L);
        verify(mapper, never()).incHug(eq(1L), eq(10L), any());
        assertTrue(vo.huggedByMe());
    }

    @Test void unhugDecrementsOnlyWhenRemoved() {
        when(mapper.deleteHug(1L, 10L, 2L)).thenReturn(1);
        service.unhug(10L);
        verify(mapper).decHug(eq(1L), eq(10L), any());
        when(mapper.deleteHug(1L, 10L, 2L)).thenReturn(0);
        TreeholePostVO vo = service.unhug(10L);
        verify(mapper, times(1)).decHug(eq(1L), eq(10L), any());
        assertFalse(vo.huggedByMe());
    }

    @Test void reportTrimsReasonAndStoresIt() {
        when(mapper.pendingReport(10L, 2L)).thenReturn(0);
        service.report(10L, new ReportReq("  广告骚扰  "));
        verify(mapper).insertReport(anyLong(), eq(1L), eq(10L), eq(2L), eq("广告骚扰"), any());
    }

    @Test void duplicatePendingReportRejected() {
        when(mapper.pendingReport(10L, 2L)).thenReturn(1);
        assertEquals(30904, assertThrows(BizException.class, () -> service.report(10L, new ReportReq("广告"))).getCode());
    }

    @Test void reportOnHiddenPostRejected() {
        post.setHidden(true);
        assertEquals(30901, assertThrows(BizException.class, () -> service.report(10L, new ReportReq("广告"))).getCode());
    }

    @Test void pageBoundsRejected() {
        assertEquals(40000, assertThrows(BizException.class, () -> service.list(0, 20)).getCode());
        assertEquals(40000, assertThrows(BizException.class, () -> service.list(1, 51)).getCode());
    }

    private ReportRow pendingReport() {
        ReportRow row = new ReportRow();
        row.setId(5L); row.setPostId(10L); row.setReporterId(3L);
        row.setReporterNickname("小检"); row.setReason("色情低俗"); row.setStatus("pending");
        row.setCreatedAt(now);
        return row;
    }

    private void asAdmin() { UserContext.set(1L, 1L, "admin", "approved"); }

    @Test void adminResolveHideHidesPost() {
        asAdmin();
        when(mapper.lockReport(1L, 5L)).thenReturn(pendingReport());
        when(mapper.resolveReport(eq(1L), eq(5L), eq("hide"), isNull(), any())).thenReturn(1);
        service.adminResolve(5L, new ResolveReq(1L, "hide", null));
        verify(mapper).hidePost(eq(1L), eq(10L), eq("举报处理：色情低俗"), any());
        verify(mapper, never()).updateBan(anyLong(), anyLong(), any());
    }

    @Test void adminResolveBanBansAuthorAndHidesPost() {
        asAdmin();
        when(mapper.lockReport(1L, 5L)).thenReturn(pendingReport());
        when(mapper.resolveReport(eq(1L), eq(5L), eq("ban"), isNull(), any())).thenReturn(1);
        service.adminResolve(5L, new ResolveReq(1L, "ban", null));
        verify(mapper).updateBan(eq(1L), eq(2L), any());
        verify(mapper).hidePost(eq(1L), eq(10L), any(), any());
    }

    @Test void adminResolveWarnOnlyRecords() {
        asAdmin();
        when(mapper.lockReport(1L, 5L)).thenReturn(pendingReport());
        when(mapper.resolveReport(eq(1L), eq(5L), eq("warn"), eq("请注意言行"), any())).thenReturn(1);
        service.adminResolve(5L, new ResolveReq(1L, "warn", "请注意言行"));
        verify(mapper, never()).hidePost(anyLong(), anyLong(), any(), any());
        verify(mapper, never()).updateBan(anyLong(), anyLong(), any());
        verify(mapper).resolveReport(1L, 5L, "warn", "请注意言行", now);
    }

    private PostInteractionMapper commentFixture(long authorId) {
        PostInteractionMapper interactions = mock(PostInteractionMapper.class);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "interactions", interactions);
        com.unilink.server.entity.interaction.InteractionModels.CommentRef ref =
                new com.unilink.server.entity.interaction.InteractionModels.CommentRef();
        ref.setId(50L); ref.setPostId(10L); ref.setAuthorId(authorId); ref.setAnonymousName("同学A"); ref.setHidden(false);
        when(interactions.comment(1L, 50L)).thenReturn(ref);
        return interactions;
    }

    @Test void reportCommentStoresCommentTarget() {
        commentFixture(3L);
        service.reportComment(50L, new ReportReq(" 人身攻击 "));
        verify(mapper).insertCommentReport(anyLong(), eq(1L), eq(10L), eq(50L), eq(2L), eq("人身攻击"), any());
        verify(mapper, never()).insertReport(anyLong(), anyLong(), anyLong(), anyLong(), any(), any());
    }

    @Test void reportOwnOrDuplicateCommentRejected() {
        commentFixture(2L);
        assertEquals(40000, assertThrows(BizException.class,
                () -> service.reportComment(50L, new ReportReq("其他"))).getCode());
        commentFixture(3L);
        when(mapper.pendingCommentReport(50L, 2L)).thenReturn(1);
        assertEquals(30904, assertThrows(BizException.class,
                () -> service.reportComment(50L, new ReportReq("其他"))).getCode());
    }

    @Test void resolvingCommentReportHidesOnlyThatComment() {
        asAdmin();
        PostInteractionMapper interactions = commentFixture(3L);
        ReportRow report = pendingReport(); report.setCommentId(50L);
        when(mapper.lockReport(1L, 5L)).thenReturn(report);
        when(interactions.hideComment(1L, 50L)).thenReturn(1);
        when(mapper.resolveReport(eq(1L), eq(5L), eq("ban"), isNull(), any())).thenReturn(1);
        service.adminResolve(5L, new ResolveReq(1L, "ban", null));
        verify(mapper).updateBan(eq(1L), eq(3L), any());
        verify(interactions).decComment(eq(1L), eq(10L), any());
        verify(mapper, never()).hidePost(anyLong(), anyLong(), any(), any());
    }

    @Test void adminResolveUnknownActionRejected() {
        asAdmin();
        assertEquals(30905, assertThrows(BizException.class,
                () -> service.adminResolve(5L, new ResolveReq(1L, "delete", null))).getCode());
    }

    @Test void adminResolveMissingReportRejected() {
        asAdmin();
        assertEquals(30902, assertThrows(BizException.class,
                () -> service.adminResolve(5L, new ResolveReq(1L, "warn", null))).getCode());
    }

    @Test void adminResolveHandledReportRejected() {
        asAdmin();
        ReportRow handled = pendingReport(); handled.setStatus("handled");
        when(mapper.lockReport(1L, 5L)).thenReturn(handled);
        assertEquals(30903, assertThrows(BizException.class,
                () -> service.adminResolve(5L, new ResolveReq(1L, "warn", null))).getCode());
    }

    @Test void nonAdminCannotManage() {
        assertEquals(40300, assertThrows(BizException.class,
                () -> service.adminReports(1L, "pending", 1, 20)).getCode());
        assertEquals(40300, assertThrows(BizException.class,
                () -> service.adminResolve(5L, new ResolveReq(1L, "warn", null))).getCode());
        assertEquals(40300, assertThrows(BizException.class,
                () -> service.adminPosts(1L, 1, 20)).getCode());
    }

    @Test void adminRequiresValidSchool() {
        asAdmin();
        assertEquals(40000, assertThrows(BizException.class,
                () -> service.adminReports(99L, "pending", 1, 20)).getCode());
    }

    @Test void adminReportsRejectUnknownStatus() {
        asAdmin();
        assertEquals(40000, assertThrows(BizException.class,
                () -> service.adminReports(1L, "mystery", 1, 20)).getCode());
    }

    @Test void adminReportsMapRows() {
        asAdmin();
        when(mapper.reports(eq(1L), eq("pending"), anyInt(), anyInt())).thenReturn(List.of(pendingReport()));
        when(mapper.reportCount(1L, "pending")).thenReturn(1L);
        PageVO<TreeholeReportVO> page = service.adminReports(1L, "pending", 1, 20);
        assertEquals(1, page.total());
        assertEquals("10", page.items().get(0).postId());
        assertEquals("色情低俗", page.items().get(0).reason());
    }

    @Test void adminPostsTraceRealAuthor() {
        asAdmin();
        AdminPostRow row = new AdminPostRow();
        row.setId(10L); row.setAuthorId(2L); row.setAuthorNickname("李锦涛"); row.setAuthorEmail("lijt@x.edu");
        row.setAnonymousNickname("「池塘边的鲨鱼 #007」"); row.setContent("深夜 emo");
        row.setHugCount(3); row.setHidden(false); row.setCreatedAt(now);
        when(mapper.adminPosts(1L, 0, 20)).thenReturn(List.of(row));
        when(mapper.adminPostCount(1L)).thenReturn(1L);
        TreeholeAdminPostVO vo = service.adminPosts(1L, 1, 20).items().get(0);
        assertEquals("李锦涛", vo.authorNickname());
        assertEquals("lijt@x.edu", vo.authorEmail());
        assertEquals("「池塘边的鲨鱼 #007」", vo.anonymousNickname());
    }

    private PostInteractionMapper interactions() {
        PostInteractionMapper interactions = mock(PostInteractionMapper.class);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "interactions", interactions);
        when(interactions.lockPost(1L, 10L, "treehole")).thenReturn(post);
        return interactions;
    }

    @Test void hostCommentIsNamedHost() {
        PostInteractionMapper interactions = interactions();
        TreeholeCommentVO vo = service.comment(10L, new CommentReq("谢谢大家", null));
        assertEquals("洞主", vo.anonymousName());
        assertTrue(vo.host());
        verify(interactions).insertComment(anyLong(), eq(1L), eq(10L), eq(2L), eq("谢谢大家"), eq("洞主"), isNull(), eq(now));
        verify(interactions).incComment(1L, 10L, now);
        assertNoIdentityFields(TreeholeCommentVO.class);
    }

    @Test void guestCommentersGetStableSequentialNames() {
        PostInteractionMapper interactions = interactions();
        UserContext.set(3L, 1L, "user", "approved");
        when(interactions.guestCommenters(1L, 10L, 2L)).thenReturn(1);
        assertEquals("同学B", service.comment(10L, new CommentReq("抱抱你", null)).anonymousName());

        when(interactions.existingAnonymousName(1L, 10L, 3L)).thenReturn("同学B");
        assertEquals("同学B", service.comment(10L, new CommentReq("再来一句", null)).anonymousName());
    }

    @Test void replyCarriesTargetAnonymousNameOnly() {
        PostInteractionMapper interactions = interactions();
        UserContext.set(3L, 1L, "user", "approved");
        com.unilink.server.entity.interaction.InteractionModels.CommentRef target =
                new com.unilink.server.entity.interaction.InteractionModels.CommentRef();
        target.setId(50L); target.setPostId(10L); target.setAuthorId(2L); target.setAnonymousName("洞主"); target.setHidden(false);
        when(interactions.comment(1L, 50L)).thenReturn(target);
        TreeholeCommentVO vo = service.comment(10L, new CommentReq("同感", 50L));
        assertEquals("洞主", vo.replyToName());
        assertEquals("同学A", vo.anonymousName());
    }

    @Test void bannedUserCannotComment() {
        interactions();
        when(mapper.banned(1L, 2L)).thenReturn(true);
        assertEquals(40300, assertThrows(BizException.class,
                () -> service.comment(10L, new CommentReq("x", null))).getCode());
    }

    @Test void unknownTopicRejected() {
        assertEquals(40000, assertThrows(BizException.class,
                () -> service.create(new CreateReq("x", "八卦"))).getCode());
        service.create(new CreateReq("x", "学业"));
        assertEquals("学业", createdPost().getTopic());
    }
}
