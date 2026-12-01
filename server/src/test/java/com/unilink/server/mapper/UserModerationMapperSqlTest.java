package com.unilink.server.mapper;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** 不连数据库，只渲染成员管理的动态 SQL，确认学校范围、关键词与状态筛选拼接正确。 */
class UserModerationMapperSqlTest {

    private static Configuration configuration;

    @BeforeAll
    static void setup() {
        configuration = new Configuration();
        configuration.setMapUnderscoreToCamelCase(true);
        configuration.addMapper(UserModerationMapper.class);
    }

    @Test
    void schoolScopeKeywordAndBannedFilter() {
        String sql = users(1L, "林", "banned");
        assertTrue(sql.contains("u.school_id=?"), sql);
        assertTrue(sql.contains("u.nickname LIKE CONCAT('%',?,'%')"), sql);
        assertTrue(sql.contains("u.banned_until > ?"), sql);
        assertFalse(sql.contains("u.muted_until > ?"), sql);
    }

    @Test
    void unassignedScopeWithoutFilters() {
        String sql = users(0L, "", "");
        assertTrue(sql.contains("u.school_id IS NULL"), sql);
        assertFalse(sql.contains("LIKE"), sql);
        assertFalse(sql.contains("banned_until >"), sql);
    }

    @Test
    void normalFilterExcludesActivePunishments() {
        String sql = users(1L, null, "normal");
        assertTrue(sql.contains("(u.banned_until IS NULL OR u.banned_until <= ?)"), sql);
        assertTrue(sql.contains("(u.muted_until IS NULL OR u.muted_until <= ?)"), sql);
    }

    @Test
    void deleteUserRespectsSchoolAndUnassignedScope() {
        Map<String, Object> schoolParams = new HashMap<>();
        schoolParams.put("schoolId", 1L);
        schoolParams.put("id", 7L);
        String schoolSql = configuration.getMappedStatement(UserModerationMapper.class.getName() + ".deleteUser")
                .getBoundSql(schoolParams).getSql().replaceAll("\\s+", " ");
        assertTrue(schoolSql.contains("u.school_id=?"), schoolSql);

        Map<String, Object> unassignedParams = new HashMap<>();
        unassignedParams.put("schoolId", 0L);
        unassignedParams.put("id", 7L);
        String unassignedSql = configuration.getMappedStatement(UserModerationMapper.class.getName() + ".deleteUser")
                .getBoundSql(unassignedParams).getSql().replaceAll("\\s+", " ");
        assertTrue(unassignedSql.contains("u.school_id IS NULL"), unassignedSql);
    }

    private static String users(long schoolId, String keyword, String status) {
        Map<String, Object> parameters = new HashMap<>();
        parameters.put("schoolId", schoolId);
        parameters.put("keyword", keyword);
        parameters.put("status", status);
        parameters.put("now", LocalDateTime.of(2026, 12, 1, 12, 0));
        parameters.put("offset", 0);
        parameters.put("limit", 20);
        BoundSql bound = configuration.getMappedStatement(UserModerationMapper.class.getName() + ".users")
                .getBoundSql(parameters);
        String sql = bound.getSql().replaceAll("\\s+", " ");
        System.out.println("RENDERED_SQL " + sql);
        return sql;
    }
}
