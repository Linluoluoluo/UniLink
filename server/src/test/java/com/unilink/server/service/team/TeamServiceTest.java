package com.unilink.server.service.team;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.unilink.server.common.*;
import com.unilink.server.dto.team.TeamDtos.*;
import com.unilink.server.entity.team.TeamModels.*;
import com.unilink.server.mapper.SchoolMapper;
import com.unilink.server.mapper.team.TeamMapper;
import com.unilink.server.team.TeamErrorCode;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;

class TeamServiceTest {

    TeamMapper mapper;
    TeamService service;
    TeamRow teamRow;
    Application application;
    LocalDateTime now;

    @BeforeEach
    void setup() {
        mapper = mock(TeamMapper.class);
        Clock clock = Clock.fixed(Instant.parse("2026-10-16T04:00:00Z"), TimeZones.SHANGHAI);
        now = LocalDateTime.now(clock);
        service = new TeamService(mapper, mock(SchoolMapper.class), clock);
        UserContext.set(2L, 1L, "user", "approved");
        when(mapper.identityOf(eq(1L), anyLong())).thenReturn("student");
        when(mapper.skillTags(1L)).thenReturn(List.of(tag(101L, "数学建模"), tag(102L, "Python"), tag(103L, "论文写作")));
        when(mapper.skillTag(1L, 101L)).thenReturn(tag(101L, "数学建模"));
        when(mapper.skillTag(1L, 102L)).thenReturn(tag(102L, "Python"));
        when(mapper.competition(1L, 201L)).thenReturn(competition(201L, "数学建模竞赛"));
        when(mapper.competitions(1L)).thenReturn(List.of(competition(201L, "数学建模竞赛")));
        teamRow = team(2L, "recruiting");
        when(mapper.team(1L, 10L)).thenReturn(teamRow);
        when(mapper.lockTeam(1L, 10L)).thenReturn(teamRow);
        when(mapper.gap(1L,10L,501L)).thenReturn(gap(501L,101L,2,0));
        when(mapper.reserve(eq(1L),eq(501L),any())).thenReturn(1);
        application = application(3L, "pending", "[\"数学建模\"]");
        when(mapper.application(1L, 10L, 3L)).thenReturn(application);
    }

    @AfterEach
    void clear() { UserContext.clear(); }

    private SkillTag tag(Long id, String name) {
        SkillTag tag = new SkillTag();
        tag.setId(id); tag.setSchoolId(1L); tag.setName(name); tag.setPreset(true);
        return tag;
    }

    private Competition competition(Long id, String name) {
        Competition competition = new Competition();
        competition.setId(id); competition.setSchoolId(1L); competition.setName(name); competition.setCustom(false);
        return competition;
    }

    private TeamRow team(Long ownerId, String status) {
        TeamRow row = new TeamRow();
        row.setId(10L); row.setSchoolId(1L); row.setOwnerId(ownerId); row.setCompetitionId(201L);
        row.setCompetitionName("数学建模竞赛"); row.setName("数模冲奖队"); row.setIntro("稳住心态");
        row.setStatus(status); row.setHidden(false); row.setMemberCount(1); row.setOpenSlots(2);
        return row;
    }

    private Gap gap(Long id, Long tagId, int count, int filled) {
        Gap gap = new Gap();
        gap.setId(id); gap.setSchoolId(1L); gap.setTeamId(10L); gap.setSkillTagId(tagId);
        gap.setTagName("数学建模"); gap.setCount(count); gap.setFilled(filled);
        return gap;
    }

    private Member member(Long userId, Long gapId, boolean owner) {
        Member member = new Member();
        member.setId(Id.id()); member.setSchoolId(1L); member.setTeamId(10L); member.setUserId(userId);
        member.setOwner(owner); member.setGapId(gapId); member.setNickname("成员" + userId);
        return member;
    }

    private Application application(Long userId, String status, String skillTags) {
        Application application = new Application();
        application.setId(Id.id()); application.setSchoolId(1L); application.setTeamId(10L);
        application.setUserId(userId); application.setNickname("申请人" + userId);
        application.setSkillTags(skillTags); application.setStatement("求带飞"); application.setStatus(status);
        application.setCreatedAt(now); application.setGapId(501L);
        return application;
    }

    private static final class Id {
        private static long seed = 1000;
        static long id() { return ++seed; }
    }

    // ---- 身份与权限 ----

    @Test
    void unapprovedUserCannotAccess() {
        UserContext.set(2L, 1L, "user", "pending");
        assertEquals(40300, assertThrows(BizException.class, () -> service.list("recruiting", null, null, 1, 20)).getCode());
    }

    @Test
    void alumniCannotCreateTeam() {
        when(mapper.identityOf(1L, 2L)).thenReturn("alumni");
        CreateTeamReq req = new CreateTeamReq("数模队", null, 201L, List.of(new GapReq(101L, 2, null)));
        assertEquals(40300, assertThrows(BizException.class, () -> service.create(req)).getCode());
    }

    @Test
    void alumniCannotApply() {
        when(mapper.identityOf(1L, 2L)).thenReturn("alumni");
        assertEquals(40300, assertThrows(BizException.class,
                () -> service.apply(10L, new ApplyReq(List.of("数学建模"), "求带",501L,"周末",null))).getCode());
    }

    @Test
    void hiddenTeamIsInvisible() {
        teamRow.setHidden(true);
        assertEquals(TeamErrorCode.NOT_FOUND.getCode(), assertThrows(BizException.class, () -> service.detail(10L)).getCode());
    }

    // ---- 建队 ----

    @Test
    void createTeamPersistsOwnerMemberAndGaps() {
        when(mapper.team(1L, 77L)).thenReturn(team(2L, "recruiting"));
        when(mapper.memberExists(eq(1L), anyLong(), anyLong())).thenReturn(0L);
        TeamRow created = team(2L, "recruiting");
        created.setId(77L);
        when(mapper.team(eq(1L), anyLong())).thenReturn(created);
        when(mapper.gaps(1L, 77L)).thenReturn(List.of(gap(501L, 101L, 2, 0)));
        when(mapper.members(1L, 77L)).thenReturn(List.of(member(2L, null, true)));
        when(mapper.memberExists(1L, 77L, 2L)).thenReturn(1L);

        TeamVO vo = service.create(new CreateTeamReq("数模冲奖队", "稳住心态", 201L,
                List.of(new GapReq(101L, 2, "会建模就行"))));

        assertEquals("数模冲奖队", vo.name());
        assertTrue(vo.owner());
        assertEquals(1, vo.gaps().size());
        verify(mapper).insertTeam(anyLong(), eq(1L), eq(2L), eq(201L), eq("数模冲奖队"), eq("稳住心态"), eq(now));
        verify(mapper).insertMember(anyLong(), eq(1L), anyLong(), eq(2L), eq(true), isNull(), eq(now));
        verify(mapper).insertGap(anyLong(), eq(1L), anyLong(), eq(101L), eq(2), eq("会建模就行"), eq(now));
    }

    @Test
    void createTeamRejectsUnknownCompetition() {
        CreateTeamReq req = new CreateTeamReq("数模队", null, 999L, List.of(new GapReq(101L, 2, null)));
        assertEquals(TeamErrorCode.UNKNOWN_COMPETITION.getCode(),
                assertThrows(BizException.class, () -> service.create(req)).getCode());
    }

    @Test
    void createTeamRejectsUnknownGapTag() {
        CreateTeamReq req = new CreateTeamReq("数模队", null, 201L, List.of(new GapReq(999L, 2, null)));
        assertEquals(TeamErrorCode.UNKNOWN_TAG.getCode(),
                assertThrows(BizException.class, () -> service.create(req)).getCode());
    }

    @Test
    void createTeamRejectsBlankName() {
        CreateTeamReq req = new CreateTeamReq("  ", null, 201L, List.of(new GapReq(101L, 2, null)));
        assertEquals(TeamErrorCode.NAME.getCode(),
                assertThrows(BizException.class, () -> service.create(req)).getCode());
    }

    // ---- 技能标签 / 个人资料 ----

    @Test
    void createSkillTagRejectsDuplicate() {
        when(mapper.skillTagByName(1L, "Python")).thenReturn(tag(102L, "Python"));
        assertEquals(TeamErrorCode.TAG_EXISTS.getCode(),
                assertThrows(BizException.class, () -> service.createSkillTag(new NameReq("Python"))).getCode());
    }

    @Test
    void createSkillTagRejectsOverlongName() {
        assertEquals(TeamErrorCode.TAG_NAME.getCode(),
                assertThrows(BizException.class, () -> service.createSkillTag(new NameReq("一二三四五六七八九十一二三四五六七"))).getCode());
    }

    @Test
    void createSkillTagPersistsCustomTag() {
        when(mapper.skillTagByName(1L, "机器学习")).thenReturn(null);
        SkillTagVO vo = service.createSkillTag(new NameReq(" 机器学习 "));
        assertEquals("机器学习", vo.name());
        assertFalse(vo.preset());
        verify(mapper).insertSkillTag(any(), eq(now));
    }

    @Test
    void saveProfileRejectsUnknownTag() {
        SaveProfileReq req = new SaveProfileReq(List.of("不存在的技能"), 10, "数学建模竞赛");
        assertEquals(TeamErrorCode.UNKNOWN_TAG.getCode(),
                assertThrows(BizException.class, () -> service.saveProfile(req)).getCode());
    }

    @Test
    void saveProfileInsertsWhenAbsent() {
        when(mapper.profile(1L, 2L)).thenReturn(null);
        ProfileVO vo = service.saveProfile(new SaveProfileReq(List.of("数学建模", "Python"), 10, "数学建模竞赛"));
        assertEquals(List.of("数学建模", "Python"), vo.skillTags());
        assertEquals(10, vo.weeklyHours());
        verify(mapper).insertProfile(any(), eq(now));
        verify(mapper, never()).updateProfile(any(), any());
    }

    @Test
    void saveProfileUpdatesWhenPresent() {
        Profile existing = new Profile();
        existing.setUserId(2L); existing.setSchoolId(1L);
        when(mapper.profile(1L, 2L)).thenReturn(existing);
        service.saveProfile(new SaveProfileReq(List.of("Python"), 20, "挑战杯"));
        verify(mapper).updateProfile(any(), eq(now));
        verify(mapper, never()).insertProfile(any(), any());
    }

    @Test
    void myProfileDefaultsWhenAbsent() {
        when(mapper.profile(1L, 2L)).thenReturn(null);
        ProfileVO vo = service.myProfile();
        assertEquals(List.of(), vo.skillTags());
        assertEquals(0, vo.weeklyHours());
        assertEquals("", vo.targetEvent());
    }

    // ---- 赛事 ----

    @Test
    void createCompetitionRejectsDuplicate() {
        assertEquals(TeamErrorCode.COMPETITION_EXISTS.getCode(),
                assertThrows(BizException.class, () -> service.createCompetition(new CompetitionReq("数学建模竞赛", null))).getCode());
    }

    @Test
    void createCompetitionPersistsCustom() {
        CompetitionVO vo = service.createCompetition(new CompetitionReq(" 蓝桥杯 ", null));
        assertEquals("蓝桥杯", vo.name());
        assertTrue(vo.custom());
        assertEquals("competition", vo.category());
        verify(mapper).insertCompetition(any(), eq(now));
    }

    // ---- 列表 ----

    @Test
    void listRejectsUnknownMode() {
        assertEquals(40000, assertThrows(BizException.class, () -> service.list("all", null, null, 1, 20)).getCode());
    }

    @Test
    void listRejectsInvalidPage() {
        assertEquals(40000, assertThrows(BizException.class, () -> service.list("recruiting", null, null, 0, 20)).getCode());
    }

    // ---- 申请 ----

    @Test
    void applyRejectsClosedTeam() {
        teamRow.setStatus("closed");
        assertEquals(TeamErrorCode.CLOSED.getCode(),
                assertThrows(BizException.class, () -> service.apply(10L, new ApplyReq(List.of("数学建模"), null,501L,"周末",null))).getCode());
    }

    @Test
    void applyRejectsExistingMember() {
        when(mapper.member(1L,10L,2L)).thenReturn(member(2L,501L,false));
        assertEquals(TeamErrorCode.ALREADY_MEMBER.getCode(),
                assertThrows(BizException.class, () -> service.apply(10L, new ApplyReq(List.of("数学建模"), null,501L,"周末",null))).getCode());
    }

    @Test
    void applyRejectsDuplicateApplication() {
        when(mapper.application(1L, 10L, 2L)).thenReturn(application(2L, "pending", "[\"Python\"]"));
        assertEquals(TeamErrorCode.DUPLICATE.getCode(),
                assertThrows(BizException.class, () -> service.apply(10L, new ApplyReq(List.of("数学建模"), null,501L,"周末",null))).getCode());
    }

    @Test
    void applyPersistsSkillCard() {
        when(mapper.memberExists(1L, 10L, 2L)).thenReturn(0L);
        when(mapper.application(1L, 10L, 2L)).thenReturn(null);
        service.apply(10L, new ApplyReq(List.of("数学建模", "Python"), "想一起冲国奖",501L,"周末",null));
        verify(mapper).submitApplication(anyLong(), eq(1L), eq(10L), eq(2L),
                eq("[\"数学建模\",\"Python\"]"), eq("想一起冲国奖"),eq(501L),eq("周末"),isNull(), eq(now));
    }

    @Test
    void applyRejectsUnknownSkillTag() {
        when(mapper.memberExists(1L, 10L, 2L)).thenReturn(0L);
        when(mapper.application(1L, 10L, 2L)).thenReturn(null);
        assertEquals(TeamErrorCode.UNKNOWN_TAG.getCode(),
                assertThrows(BizException.class, () -> service.apply(10L, new ApplyReq(List.of("会飞"), null,501L,"周末",null))).getCode());
    }

    // ---- 审批 ----

    @Test
    void decideRequiresOwner() {
        TeamRow others = team(5L, "recruiting");
        when(mapper.lockTeam(1L, 10L)).thenReturn(others);
        assertEquals(TeamErrorCode.NOT_OWNER.getCode(),
                assertThrows(BizException.class, () -> service.decide(10L, 3L, new DecideReq("accept"))).getCode());
    }

    @Test
    void decideRejectsMissingApplication() {
        when(mapper.application(1L, 10L, 3L)).thenReturn(null);
        assertEquals(TeamErrorCode.DECIDED.getCode(),
                assertThrows(BizException.class, () -> service.decide(10L, 3L, new DecideReq("accept"))).getCode());
    }

    @Test
    void acceptOnClosedTeamIsBlockedBeforeMutation() {
        teamRow.setStatus("closed");
        assertEquals(TeamErrorCode.CLOSED.getCode(),
                assertThrows(BizException.class, () -> service.decide(10L, 3L, new DecideReq("accept"))).getCode());
        verify(mapper, never()).decideApplication(anyLong(), anyLong(), anyLong(), anyString(), anyLong(), any());
    }

    @Test
    void acceptFillsMatchingGapAndInsertsMember() {
        doAnswer(inv -> { application.setStatus("invited"); return null; }).when(mapper).invite(eq(1L),eq(10L),eq(3L),any(),eq(2L),eq(now));
        ApplicationVO vo=service.decide(10L,3L,new DecideReq("accept"));
        assertEquals("invited",vo.status());verify(mapper).reserve(1L,501L,now);
        verify(mapper,never()).insertMember(anyLong(),anyLong(),anyLong(),anyLong(),anyBoolean(),anyLong(),any());
    }

    @Test
    void missingRequestedRoleNeverFallsBackToAnotherRole() {
        when(mapper.gap(1L,10L,501L)).thenReturn(null);
        assertThrows(BizException.class,()->service.decide(10L,3L,new DecideReq("accept")));
        verify(mapper,never()).lockNextGap(anyLong(),anyLong(),any());
    }

    @Test
    void reservationDoesNotCreateMemberOrCloseBeforeConfirmation() {
        service.decide(10L,3L,new DecideReq("accept"));
        verify(mapper).reserve(1L,501L,now);
        verify(mapper,never()).closeTeam(anyLong(),anyLong(),any());
    }

    @Test
    void ownerApplicationTaskClosesOnlyAfterLastPendingApplicationIsDecided() {
        var workflows = mock(com.unilink.server.service.activity.ActivityService.class);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "workflows", workflows);
        doAnswer(inv -> { application.setStatus(inv.getArgument(3)); return 1; })
                .when(mapper).decideApplication(1L, 10L, 3L, "rejected", 2L, now);

        Application other = new Application();
        other.setId(99L); other.setTeamId(10L); other.setUserId(4L); other.setStatus("pending");
        when(mapper.applications(1L, 10L, "pending")).thenReturn(List.of(other));
        service.decide(10L, 3L, new DecideReq("reject"));
        verify(workflows, never()).finishNotice(anyLong(), anyLong(), anyString(), anyLong());

        application.setStatus("pending");
        when(mapper.applications(1L, 10L, "pending")).thenReturn(List.of());
        service.decide(10L, 3L, new DecideReq("reject"));
        verify(workflows).finishNotice(1L, 2L, "application", 10L);
    }

    @Test
    void rejectLeavesRosterUntouched() {
        doAnswer(inv -> { application.setStatus(inv.getArgument(3)); return 1; })
                .when(mapper).decideApplication(1L, 10L, 3L, "rejected", 2L, now);

        ApplicationVO vo = service.decide(10L, 3L, new DecideReq("reject"));

        assertEquals("rejected", vo.status());
        verify(mapper, never()).insertMember(anyLong(), anyLong(), anyLong(), anyLong(), anyBoolean(), any(), any());
        verify(mapper, never()).fillGap(anyLong(), anyLong(), any());
        verify(mapper, never()).closeTeam(anyLong(), anyLong(), any());
    }

    @Test
    void applicationsRequiresOwner() {
        TeamRow others = team(5L, "recruiting");
        when(mapper.team(1L, 10L)).thenReturn(others);
        assertEquals(TeamErrorCode.NOT_OWNER.getCode(),
                assertThrows(BizException.class, () -> service.applications(10L)).getCode());
    }

    // ---- 退出 ----

    @Test
    void ownerCannotLeave() {
        assertEquals(TeamErrorCode.OWNER_LEAVE.getCode(),
                assertThrows(BizException.class, () -> service.leave(10L)).getCode());
    }

    @Test
    void nonMemberCannotLeave() {
        when(mapper.lockTeam(1L, 10L)).thenReturn(team(5L, "recruiting"));
        when(mapper.member(1L, 10L, 2L)).thenReturn(null);
        assertEquals(TeamErrorCode.NOT_MEMBER.getCode(),
                assertThrows(BizException.class, () -> service.leave(10L)).getCode());
    }

    @Test
    void memberLeaveUnfillsGapAndReopensClosedTeam() {
        TeamRow ownedByOther = team(5L, "closed");
        when(mapper.lockTeam(1L, 10L)).thenReturn(ownedByOther);
        when(mapper.member(1L, 10L, 2L)).thenReturn(member(2L, 501L, false));
        when(mapper.removeMember(1L, 10L, 2L)).thenReturn(1);
        when(mapper.openSlots(1L, 10L)).thenReturn(1);

        service.leave(10L);

        verify(mapper).removeMember(1L, 10L, 2L);
        verify(mapper).unfillGap(1L, 501L, now);
        verify(mapper).reopenTeam(1L, 10L, now);
    }

    @Test
    void memberLeaveKeepsClosedTeamWhenStillFull() {
        TeamRow ownedByOther = team(5L, "closed");
        when(mapper.lockTeam(1L, 10L)).thenReturn(ownedByOther);
        when(mapper.member(1L, 10L, 2L)).thenReturn(member(2L, 501L, false));
        when(mapper.removeMember(1L, 10L, 2L)).thenReturn(1);
        when(mapper.openSlots(1L, 10L)).thenReturn(0);

        service.leave(10L);

        verify(mapper).unfillGap(1L, 501L, now);
        verify(mapper, never()).reopenTeam(anyLong(), anyLong(), any());
    }

    // ---- 反向匹配 ----

    @Test
    void matchingRequiresProfile() {
        when(mapper.profile(1L, 2L)).thenReturn(null);
        assertEquals(TeamErrorCode.PROFILE.getCode(),
                assertThrows(BizException.class, () -> service.matching(null)).getCode());
    }

    @Test
    void matchingMapsCandidates() {
        Profile profile = new Profile();
        profile.setUserId(2L); profile.setSchoolId(1L);
        profile.setSkillTags("[\"数学建模\"]"); profile.setWeeklyHours(10); profile.setTargetEvent("数学建模竞赛");
        when(mapper.profile(1L, 2L)).thenReturn(profile);
        Candidate candidate = new Candidate();
        candidate.setTeamId(10L); candidate.setTeamName("数模冲奖队");
        candidate.setCompetitionName("数学建模竞赛"); candidate.setMatches(2);
        candidate.setMissingTags("数学建模,论文写作");
        candidate.setCategory("competition");
        when(mapper.matchingTeams(1L, 2L, null, 10)).thenReturn(List.of(candidate));

        List<MatchingVO> result = service.matching(null);

        assertEquals(1, result.size());
        assertEquals("10", result.get(0).teamId());
        assertEquals(2, result.get(0).matches());
        assertEquals("competition", result.get(0).category());
        assertEquals(List.of("数学建模", "论文写作"), result.get(0).missingTags());
    }

    // ---- admin ----

    @Test
    void adminRejectsNonAdmin() {
        assertEquals(40300, assertThrows(BizException.class, () -> service.adminTeams(1L, null, 1, 20)).getCode());
    }

    @Test
    void adminModerationUpdatesTeam() {
        UserContext.set(100L, null, "admin", "approved");
        com.unilink.server.entity.School school = new com.unilink.server.entity.School();
        school.setId(1L);
        SchoolMapper schools = mock(SchoolMapper.class);
        when(schools.selectById(1L)).thenReturn(school);
        Clock clock = Clock.fixed(Instant.parse("2026-10-16T04:00:00Z"), TimeZones.SHANGHAI);
        TeamService adminService = new TeamService(mapper, schools, clock);
        when(mapper.moderate(1L, 10L, true, "违规", now)).thenReturn(1);

        TeamVO vo = adminService.moderate(10L, new ModerateReq(1L, true, "违规"));

        assertTrue(vo.hidden());
        assertEquals("违规", vo.moderationReason());
        verify(mapper).moderate(1L, 10L, true, "违规", now);
    }
}
