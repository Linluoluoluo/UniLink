package com.unilink.server.service.team;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.unilink.server.common.*;
import com.unilink.server.dto.team.TeamDtos.*;
import java.nio.file.*;
import java.sql.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.*;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.yaml.snakeyaml.Yaml;

/**
 * Opt-in real MySQL tests for the team module: the mapper SQL (JSON_CONTAINS reverse matching,
 * gap locking, fill/unfill) only executes here, so the approve/leave flow is verified end to end.
 * Create, migrate and drop a dedicated database, never use application tables.
 */
@EnabledIfEnvironmentVariable(named="TEAM_MYSQL_TEST",matches="true")
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties={"posts.scan-initial-delay-ms=3600000", "mybatis-plus.configuration.log-impl=org.apache.ibatis.logging.nologging.NoLoggingImpl"})
class TeamMysqlTest {

    static String database;
    static String adminUrl;
    static String testUrl;
    static String username;
    static String password;

    @Autowired TeamService service;
    @Autowired TeamMatchingPlanner matchingPlanner;
    @Autowired JdbcTemplate jdbc;
    @Autowired TestRestTemplate http;
    @Autowired ObjectMapper json;
    @Value("${auth.token-secret}") String secret;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry properties) throws Exception {
        Map<?,?> datasource=Map.of();
        Path local=Path.of("src/main/resources/application-local.yml");
        if (Files.exists(local)) {
            try (var input=Files.newInputStream(local)) {
                Object document=new Yaml().load(input);
                if (document instanceof Map<?,?> root && root.get("spring") instanceof Map<?,?> spring
                        && spring.get("datasource") instanceof Map<?,?> configured) { datasource=configured; }
            }
        }
        String url=Objects.toString(datasource.get("url"),System.getenv().getOrDefault("DB_URL","jdbc:mysql://localhost:3306/unilink?serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true"));
        username=Objects.toString(datasource.get("username"),System.getenv().getOrDefault("DB_USERNAME","root"));
        password=Objects.toString(datasource.get("password"),System.getenv().getOrDefault("DB_PASSWORD","root"));
        int slash=url.indexOf('/',"jdbc:mysql://".length());
        String host=url.substring(0,slash);
        String params=url.contains("?") ? url.substring(url.indexOf('?')) : "";
        database="unilink_team_verify_"+System.currentTimeMillis();
        adminUrl=host+"/mysql"+params; testUrl=host+"/"+database+params;
        try (Connection connection=DriverManager.getConnection(adminUrl,username,password); Statement statement=connection.createStatement()) {
            statement.executeUpdate("CREATE DATABASE "+database+" CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci");
        }
        properties.add("spring.datasource.url",() -> testUrl);
        properties.add("spring.datasource.username",() -> username);
        properties.add("spring.datasource.password",() -> password);
    }

    @AfterAll
    static void dropDatabase() throws Exception {
        if (database == null) return;
        if (!database.matches("unilink_team_verify_[0-9]+")) throw new IllegalStateException("Unexpected verification database name");
        try (Connection connection=DriverManager.getConnection(adminUrl,username,password); Statement statement=connection.createStatement()) {
            statement.executeUpdate("DROP DATABASE "+database);
        }
    }

    @BeforeEach
    void seed() {
        assertEquals("InnoDB",jdbc.queryForObject("SELECT ENGINE FROM information_schema.tables WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='team_gap'",String.class));
        for (String table : List.of("team_application","team_gap","team_member","team","team_profile")) jdbc.update("DELETE FROM "+table);
        jdbc.update("DELETE FROM unilink_user WHERE id BETWEEN 301 AND 306");
        LocalDateTime now=LocalDateTime.now(TimeZones.SHANGHAI);
        for (long id=301;id<=306;id++) {
            jdbc.update("INSERT INTO unilink_user(id,school_id,email,nickname,real_name,identity,auth_status,role,created_at,updated_at) VALUES(?,?,?,?,?,'student','approved','user',?,?)",
                    id,id==306 ? 2L : 1L,"team-test-"+id+"@test.invalid","队友"+id,"测试",now,now);
        }
        as(301);
    }

    @AfterEach void clear() { UserContext.clear(); }

    private void as(long id) { UserContext.set(id,id==306 ? 2L : 1L,"user","approved"); }
    private Long tagId(String name) {
        return service.skillTags().stream().filter(tag -> tag.name().equals(name)).findFirst()
                .map(tag -> Long.valueOf(tag.id()))
                .orElseThrow(() -> new IllegalStateException("预置标签缺失: " + name));
    }
    private Long competitionId(String name) {
        return service.competitions().stream().filter(item -> item.name().equals(name)).findFirst()
                .map(item -> Long.valueOf(item.id()))
                .orElseThrow(() -> new IllegalStateException("预置赛事缺失: " + name));
    }
    /** 建队：缺口为「数学建模 × count」。 */
    private TeamVO createTeam(int gapCount) {
        return service.create(new CreateTeamReq("数模冲奖队","稳住心态",competitionId("数学建模竞赛"),
                List.of(new GapReq(tagId("数学建模"),gapCount,"负责建模"))));
    }
    private void apply(String teamId, long user, String skill) {
        as(user); service.apply(Long.valueOf(teamId),new ApplyReq(List.of(skill),"求带飞"));
    }
    private ApplicationVO decide(String teamId, long applicant, String action) {
        as(301); return service.decide(Long.valueOf(teamId),applicant,new DecideReq(action));
    }
    private int count(String sql,Object... args) { return Objects.requireNonNull(jdbc.queryForObject(sql,Integer.class,args)); }
    private String status(String teamId) { return jdbc.queryForObject("SELECT status FROM team WHERE id=?",String.class,teamId); }
    private int filled(String teamId) { return count("SELECT COALESCE(SUM(filled),0) FROM team_gap WHERE team_id=?",teamId); }
    private HttpHeaders headers(long id) { HttpHeaders h=new HttpHeaders(); h.setBearerAuth(TokenUtil.generate(id,secret)); h.setContentType(MediaType.APPLICATION_JSON); return h; }

    @Test void approvingApplicationFillsGapAndAutoClosesTeamWhenSlotsRunOut() {
        TeamVO team=createTeam(2);
        apply(team.id(),302,"数学建模");
        apply(team.id(),303,"数学建模");

        assertEquals("accepted",decide(team.id(),302,"accept").status());
        assertEquals(1,filled(team.id()));
        assertEquals("recruiting",status(team.id()));
        assertEquals(302L,jdbc.queryForObject("SELECT user_id FROM team_member WHERE team_id=? AND gap_id IS NOT NULL",Long.class,team.id()));

        decide(team.id(),303,"accept");
        assertEquals(2,filled(team.id()));
        assertEquals(0,count("SELECT COALESCE(SUM(count-filled),0) FROM team_gap WHERE team_id=?",team.id()));
        assertEquals("closed",status(team.id()));
        assertEquals(3,count("SELECT COUNT(*) FROM team_member WHERE team_id=?",team.id()));
    }

    /** 用户报的场景：队长在详情页点「通过并入队」，此前该接口返回 500。 */
    @Test void approvingOverHttpReturnsSuccessInsteadOfServerError() throws Exception {
        TeamVO team=createTeam(1);
        apply(team.id(),302,"数学建模");

        ResponseEntity<String> response=http.exchange("/team/teams/"+team.id()+"/applications/302/decision",
                HttpMethod.POST,new HttpEntity<>(Map.of("action","accept"),headers(301)),String.class);

        assertTrue(response.getStatusCode().is2xxSuccessful(), "HTTP 状态异常: " + response.getStatusCode() + " body=" + response.getBody());
        JsonNode body=json.readTree(response.getBody());
        assertEquals(0,body.path("code").asInt(), response.getBody());
        assertEquals("accepted",body.path("data").path("status").asText());
        assertEquals("closed",status(team.id()));
    }

    @Test void leavingTeamUnfillsGapAndReopensClosedTeam() {
        TeamVO team=createTeam(1);
        apply(team.id(),302,"数学建模");
        decide(team.id(),302,"accept");
        assertEquals("closed",status(team.id()));

        as(302); service.leave(Long.valueOf(team.id()));

        assertEquals(0,filled(team.id()));
        assertEquals(1,count("SELECT COALESCE(SUM(count-filled),0) FROM team_gap WHERE team_id=?",team.id()));
        assertEquals("recruiting",status(team.id()));
        assertEquals(1,count("SELECT COUNT(*) FROM team_member WHERE team_id=?",team.id()));
    }

    @Test void approvalFallsBackToAnyOpenGapWhenSkillDoesNotMatch() {
        TeamVO team=service.create(new CreateTeamReq("论文队","",competitionId("挑战杯"),
                List.of(new GapReq(tagId("论文写作"),1,"负责写作"))));
        apply(team.id(),302,"Python");

        decide(team.id(),302,"accept");

        assertEquals(1,filled(team.id()));
        assertEquals("closed",status(team.id()));
    }

    @Test void concurrentApprovalsNeverOverfillASingleSlot() throws Exception {
        TeamVO team=createTeam(1);
        apply(team.id(),302,"数学建模");
        apply(team.id(),303,"数学建模");

        ExecutorService pool=Executors.newFixedThreadPool(2);
        CountDownLatch start=new CountDownLatch(1);
        try {
            List<Future<Boolean>> results=new ArrayList<>();
            for (long user : List.of(302L,303L)) results.add(pool.submit(() -> {
                start.await(); as(301);
                try { service.decide(Long.valueOf(team.id()),user,new DecideReq("accept")); return true; }
                catch (BizException error) { assertEquals(31008,error.getCode()); return false; }
                finally { UserContext.clear(); }
            }));
            start.countDown();
            int accepted=0;
            for (Future<Boolean> result : results) if (result.get(20,TimeUnit.SECONDS)) accepted++;

            assertEquals(1,accepted);
            assertEquals(1,filled(team.id()));
            assertEquals(0,count("SELECT COALESCE(SUM(count-filled),0) FROM team_gap WHERE team_id=?",team.id()));
            assertEquals(2,count("SELECT COUNT(*) FROM team_member WHERE team_id=?",team.id()));
            assertEquals("closed",status(team.id()));
        } finally { pool.shutdownNow(); }
    }

    @Test void reverseMatchingReturnsTeamsMissingMySkills() {
        TeamVO team=createTeam(2);
        as(302);
        service.saveProfile(new SaveProfileReq(List.of("数学建模","Python"),12,"数学建模竞赛"));

        List<MatchingVO> matches=service.matching(null);

        assertEquals(1,matches.size());
        assertEquals(team.id(),matches.get(0).teamId());
        assertEquals(1,matches.get(0).matches());
        assertEquals(List.of("数学建模"),matches.get(0).missingTags());

        as(303);
        service.saveProfile(new SaveProfileReq(List.of("演讲答辩"),8,"挑战杯"));
        assertTrue(service.matching(null).isEmpty());
    }

    @Test void researchTeamsAreFilteredByCategoryAndMatchedWithTargetFirst() {
        TeamVO math=createTeam(2);
        as(301);
        TeamVO research=service.create(new CreateTeamReq("课题攻关组","",competitionId("导师科研课题"),
                List.of(new GapReq(tagId("数学建模"),1,"模型推导"))));
        assertEquals("research",research.category());
        assertEquals("competition",math.category());
        assertEquals(1,service.list("recruiting",null,"research",1,20).total());
        assertEquals(1,service.list("recruiting",null,"competition",1,20).total());

        as(302);
        service.saveProfile(new SaveProfileReq(List.of("数学建模"),10,"导师科研课题"));
        List<MatchingVO> all=service.matching(null);
        assertEquals(2,all.size());
        assertEquals(research.id(),all.get(0).teamId());
        assertEquals(List.of(research.id()),service.matching("research").stream().map(MatchingVO::teamId).toList());
    }

    @Test void nativeMatchingOverHttpOnlyRecommendsAvailableSameSchoolTeams() throws Exception {
        TeamVO eligible = createTeam(2);
        as(303);
        TeamVO expired = createTeam(1);
        as(306);
        createTeam(2);
        jdbc.update("UPDATE team SET recruit_deadline=UTC_TIMESTAMP() + INTERVAL 7 HOUR WHERE id=?", expired.id());
        as(302);
        service.saveProfile(new SaveProfileReq(List.of("数学建模"), 12, "数学建模竞赛"));
        assertTrue(matchingPlanner.status().available());

        var response = http.exchange("/team/matching", HttpMethod.GET, new HttpEntity<>(headers(302)), String.class);
        assertTrue(response.getStatusCode().is2xxSuccessful(), response.getBody());
        JsonNode body = json.readTree(response.getBody());
        assertEquals(0, body.path("code").asInt(), response.getBody());
        assertEquals(1, body.path("data").size());
        assertEquals(eligible.id(), body.path("data").get(0).path("teamId").asText());
        assertTrue(matchingPlanner.status().available());
        assertEquals(0, count("SELECT COUNT(*) FROM team_application"));
    }

    @Test void listIsFilteredByCompetitionAndSkipsClosedAndModeratedTeams() {
        TeamVO math=createTeam(1);
        as(301);
        TeamVO challenge=service.create(new CreateTeamReq("挑战杯队","",competitionId("挑战杯"),
                List.of(new GapReq(tagId("算法竞赛"),2,"主力"))));

        assertEquals(2,service.list("recruiting",null,null,1,20).total());
        assertEquals(1,service.list("recruiting",Long.valueOf(challenge.competitionId()),null,1,20).total());
        assertEquals(math.id(),service.list("recruiting",competitionId("数学建模竞赛"),null,1,20).items().get(0).id());

        apply(math.id(),302,"数学建模");
        decide(math.id(),302,"accept");
        assertEquals(1,service.list("recruiting",null,null,1,20).total());

        UserContext.set(100L,null,"admin","approved");
        service.moderate(Long.valueOf(challenge.id()),new ModerateReq(1L,true,"测试下架"));
        as(301);
        assertEquals(0,service.list("recruiting",null,null,1,20).total());
    }

    @Test void crossSchoolAndAlumniActionsAreRejected() {
        TeamVO team=createTeam(2);
        as(306);
        assertEquals(31007,assertThrows(BizException.class,() -> service.detail(Long.valueOf(team.id()))).getCode());
        assertThrows(BizException.class,() -> service.apply(Long.valueOf(team.id()),new ApplyReq(List.of("数学建模"),"申请")));
        as(302);
        jdbc.update("UPDATE unilink_user SET identity='alumni' WHERE id=302");
        assertEquals(40300,assertThrows(BizException.class,() -> service.apply(Long.valueOf(team.id()),new ApplyReq(List.of("数学建模"),"申请"))).getCode());
        assertEquals(40300,assertThrows(BizException.class,() -> service.create(new CreateTeamReq("校友队","",competitionId("数学建模竞赛"),
                List.of(new GapReq(tagId("数学建模"),1,null))))).getCode());
    }

    @Test void ownerCanInspectPendingApplicationsAndDecideTwiceIsBlocked() {
        TeamVO team=createTeam(2);
        apply(team.id(),302,"数学建模");
        apply(team.id(),303,"Python");

        as(301);
        List<ApplicationVO> pending=service.applications(Long.valueOf(team.id()));
        assertEquals(2,pending.size());
        assertEquals(List.of("数学建模"),pending.get(0).skillTags());

        decide(team.id(),302,"accept");
        assertEquals(31014,assertThrows(BizException.class,() -> decide(team.id(),302,"accept")).getCode());
        assertEquals(31014,assertThrows(BizException.class,() -> decide(team.id(),302,"reject")).getCode());
        assertEquals(1,service.applications(Long.valueOf(team.id())).size());
    }

    @Test void httpProfileAndMatchingEndpointsWorkOverRest() throws Exception {
        ResponseEntity<String> saved=http.exchange("/team/profile/me",HttpMethod.PUT,
                new HttpEntity<>(Map.of("skillTags",List.of("数学建模"),"weeklyHours",10,"targetEvent","数学建模竞赛"),headers(302)),String.class);
        JsonNode body=json.readTree(saved.getBody());
        assertEquals(0,body.path("code").asInt(),saved.getBody());
        assertEquals("数学建模",body.path("data").path("skillTags").get(0).asText());

        ResponseEntity<String> matching=http.exchange("/team/matching",HttpMethod.GET,new HttpEntity<>(headers(302)),String.class);
        assertEquals(0,json.readTree(matching.getBody()).path("code").asInt());

        ResponseEntity<String> tags=http.exchange("/team/skill-tags",HttpMethod.GET,new HttpEntity<>(headers(302)),String.class);
        assertTrue(json.readTree(tags.getBody()).path("data").size() >= 10);

        ResponseEntity<String> myApplications=http.exchange("/team/applications/me",HttpMethod.GET,new HttpEntity<>(headers(302)),String.class);
        assertEquals(0,json.readTree(myApplications.getBody()).path("code").asInt());
    }

    @Test void adminEndpointsAreSchoolScopedAndModerationHidesTeams() throws Exception {
        TeamVO team=createTeam(2);
        UserContext.set(100L,null,"admin","approved");
        assertEquals(0,service.adminTeams(2L,null,1,20).total());
        assertThrows(BizException.class,() -> service.moderate(Long.valueOf(team.id()),new ModerateReq(2L,true,"越校下架")));
        service.moderate(Long.valueOf(team.id()),new ModerateReq(1L,true,"测试下架"));
        as(302);
        assertEquals(0,service.list("recruiting",null,null,1,20).total());
        assertEquals(31007,assertThrows(BizException.class,() -> service.detail(Long.valueOf(team.id()))).getCode());
        assertEquals(403,http.exchange("/admin/team/teams?schoolId=1",HttpMethod.GET,new HttpEntity<>(headers(302)),String.class).getStatusCode().value());
        UserContext.set(100L,null,"admin","approved");
        assertTrue(service.adminTeams(1L,null,1,20).items().get(0).hidden());
        assertEquals(1,service.adminTeams(1L,null,1,20).items().get(0).gaps().size());
    }
}
