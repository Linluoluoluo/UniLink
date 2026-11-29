package com.unilink.server.service.workflow;

import static org.junit.jupiter.api.Assertions.*;

import com.unilink.server.common.*;
import com.unilink.server.dto.activity.ActivityDtos.*;
import com.unilink.server.dto.buddy.BuddyDtos.CreateReq;
import com.unilink.server.dto.buddy.BuddyDtos.LeaveReq;
import com.unilink.server.dto.team.TeamDtos.*;
import com.unilink.server.service.activity.*;
import com.unilink.server.service.buddy.BuddyService;
import com.unilink.server.service.chat.*;
import com.unilink.server.service.group.GroupService;
import com.unilink.server.service.team.*;
import com.unilink.server.service.treehole.TreeholeService;
import java.nio.file.*;
import java.sql.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.*;
import org.yaml.snakeyaml.Yaml;

@EnabledIfEnvironmentVariable(named="WORKFLOW_MYSQL_TEST",matches="true")
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.NONE,properties={"posts.scan-initial-delay-ms=3600000"})
class WorkflowMysqlTest {
    @org.springframework.test.context.bean.override.mockito.MockitoBean org.springframework.web.socket.server.standard.ServerEndpointExporter socketExporter;
    static String database,adminUrl,testUrl,username,password;
    @Autowired JdbcTemplate jdbc;@Autowired BuddyService buddy;@Autowired ActivityService activities;
    @Autowired TeamService teams;@Autowired TeamInvitationService invitations;
    @Autowired ChatService chat;@Autowired ChatFlowService flow;@Autowired GroupService groups;@Autowired TreeholeService treehole;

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
        database="unilink_workflow_verify_"+System.currentTimeMillis();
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
        if (!database.matches("unilink_workflow_verify_[0-9]+")) throw new IllegalStateException("Unexpected verification database name");
        try (Connection connection=DriverManager.getConnection(adminUrl,username,password); Statement statement=connection.createStatement()) {
            statement.executeUpdate("DROP DATABASE "+database);
        }
    }

    @BeforeEach void seed(){
        for(String table:List.of("workflow_notice","workflow_audit","activity_response","activity_change","post_member","post","team_application","team_member","team_gap","team","chat_message","conversation","icebreaker_card","chat_group_member","chat_group","post_report","treehole_hug"))jdbc.update("DELETE FROM "+table);
        jdbc.update("DELETE FROM unilink_user WHERE id BETWEEN 3001 AND 3009");
        for(long id:List.of(3001L,3002L,3003L,3004L,3009L))jdbc.update("INSERT INTO unilink_user(id,school_id,email,nickname,real_name,identity,auth_status,role,created_at,updated_at) VALUES(?,?,?,?, '测试同学','student','approved','user',?,?)",id,id==3009?2L:1L,"workflow-"+id+"@test.invalid","同学"+id,ActivityService.now(),ActivityService.now());
        as(3001);
    }
    @AfterEach void clear(){UserContext.clear();}
    void as(long id){UserContext.set(id,id==3009?2L:1L,"user","approved");}
    void admin(){UserContext.set(3004L,1L,"admin","approved");}
    long post(int capacity){as(3001);return Long.parseLong(buddy.create(new CreateReq("羽毛球","示例","sport",ActivityService.now().plusHours(3),"球场",capacity,"新手友好",ActivityService.now().plusHours(5))).id());}
    void join(long post,long user){as(user);buddy.join(post);}
    int count(String sql,Object...args){return Objects.requireNonNull(jdbc.queryForObject(sql,Integer.class,args));}

    @Test void changeConfirmAndTimeoutAreIdempotent(){long id=post(4);join(id,3002);join(id,3003);as(3001);var deadline=ActivityService.now().plusMinutes(30);activities.change(id,new ChangeReq(ActivityService.now().plusHours(4),ActivityService.now().plusHours(6),"室内馆",deadline,"下雨"));long change=jdbc.queryForObject("SELECT id FROM activity_change",Long.class);as(3002);activities.respond(change,new RespondReq("accept"));activities.respond(change,new RespondReq("accept"));activities.scan(1L,deadline.plusSeconds(1));activities.scan(1L,deadline.plusSeconds(1));assertEquals(2,count("SELECT joined_count FROM post WHERE id=?",id));assertEquals("change_timeout",jdbc.queryForObject("SELECT exit_reason FROM post_member WHERE post_id=? AND user_id=3003",String.class,id));assertEquals(3,count("SELECT COUNT(*) FROM post_member WHERE post_id=?",id));}
    @Test void schoolAndNonMemberCannotHandleChange(){long id=post(4);join(id,3002);as(3001);activities.change(id,new ChangeReq(ActivityService.now().plusHours(4),ActivityService.now().plusHours(5),"室内馆",ActivityService.now().plusMinutes(20),"调整"));long change=jdbc.queryForObject("SELECT id FROM activity_change",Long.class);as(3009);assertThrows(BizException.class,()->activities.detail(change));as(3003);assertThrows(BizException.class,()->activities.respond(change,new RespondReq("accept")));}
    @Test void cancellationPreventsJoinAndKeepsHistory(){long id=post(3);join(id,3002);as(3001);activities.cancel(id,new ReasonReq("天气原因"));as(3003);assertThrows(BizException.class,()->buddy.join(id));assertEquals("cancelled",buddy.detail(id).status());assertEquals(2,count("SELECT COUNT(*) FROM post_member WHERE post_id=?",id));}
    long team(){as(3001);var tag=teams.skillTags().get(0);var comp=teams.competitions().get(0);return Long.parseLong(teams.create(new CreateTeamReq("数据分析队","清洗与可视化",Long.parseLong(comp.id()),List.of(new GapReq(Long.parseLong(tag.id()),1,"数据清洗和图表")),4,6,ActivityService.now().plusDays(7))).id());}
    void apply(long team,long user){as(user);var detail=teams.detail(team);var gap=detail.gaps().get(0);teams.apply(team,new ApplyReq(List.of(gap.tagName()),"可承担分析",Long.parseLong(gap.id()),"周末",null));}
    @Test void invitationDoesNotJoinUntilAccepted(){long team=team();apply(team,3002);as(3001);teams.decide(team,3002L,new DecideReq("accept"));assertEquals(1,count("SELECT reserved FROM team_gap WHERE team_id=?",team));assertEquals(1,count("SELECT COUNT(*) FROM team_member WHERE team_id=?",team));long invite=jdbc.queryForObject("SELECT id FROM team_application",Long.class);as(3002);invitations.respond(invite,"accept");invitations.respond(invite,"accept");assertEquals(0,count("SELECT reserved FROM team_gap WHERE team_id=?",team));assertEquals(1,count("SELECT filled FROM team_gap WHERE team_id=?",team));assertEquals(2,count("SELECT COUNT(*) FROM team_member WHERE team_id=?",team));}
    @Test void concurrentInvitationsCannotOverReserve()throws Exception{long team=team();apply(team,3002);apply(team,3003);ExecutorService pool=Executors.newFixedThreadPool(2);try{List<Future<Boolean>> results=new ArrayList<>();for(long user:List.of(3002L,3003L))results.add(pool.submit(()->{as(3001);try{teams.decide(team,user,new DecideReq("accept"));return true;}catch(BizException e){return false;}finally{UserContext.clear();}}));int success=0;for(var result:results)if(result.get())success++;assertEquals(1,success);assertEquals(1,count("SELECT reserved FROM team_gap WHERE team_id=?",team));}finally{pool.shutdownNow();}}

    @Test void lateLeaveRequiresPrivateReasonAndOrganizerApproval() {
        as(3001);
        long id=Long.parseLong(buddy.create(new CreateReq("急约羽毛球","示例","sport",ActivityService.now().plusMinutes(80),"球场",3,"新手友好",ActivityService.now().plusHours(3))).id());
        join(id,3002);
        as(3002);
        assertThrows(BizException.class,()->buddy.leave(id));
        buddy.requestLeave(id,new LeaveReq("临时有课冲突"));
        assertEquals(2,count("SELECT joined_count FROM post WHERE id=?",id));
        assertEquals(1,count("SELECT COUNT(*) FROM chat_message WHERE sender_id=3002 AND content LIKE '%临时有课冲突%'"));
        long change=jdbc.queryForObject("SELECT id FROM activity_change WHERE kind='leave_request'",Long.class);
        as(3001);
        activities.respond(change,new RespondReq("reject"));
        assertEquals(2,count("SELECT joined_count FROM post WHERE id=?",id));
        as(3002);
        buddy.requestLeave(id,new LeaveReq("导师要求去实验室"));
        long second=jdbc.queryForObject("SELECT id FROM activity_change WHERE kind='leave_request' AND state='pending'",Long.class);
        as(3001);
        activities.respond(second,new RespondReq("accept"));
        activities.respond(second,new RespondReq("accept"));
        assertEquals(1,count("SELECT joined_count FROM post WHERE id=?",id));
        assertEquals("approved_late_leave",jdbc.queryForObject("SELECT exit_reason FROM post_member WHERE post_id=? AND user_id=3002",String.class,id));
    }

    @Test void consultationRequiresResponseAndDeliveryDeduplicates(){as(3001);long id=Long.parseLong(chat.open(3002L).id());var first=chat.send(id,"首次咨询","workflow_message_01");assertEquals(first.message().id(),chat.send(id,"首次咨询","workflow_message_01").message().id());assertThrows(com.unilink.server.chat.ChatRateLimitException.class,()->chat.send(id,"重复咨询","workflow_message_02"));as(3002);flow.respond(id,"accept");as(3001);chat.send(id,"正常消息1","workflow_message_03");chat.send(id,"正常消息2","workflow_message_04");assertEquals(3,count("SELECT COUNT(*) FROM chat_message WHERE conversation_id=?",id));}
    @Test void rejectionStopsContact(){as(3001);long id=Long.parseLong(chat.open(3002L).id());chat.send(id,"咨询");as(3002);flow.respond(id,"exit");as(3001);assertThrows(com.unilink.server.chat.ChatRateLimitException.class,()->chat.send(id,"再次联系"));}
    @Test void treeholeBanDoesNotRevokeCampusIdentity(){as(3001);long id=Long.parseLong(treehole.create(new com.unilink.server.dto.treehole.TreeholeDtos.CreateReq("匿名测试")).id());as(3002);treehole.report(id,new com.unilink.server.dto.treehole.TreeholeDtos.ReportReq("违规"));long report=jdbc.queryForObject("SELECT id FROM post_report",Long.class);admin();treehole.adminResolve(report,new com.unilink.server.dto.treehole.TreeholeDtos.ResolveReq(1L,"ban","核实"));assertEquals("approved",jdbc.queryForObject("SELECT auth_status FROM unilink_user WHERE id=3001",String.class));as(3001);assertThrows(BizException.class,()->treehole.create(new com.unilink.server.dto.treehole.TreeholeDtos.CreateReq("再发")));assertNotNull(buddy.create(new CreateReq("继续参加",null,"study",ActivityService.now().plusHours(3),"图书馆",3,"")));}
    @Test void teamGroupAndGroupMessageRetryAreUnique(){long team=team();long id=Long.parseLong(groups.createFromTeam(team).id());assertEquals(id,Long.parseLong(groups.createFromTeam(team).id()));var first=groups.send(id,"集合安排","workflow_group_message_01");assertEquals(first.id(),groups.send(id,"集合安排","workflow_group_message_01").id());assertEquals(1,count("SELECT COUNT(*) FROM chat_message WHERE group_id=?",id));}
    @Test void emptyTreeholeFeedIsValid(){as(3001);assertTrue(treehole.list(1,20).items().isEmpty());}
    @Test void backupCanRestoreAndValidateRelations()throws Exception{
        long id=post(3);join(id,3002);long team=team();apply(team,3002);as(3001);teams.decide(team,3002L,new DecideReq("accept"));
        Path folder=Path.of("..",".ppt-build","quality").toAbsolutePath().normalize();Files.createDirectories(folder);Path dump=folder.resolve(database+".sql");String restore="unilink_restore_"+System.currentTimeMillis();
        Path script=Path.of("..","scripts","quality","backup_restore.py").toAbsolutePath().normalize();
        String python=System.getenv().getOrDefault("UNILINK_PYTHON","python3");
        for(String operation:List.of("backup","restore")){
            ProcessBuilder builder=new ProcessBuilder(python,script.toString(),operation,"--database",operation.equals("backup")?database:restore,"--file",dump.toString());
            var env=builder.environment();env.put("DB_USERNAME",username);env.put("DB_PASSWORD",password);
            var uri=java.net.URI.create(adminUrl.substring(5));env.put("DB_HOST",uri.getHost());env.put("DB_PORT",Integer.toString(uri.getPort()<0?3306:uri.getPort()));
            builder.redirectErrorStream(true);Process process=builder.start();String result=new String(process.getInputStream().readAllBytes(),java.nio.charset.StandardCharsets.UTF_8);assertEquals(0,process.waitFor(),result);
        }
        assertTrue(Files.exists(Path.of(dump+".restore.json")));
        if(!restore.matches("unilink_restore_[0-9]+"))throw new IllegalStateException("Unexpected restore target");
        try(Connection c=DriverManager.getConnection(adminUrl,username,password);Statement statement=c.createStatement()){statement.executeUpdate("DROP DATABASE "+restore);}
    }

    @Test void voluntaryExitRetainsHistoryAndClosesChangeTask(){
        long id=post(3);join(id,3002);as(3001);activities.change(id,new ChangeReq(ActivityService.now().plusHours(4),ActivityService.now().plusHours(6),"室内馆",ActivityService.now().plusMinutes(30),"下雨"));
        as(3002);buddy.leave(id);assertEquals(1,count("SELECT COUNT(*) FROM post_member WHERE post_id=? AND user_id=3002 AND state='left'",id));
        assertEquals(0,count("SELECT COUNT(*) FROM workflow_notice WHERE user_id=3002 AND kind='change' AND state='pending'"));
        buddy.join(id);assertEquals(1,count("SELECT COUNT(*) FROM post_member WHERE post_id=? AND user_id=3002",id));
        assertEquals(1,count("SELECT COUNT(*) FROM workflow_audit WHERE kind='membership' AND actor_id=3002 AND ref_id=?",id));
    }
}
