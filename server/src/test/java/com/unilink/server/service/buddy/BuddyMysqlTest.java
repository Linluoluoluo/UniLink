package com.unilink.server.service.buddy;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.unilink.server.common.*;
import com.unilink.server.dto.buddy.BuddyDtos.*;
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

/** Opt-in real MySQL tests; create, migrate and drop a dedicated database, never use application tables. */
@EnabledIfEnvironmentVariable(named="BUDDY_MYSQL_TEST",matches="true")
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties={"posts.scan-initial-delay-ms=3600000", "mybatis-plus.configuration.log-impl=org.apache.ibatis.logging.nologging.NoLoggingImpl"})
class BuddyMysqlTest {
    static String database;
    static String adminUrl;
    static String testUrl;
    static String username;
    static String password;
    @Autowired BuddyService service;
    @Autowired BuddyLifecycle lifecycle;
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
        database="unilink_buddy_verify_"+System.currentTimeMillis();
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
        if (!database.matches("unilink_buddy_verify_[0-9]+")) throw new IllegalStateException("Unexpected verification database name");
        try (Connection connection=DriverManager.getConnection(adminUrl,username,password); Statement statement=connection.createStatement()) {
            statement.executeUpdate("DROP DATABASE "+database);
        }
    }

    @BeforeEach
    void seed() {
        assertEquals("InnoDB",jdbc.queryForObject("SELECT ENGINE FROM information_schema.tables WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='post'",String.class));
        assertEquals("InnoDB",jdbc.queryForObject("SELECT ENGINE FROM information_schema.tables WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='unilink_user'",String.class));
        for (String table : List.of("punctuality_notice","punctuality_vote","punctuality_record","post_member","post")) jdbc.update("DELETE FROM "+table);
        jdbc.update("DELETE FROM unilink_user WHERE id BETWEEN 201 AND 209");
        LocalDateTime now=LocalDateTime.now(TimeZones.SHANGHAI);
        for (long id=201;id<=209;id++) {
            jdbc.update("INSERT INTO unilink_user(id,school_id,email,nickname,real_name,identity,auth_status,role,created_at,updated_at) VALUES(?,?,?,?,?,'student','approved','user',?,?)",
                    id,id==209 ? 2L : 1L,"buddy-test-"+id+"@test.invalid","成员"+id,"测试",now,now);
        }
        as(201);
    }
    @AfterEach void clear() { UserContext.clear(); }
    private void as(long id) { UserContext.set(id,id==209 ? 2L : 1L,"user","approved"); }
    private PostVO create(int capacity) {
        as(201); return service.create(new CreateReq("验证搭子局","测试说明","study",LocalDateTime.now(TimeZones.SHANGHAI).plusHours(1),"图书馆",capacity,"beginner"));
    }
    private void join(String postId,long id) { as(id); service.join(Long.valueOf(postId)); }
    private void ended(String id) { jdbc.update("UPDATE post SET activity_time=? WHERE id=?",LocalDateTime.now(TimeZones.SHANGHAI).minusMinutes(10),Long.valueOf(id)); }
    private OutcomeVO mark(String id,long marker,long target,String result) { as(marker); return service.mark(Long.valueOf(id),new MarkReq(target,result)); }
    private int count(String sql,Object... args) { return Objects.requireNonNull(jdbc.queryForObject(sql,Integer.class,args)); }
    private HttpHeaders headers(long id) { HttpHeaders h=new HttpHeaders(); h.setBearerAuth(TokenUtil.generate(id,secret)); h.setContentType(MediaType.APPLICATION_JSON); return h; }

    @Test void competingJoinsDoNotOverfillAndDuplicateJoinIsIdempotent() throws Exception {
        String id=create(2).id();
        ExecutorService pool=Executors.newFixedThreadPool(2);
        CountDownLatch start=new CountDownLatch(1);
        try {
            List<Future<Boolean>> results=new ArrayList<>();
            for (long user : List.of(202L,203L)) results.add(pool.submit(() -> {
                start.await(); as(user);
                try { service.join(Long.valueOf(id)); return true; }
                catch (BizException error) { assertEquals(30302,error.getCode()); return false; }
                finally { UserContext.clear(); }
            }));
            start.countDown(); int accepted=0;
            for (Future<Boolean> result : results) if (result.get(15,TimeUnit.SECONDS)) accepted++;
            assertEquals(1,accepted); assertEquals(2,count("SELECT joined_count FROM post WHERE id=?",id));
            assertEquals(2,count("SELECT COUNT(*) FROM post_member WHERE post_id=?",id));
            Long acceptedUser=jdbc.queryForObject("SELECT user_id FROM post_member WHERE post_id=? AND user_id!=201",Long.class,id);
            join(id,Objects.requireNonNull(acceptedUser)); assertEquals(2,count("SELECT joined_count FROM post WHERE id=?",id));
            assertEquals("full",jdbc.queryForObject("SELECT status FROM post WHERE id=?",String.class,id));
        } finally { pool.shutdownNow(); }
    }
    @Test void leavingReopensAndDuplicateLeaveDoesNotDecrement() {
        String id=create(2).id(); join(id,202); as(202);
        service.leave(Long.valueOf(id)); service.leave(Long.valueOf(id));
        assertEquals(1,count("SELECT joined_count FROM post WHERE id=?",id));
        assertEquals("recruiting",jdbc.queryForObject("SELECT status FROM post WHERE id=?",String.class,id));
    }
    @Test void oneOrdinaryVoteDoesNothingThenSecondUsesExemptionAndNotifies() {
        String id=create(4).id(); join(id,202); join(id,203); join(id,204); ended(id);
        assertEquals("pending",mark(id,202,204,"absent").result());
        assertEquals(0,count("SELECT no_show_count FROM unilink_user WHERE id=204"));
        assertEquals("exempt",mark(id,203,204,"absent").result());
        assertEquals(1,count("SELECT exempt_used FROM unilink_user WHERE id=204"));
        as(204); assertEquals("已使用本月请假豁免",service.notices().get(0).message());
        service.readNotice(Long.valueOf(service.notices().get(0).id())); assertTrue(service.notices().isEmpty());
    }
    @Test void simultaneousEventsShareExactlyOneMonthlyExemption() throws Exception {
        String first=create(2).id(); join(first,204); ended(first);
        String second=create(2).id(); join(second,204); ended(second);
        ExecutorService pool=Executors.newFixedThreadPool(2); CountDownLatch start=new CountDownLatch(1);
        try {
            List<Future<String>> futures=new ArrayList<>();
            for (String id : List.of(first,second)) futures.add(pool.submit(() -> {
                start.await(); try { return mark(id,201,204,"absent").result(); } finally { UserContext.clear(); }
            }));
            start.countDown(); Set<String> outcomes=new HashSet<>();
            for (Future<String> future : futures) outcomes.add(future.get(15,TimeUnit.SECONDS));
            assertEquals(Set.of("exempt","no_show"),outcomes); assertEquals(1,count("SELECT no_show_count FROM unilink_user WHERE id=204"));
            assertEquals(1,count("SELECT COUNT(*) FROM punctuality_notice WHERE user_id=204"));
        } finally { pool.shutdownNow(); }
    }
    @Test void attendanceOnlyCountsOnceAndFinalAbsenceReversesIt() {
        String id=create(5).id(); join(id,202); join(id,203); join(id,204); join(id,205); ended(id);
        mark(id,201,204,"attended"); mark(id,202,204,"attended");
        assertEquals(1,count("SELECT success_count FROM unilink_user WHERE id=204"));
        mark(id,203,204,"absent"); assertEquals("exempt",mark(id,205,204,"absent").result());
        assertEquals(0,count("SELECT success_count FROM unilink_user WHERE id=204"));
        assertThrows(BizException.class,() -> mark(id,203,204,"absent"));
    }
    @Test void organizerCanBeMarkedByTwoOthers() {
        String id=create(3).id(); join(id,202); join(id,203); ended(id);
        assertEquals("pending",mark(id,202,201,"absent").result()); assertEquals("exempt",mark(id,203,201,"absent").result());
    }
    @Test void highReliabilityIsPrioritizedAndExpiredPostsDisappearWithoutScanner() {
        String ordinary=create(3).id(); as(202);
        String reliable=service.create(new CreateReq("靠谱发起人","","study",LocalDateTime.now(TimeZones.SHANGHAI).plusHours(2),"图书馆",3,"beginner")).id();
        jdbc.update("UPDATE unilink_user SET success_count=12,no_show_count=1 WHERE id=202");
        as(203); var active=service.list("active",null,1,20);
        assertEquals(reliable,active.items().get(0).id()); assertTrue(active.items().get(0).pinned());
        ended(ordinary); assertEquals(1,service.list("active",null,1,20).total());
        assertEquals(0,service.list("active","sport",1,20).total());
    }
    @Test void crossSchoolContentAndVotingAreRejected() {
        String id=create(3).id(); as(209);
        assertEquals(0,service.list("active",null,1,20).total());
        assertEquals(40400,assertThrows(BizException.class,() -> service.detail(Long.valueOf(id))).getCode());
        assertThrows(BizException.class,() -> service.join(Long.valueOf(id)));
        ended(id); assertThrows(BizException.class,() -> mark(id,209,201,"absent"));
    }
    @Test void alumniPublishAndJoinReturnActualHttp403() throws Exception {
        String id=create(3).id(); jdbc.update("UPDATE unilink_user SET identity='alumni' WHERE id=202");
        ResponseEntity<String> joined=http.exchange("/buddy/posts/"+id+"/join",HttpMethod.POST,new HttpEntity<>(null,headers(202)),String.class);
        assertEquals(403,joined.getStatusCode().value()); assertEquals(40300,json.readTree(joined.getBody()).path("code").asInt());
        CreateReq request=new CreateReq("校友搭子","","study",LocalDateTime.now(TimeZones.SHANGHAI).plusHours(1),"图书馆",3,"beginner");
        ResponseEntity<String> created=http.exchange("/buddy/posts",HttpMethod.POST,new HttpEntity<>(request,headers(202)),String.class);
        assertEquals(403,created.getStatusCode().value());
    }
    @Test void adminManagementIsSchoolScopedAndModerationHidesPosts() {
        String id=create(3).id(); UserContext.set(100L,null,"admin","approved");
        assertEquals(0,service.adminPosts(2L,1,20).total());
        assertThrows(BizException.class,() -> service.moderate(Long.valueOf(id),new ModerateReq(2L,true,"测试下架")));
        service.moderate(Long.valueOf(id),new ModerateReq(1L,true,"测试下架"));
        as(202); assertEquals(0,service.list("active",null,1,20).total());
        assertThrows(BizException.class,() -> service.detail(Long.valueOf(id)));
        assertThrows(BizException.class,() -> service.adminPosts(1L,1,20));
        UserContext.set(100L,null,"admin","approved");
        service.moderate(Long.valueOf(id),new ModerateReq(1L,false,"恢复"));
        assertFalse(service.adminDetail(1L,Long.valueOf(id)).hidden());
        assertEquals(8,service.adminProfiles(1L,1,20).total());
    }
    @Test void scannerResetsMonthEndsEventsAndExpiresPendingConfirmation() {
        String id=create(3).id(); join(id,202); join(id,203); ended(id);
        mark(id,202,203,"absent");
        LocalDateTime now=LocalDateTime.now(TimeZones.SHANGHAI);
        jdbc.update("UPDATE unilink_user SET exempt_used=TRUE,exempt_month='2000-01' WHERE id=203");
        jdbc.update("UPDATE post SET activity_time=? WHERE id=?",now.minusDays(8),id);
        lifecycle.scan(1L,now);
        assertEquals("ended",jdbc.queryForObject("SELECT status FROM post WHERE id=?",String.class,id));
        assertEquals("abandoned",jdbc.queryForObject("SELECT result FROM punctuality_record WHERE post_id=? AND user_id=203",String.class,id));
        assertEquals(0,count("SELECT exempt_used FROM unilink_user WHERE id=203"));
        assertEquals(0,count("SELECT success_count+no_show_count FROM unilink_user WHERE id=203"));
    }
    @Test void httpValidationAndStringIdsWork() throws Exception {
        String id=create(3).id();
        ResponseEntity<String> response=http.exchange("/buddy/posts/"+id,HttpMethod.GET,new HttpEntity<>(headers(202)),String.class);
        JsonNode body=json.readTree(response.getBody());
        assertEquals(0,body.path("code").asInt()); assertTrue(body.path("data").path("id").isTextual());
        CreateReq invalid=new CreateReq("错误人数","","study",LocalDateTime.now(TimeZones.SHANGHAI).plusHours(1),"图书馆",1,"beginner");
        ResponseEntity<String> invalidResponse=http.exchange("/buddy/posts",HttpMethod.POST,new HttpEntity<>(invalid,headers(202)),String.class);
        assertEquals(40000,json.readTree(invalidResponse.getBody()).path("code").asInt());
    }
    @Test void customThresholdSurvivesHttpDatabaseListAndAdminDetail() throws Exception {
        String threshold="熟悉 Python 或建模，愿意一起讨论";
        CreateReq request=new CreateReq("竞赛组队招聘","","other",LocalDateTime.now(TimeZones.SHANGHAI).plusHours(1),"讨论室",4,"  "+threshold+"  ");
        var created=http.exchange("/buddy/posts",HttpMethod.POST,new HttpEntity<>(request,headers(201)),String.class);
        JsonNode body=json.readTree(created.getBody());
        assertEquals(0,body.path("code").asInt());
        String id=body.path("data").path("id").asText();
        assertEquals(threshold,body.path("data").path("threshold").asText());
        assertEquals(threshold,jdbc.queryForObject("SELECT threshold FROM post WHERE id=?",String.class,id));
        var listed=http.exchange("/buddy/posts?category=other",HttpMethod.GET,new HttpEntity<>(headers(202)),String.class);
        assertEquals(threshold,json.readTree(listed.getBody()).path("data").path("items").get(0).path("threshold").asText());
        UserContext.set(100L,null,"admin","approved");
        assertEquals(threshold,service.adminDetail(1L,Long.valueOf(id)).threshold());
    }
    @Test void emptyAndMaximumThresholdsPersistWithoutTruncation() throws Exception {
        for (String threshold : new String[]{"", "学".repeat(80)}) {
            CreateReq request=new CreateReq("自习局","","study",LocalDateTime.now(TimeZones.SHANGHAI).plusHours(1),"图书馆",4,threshold);
            var created=http.exchange("/buddy/posts",HttpMethod.POST,new HttpEntity<>(request,headers(201)),String.class);
            JsonNode body=json.readTree(created.getBody());
            assertEquals(0,body.path("code").asInt());
            assertEquals(threshold,jdbc.queryForObject("SELECT threshold FROM post WHERE id=?",String.class,body.path("data").path("id").asText()));
        }
        CreateReq tooLong=new CreateReq("自习局","","study",LocalDateTime.now(TimeZones.SHANGHAI).plusHours(1),"图书馆",4,"学".repeat(81));
        var rejected=http.exchange("/buddy/posts",HttpMethod.POST,new HttpEntity<>(tooLong,headers(201)),String.class);
        assertEquals(40000,json.readTree(rejected.getBody()).path("code").asInt());
    }
    @Test void adminCanAuditMarkersOnlyInsideSelectedSchool() {
        String id=create(3).id(); join(id,202); join(id,203); ended(id); mark(id,202,203,"attended");
        UserContext.set(100L,null,"admin","approved");
        var votes=service.adminVotes(1L,Long.valueOf(id)); assertEquals(1,votes.size());
        assertEquals("202",votes.get(0).markerId()); assertEquals("203",votes.get(0).targetId());
        assertThrows(BizException.class,() -> service.adminVotes(2L,Long.valueOf(id)));
        assertEquals(1,service.adminOutcomes(1L,1,20).total()); assertEquals(0,service.adminOutcomes(2L,1,20).total());
    }
    @Test void actualHttpCreateJoinAndStringTargetConfirmationWork() throws Exception {
        CreateReq request=new CreateReq("HTTP拼车流程","","carpool",LocalDateTime.now(TimeZones.SHANGHAI).plusHours(1),"学校南门",2,"beginner");
        ResponseEntity<String> created=http.exchange("/buddy/posts",HttpMethod.POST,new HttpEntity<>(request,headers(201)),String.class);
        String id=json.readTree(created.getBody()).path("data").path("id").asText(); assertFalse(id.isEmpty());
        assertEquals("carpool",json.readTree(created.getBody()).path("data").path("category").asText());
        var filtered=http.exchange("/buddy/posts?category=carpool",HttpMethod.GET,new HttpEntity<>(headers(202)),String.class);
        assertEquals(0,json.readTree(filtered.getBody()).path("code").asInt());
        assertEquals(id,json.readTree(filtered.getBody()).path("data").path("items").get(0).path("id").asText());
        var unrelated=http.exchange("/buddy/posts?category=study",HttpMethod.GET,new HttpEntity<>(headers(202)),String.class);
        assertEquals(0,json.readTree(unrelated.getBody()).path("data").path("total").asInt());
        CreateReq removed=new CreateReq("旧类型","","show",request.activityTime(),"学校南门",2,"beginner");
        var rejected=http.exchange("/buddy/posts",HttpMethod.POST,new HttpEntity<>(removed,headers(201)),String.class);
        assertEquals(40000,json.readTree(rejected.getBody()).path("code").asInt());
        var removedFilter=http.exchange("/buddy/posts?category=show",HttpMethod.GET,new HttpEntity<>(headers(202)),String.class);
        assertEquals(40000,json.readTree(removedFilter.getBody()).path("code").asInt());
        var joined=http.exchange("/buddy/posts/"+id+"/join",HttpMethod.POST,new HttpEntity<>(null,headers(202)),String.class);
        assertEquals("full",json.readTree(joined.getBody()).path("data").path("status").asText()); ended(id);
        var marked=http.exchange("/punctuality/posts/"+id+"/marks",HttpMethod.POST,new HttpEntity<>(Map.of("targetId","202","result","attended"),headers(201)),String.class);
        assertEquals("attended",json.readTree(marked.getBody()).path("data").path("result").asText());
        var profile=http.exchange("/punctuality/me",HttpMethod.GET,new HttpEntity<>(headers(202)),String.class);
        assertEquals(1,json.readTree(profile.getBody()).path("data").path("successCount").asInt());
    }
    @Test void concurrentDuplicateJoinIsIdempotent() throws Exception {
        String id=create(2).id();
        ExecutorService pool=Executors.newFixedThreadPool(2); CountDownLatch start=new CountDownLatch(1);
        try {
            Callable<String> action=() -> { start.await(); as(202); try { return service.join(Long.valueOf(id)).id(); } finally { UserContext.clear(); } };
            Future<String> first=pool.submit(action), second=pool.submit(action); start.countDown();
            assertEquals(id,first.get(15,TimeUnit.SECONDS)); assertEquals(id,second.get(15,TimeUnit.SECONDS));
            assertEquals(2,count("SELECT joined_count FROM post WHERE id=?",id)); assertEquals(2,count("SELECT COUNT(*) FROM post_member WHERE post_id=?",id));
        } finally { pool.shutdownNow(); }
    }
    @Test void httpAdminEndpointsRejectOrdinaryUsersAndScopeAdminResults() throws Exception {
        create(2);
        var forbidden=http.exchange("/admin/buddy/posts?schoolId=1",HttpMethod.GET,new HttpEntity<>(headers(202)),String.class);
        assertEquals(403,forbidden.getStatusCode().value());
        var scoped=http.exchange("/admin/buddy/posts?schoolId=2",HttpMethod.GET,new HttpEntity<>(headers(100)),String.class);
        assertEquals(0,json.readTree(scoped.getBody()).path("data").path("total").asInt());
        var own=http.exchange("/admin/buddy/posts?schoolId=1",HttpMethod.GET,new HttpEntity<>(headers(100)),String.class);
        assertEquals(1,json.readTree(own.getBody()).path("data").path("total").asInt());
    }
}
