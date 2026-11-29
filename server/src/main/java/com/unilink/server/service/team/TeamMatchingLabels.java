package com.unilink.server.service.team;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.text.Normalizer;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

final class TeamMatchingLabels {
    private static final List<List<String>> ROLE_SKILLS = List.of(
            List.of("statistics", "python", "visualization"), List.of("python", "frontend", "testing"),
            List.of("electronics", "cad", "testing"), List.of("experiment", "documentation", "statistics"),
            List.of("survey", "interview", "statistics"), List.of("literature", "documentation", "interview"),
            List.of("visualization", "frontend", "cad"), List.of("presentation", "documentation", "visualization"));
    private static final Map<String, Skill> ALIASES = Map.ofEntries(
            Map.entry("数学建模", new Skill("statistics", 0)), Map.entry("数据分析", new Skill("statistics", 0)),
            Map.entry("python", new Skill("python", 1)), Map.entry("java", new Skill("java", 1)),
            Map.entry("前端开发", new Skill("frontend", 1)), Map.entry("后端开发", new Skill("backend", 1)),
            Map.entry("算法竞赛", new Skill("algorithms", 1)), Map.entry("论文写作", new Skill("literature", 5)),
            Map.entry("ppt/demo", new Skill("presentation", 7)), Map.entry("演讲答辩", new Skill("presentation", 7)));
    private final Map<String, Topic> topics = new HashMap<>();

    TeamMatchingLabels() throws IOException {
        try (var input = TeamMatchingLabels.class.getResourceAsStream("/models/team-matching-topics.json")) {
            if (input == null) throw new IOException("Missing team matching topic catalog");
            var catalog = new ObjectMapper().readTree(input);
            for (var row : catalog) {
                var topic = new Topic(row.get(0).asText(), row.get(1).asText(), row.get(3).asBoolean());
                topics.put(normalize(row.get(2).asText()), topic);
            }
        }
        alias("数学建模竞赛", "全国大学生数学建模竞赛");
        alias("互联网+", "中国国际大学生创新大赛");
        alias("创新创业训练", "全国大学生创新创业训练计划年会展示");
    }

    private void alias(String name, String canonical) {
        var topic = topics.get(normalize(canonical));
        if (topic != null) topics.put(normalize(name), topic);
    }

    Topic topic(String name) {
        return topics.getOrDefault(normalize(name), new Topic("catalog:" + normalize(name), "custom", false));
    }

    static String normalize(String value) {
        return Normalizer.normalize(value.strip(), Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
    }

    static Skill skill(String name) {
        String tag = normalize(name);
        Skill alias = ALIASES.get(tag);
        if (alias != null) return alias;
        for (int role = 0; role < ROLE_SKILLS.size(); role++) {
            if (ROLE_SKILLS.get(role).contains(tag)) return new Skill(tag, role);
        }
        return new Skill(tag, -1);
    }

    static boolean transferable(List<Skill> offered, Skill required) {
        return ROLE_SKILLS.stream().filter(tags -> tags.contains(required.tag()))
                .anyMatch(tags -> offered.stream().anyMatch(skill -> tags.contains(skill.tag())));
    }

    record Topic(String id, String category, boolean research) {}
    record Skill(String tag, int role) {}
}
