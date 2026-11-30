package com.unilink.server.service.team;

import com.unilink.server.dto.team.TeamDtos.MatchingVO;
import com.unilink.server.entity.team.TeamModels.RecruitmentSlot;
import com.unilink.server.service.team.TeamMatchingLabels.Skill;
import com.unilink.server.service.team.TeamMatchingLabels.Topic;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class TeamMatchingGraph {
    static final int ENTITIES = 64;
    static final int USERS = 48;
    static final int GROUPS = 10;
    static final int GROUP_SIZE = 10;
    static final int POSITIONS = 256;
    static final int[] WAIT_TICKS = {1, 24, 48};
    static final int WAIT = 0, CREATE = 1, EDIT = 2, SHOW = 3;
    private static final float[] POSITION_WEIGHTS = {0.32f, 0.13f, 0.08f, 0.15f, 0.08f, 0.14f, 0.10f};
    private static final Map<String, Integer> NODES = Map.of("user", 65, "intent", 65, "post", 65,
            "activity", 129, "keyword", 1, "position", 257, "skill", 65, "track", 65);
    private static final List<String> RELATIONS = List.of(
            "user___publishes___intent", "intent___owned_by___user",
            "user___publishes___post", "post___owned_by___user",
            "activity___describes___intent", "intent___in_activity___activity",
            "activity___describes___post", "post___in_activity___activity",
            "keyword___describes___intent", "intent___has_keyword___keyword",
            "keyword___describes___post", "post___has_keyword___keyword",
            "post___has_position___position", "position___in_post___post",
            "user___offers_skill___skill", "skill___offered_by___user",
            "position___needs_skill___skill", "skill___needed_by___position",
            "activity___has_track___track", "track___in_activity___activity",
            "intent___selects_track___track", "track___selected_by_intent___intent",
            "post___selects_track___track", "track___selected_by_post___post");
    private static final Set<String> STATE_NAMES = Set.of("candidate_entity_types", "candidate_entity_indices",
            "candidate_user_indices", "focus_entity_type", "focus_entity_index", "group_entity_types",
            "group_entity_indices", "group_entity_padding", "group_scalar_features", "pair_features",
            "policy_scalar_features", "action_mask", "wait_mask", "operation_mask", "group_mask",
            "entity_mask", "user_mask", "position_intent_indices", "position_indices", "position_features");

    private final Topic topic;
    private final LocalDateTime now;
    private final List<Skill> offered;
    private final Integer hours;
    private final List<Recruitment> recruitments;
    private final long applicant;
    private final Map<Long, Integer> users = new LinkedHashMap<>();
    private final Map<String, Integer> skills = new LinkedHashMap<>();
    private final Map<String, Object> staticInputs = new LinkedHashMap<>();
    private final Map<String, Integer> edgeOffsets = new LinkedHashMap<>();
    private final List<Integer> positionTeams = new ArrayList<>();
    private final float[][] pairs = new float[ENTITIES][6];
    private final MessageDigest digest;

    TeamMatchingGraph(Topic topic, long applicant, List<String> tags, Integer hours,
            List<RecruitmentSlot> slots, LocalDateTime now) {
        this.topic = topic;
        this.applicant = applicant;
        this.offered = tags.stream().map(TeamMatchingLabels::skill).distinct().toList();
        this.hours = hours;
        this.now = now;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException("Missing SHA-256", error);
        }
        var byTeam = new LinkedHashMap<Long, List<RecruitmentSlot>>();
        for (var slot : slots) byTeam.computeIfAbsent(slot.getTeamId(), unused -> new ArrayList<>()).add(slot);
        recruitments = byTeam.values().stream().map(this::recruitment)
                .filter(item -> item.vo().matches() > 0)
                .sorted(Comparator.comparingDouble((Recruitment item) -> weight(item.positions().get(0).features()))
                        .reversed()).limit(ENTITIES - 1).toList();
        buildStaticInputs();
    }

    static Set<String> inputNames() {
        var names = new java.util.HashSet<>(STATE_NAMES);
        NODES.keySet().forEach(node -> names.add("node_" + node));
        RELATIONS.forEach(relation -> names.add("edge_" + relation));
        return Set.copyOf(names);
    }

    int entityCount() { return recruitments.size() + 1; }
    int teamForPosition(int position) { return positionTeams.get(position); }
    int positionCount() { return positionTeams.size(); }
    MatchingVO result(int index) { return recruitments.get(index - 1).vo(); }
    long owner(int index) { return index == 0 ? applicant : recruitments.get(index - 1).owner(); }

    private Recruitment recruitment(List<RecruitmentSlot> slots) {
        var first = slots.get(0);
        var positions = slots.stream().map(slot -> {
            Skill required = TeamMatchingLabels.skill(slot.getTagName());
            boolean direct = offered.stream().anyMatch(skill -> skill.tag().equals(required.tag()));
            boolean related = !direct && TeamMatchingLabels.transferable(offered, required);
            boolean role = required.role() >= 0 && offered.stream().anyMatch(skill -> skill.role() == required.role());
            boolean knownHours = hours != null && slot.getWeeklyHours() != null;
            float hoursFit = knownHours ? Math.min(1, (float) hours / Math.max(1, slot.getWeeklyHours())) : 0.5f;
            return new Position(slot, required, new float[] {flag(direct), flag(related), 0, flag(role),
                    0, hoursFit, 0.5f, flag(knownHours)});
        }).sorted(Comparator.comparingDouble((Position item) -> weight(item.features())).reversed()).toList();
        int matches = (int) positions.stream().filter(item -> item.features()[0] + item.features()[1] > 0).count();
        String category = first.getCategory() != null ? first.getCategory() : (topic.research() ? "research" : "competition");
        var vo = new MatchingVO(first.getTeamId().toString(), first.getTeamName(), first.getCompetitionName(),
                category, matches, slots.stream().map(RecruitmentSlot::getTagName).distinct().toList());
        return new Recruitment(vo, first.getOwnerId(), positions.stream().limit(4).toList());
    }

    private void buildStaticInputs() {
        NODES.forEach((node, count) -> staticInputs.put("node_" + node, new float[count][128]));
        for (String relation : RELATIONS) {
            int size = relation.contains("keyword") ? 1 : relation.contains("position") || relation.contains("skill")
                    ? 320 : 128;
            staticInputs.put("edge_" + relation, new long[2][size]);
        }
        var positionIntent = new long[POSITIONS];
        var positionIndices = new long[POSITIONS];
        var positionFeatures = new float[POSITIONS][8];
        staticInputs.put("position_intent_indices", positionIntent);
        staticInputs.put("position_indices", positionIndices);
        staticInputs.put("position_features", positionFeatures);
        topicFeatures(node("activity", 1));
        int userIndex = userIndex(applicant);
        var intent = node("intent", 1);
        topicFeatures(intent);
        intent[80] = flag(topic.research());
        intent[82] = 1;
        intent[85] = scaled(hours, 40);
        intent[86] = flag(hours != null);
        intent[91] = 1;
        intent[95] = 1;
        for (Skill skill : offered) {
            intent[64 + bucket(skill.tag(), 16)] = 1;
            if (skill.role() >= 0) intent[48 + skill.role()] = 1;
            int skillIndex = skillIndex(skill.tag());
            connect("user___offers_skill___skill", "skill___offered_by___user", userIndex, skillIndex);
        }
        connect("user___publishes___intent", "intent___owned_by___user", userIndex, 1);
        connect("activity___describes___intent", "intent___in_activity___activity", 1, 1);
        pairs[0] = new float[] {1, 0, 0, 1, 1, 0};
        for (int index = 1; index < entityCount(); index++) {
            var recruitment = recruitments.get(index - 1);
            var slot = recruitment.positions().get(0).row();
            var post = node("post", index);
            topicFeatures(post);
            post[80] = flag(topic.research());
            post[81] = post[82] = post[84] = post[95] = 1;
            post[85] = scaled(slot.getWeeklyHours(), 40);
            post[86] = flag(slot.getWeeklyHours() != null);
            post[87] = scaled(slot.getDurationWeeks(), 24);
            post[88] = flag(slot.getDurationWeeks() != null);
            post[125] = deadline(slot);
            post[126] = Math.min(1, recruitment.positions().stream().mapToInt(p -> available(p.row())).sum() / 10f);
            post[127] = Math.min(1, recruitment.positions().stream().mapToInt(p -> p.row().getReserved()).sum() / 10f);
            connect("user___publishes___post", "post___owned_by___user", userIndex(recruitment.owner()), index);
            connect("activity___describes___post", "post___in_activity___activity", 1, index);
            float[] best = recruitment.positions().get(0).features();
            pairs[index] = new float[] {1, best[0] + 0.4f * best[1], best[3], best[5], best[6], best[2]};
            for (var position : recruitment.positions()) {
                int pairIndex = positionTeams.size();
                int positionIndex = pairIndex + 1;
                positionTeams.add(index);
                var features = node("position", positionIndex);
                if (position.skill().role() >= 0) features[position.skill().role()] = 1;
                var gap = position.row();
                features[80] = scaled(gap.getWeeklyHours(), 40);
                features[81] = flag(gap.getWeeklyHours() != null);
                features[82] = scaled(gap.getDurationWeeks(), 24);
                features[83] = flag(gap.getDurationWeeks() != null);
                features[86] = scaled(gap.getSeats(), 10);
                features[87] = scaled(gap.getFilled(), 10);
                features[88] = scaled(gap.getReserved(), 10);
                features[89] = available(gap) / 10f;
                features[90] = deadline(gap);
                connect("post___has_position___position", "position___in_post___post", index, positionIndex);
                int skillIndex = skillIndex(position.skill().tag());
                if (skillIndex > 0) {
                    connect("position___needs_skill___skill", "skill___needed_by___position", positionIndex, skillIndex);
                }
                positionIntent[pairIndex] = 1;
                positionIndices[pairIndex] = positionIndex;
                positionFeatures[pairIndex] = position.features();
            }
        }
    }

    Map<String, Object> inputs(List<Group> groups, List<Action> actions, int elapsedTicks) {
        var values = new LinkedHashMap<>(staticInputs);
        var types = new long[1][ENTITIES];
        Arrays.fill(types[0], -1);
        var indices = new long[1][ENTITIES];
        var entityMask = new boolean[1][ENTITIES];
        for (int index = 0; index < entityCount(); index++) {
            types[0][index] = index == 0 ? 0 : 1;
            indices[0][index] = Math.max(1, index);
            entityMask[0][index] = true;
        }
        var candidateUsers = new long[1][USERS];
        var userMask = new boolean[1][USERS];
        for (int index = 0; index < Math.min(USERS, users.size()); index++) {
            candidateUsers[0][index] = index + 1;
            userMask[0][index] = true;
        }
        var groupTypes = new long[1][GROUPS][GROUP_SIZE];
        var groupIndices = new long[1][GROUPS][GROUP_SIZE];
        var groupPadding = new boolean[1][GROUPS][GROUP_SIZE];
        var groupFeatures = new float[1][GROUPS][8];
        var groupMask = new boolean[1][GROUPS];
        for (int index = 0; index < GROUPS; index++) {
            Arrays.fill(groupTypes[0][index], -1);
            Arrays.fill(groupPadding[0][index], true);
        }
        groupMask[0][0] = true;
        for (int index = 0; index < groups.size(); index++) {
            var group = groups.get(index);
            groupMask[0][index] = true;
            int postCount = 0;
            int seats = 0;
            int applicable = 0;
            for (int member = 0; member < group.members.size(); member++) {
                int entity = group.members.get(member);
                groupTypes[0][index][member] = entity == 0 ? 0 : 1;
                groupIndices[0][index][member] = Math.max(1, entity);
                groupPadding[0][index][member] = false;
                if (entity > 0) {
                    postCount++;
                    var recruitment = recruitments.get(entity - 1);
                    seats += recruitment.positions().stream().mapToInt(p -> available(p.row())).sum();
                    applicable += recruitment.vo().matches();
                }
            }
            float filled = flag(group.members.contains(0) && applicable > 0);
            groupFeatures[0][index] = new float[] {group.members.size() / 10f, postCount / 3f,
                    group.members.size() / 10f, Math.min(1, group.edits / 20f), flag(group.shown) / 10,
                    filled / Math.max(1, seats), filled / 10, Math.min(1, applicable * filled / 20)};
        }
        var policy = new float[1][24];
        policy[0][0] = users.size() / 128f;
        policy[0][1] = entityCount() / (float) ENTITIES;
        policy[0][2] = groups.size() / (float) GROUPS;
        policy[0][4] = flag(entityCount() > 1);
        policy[0][5] = Math.min(1, elapsedTicks / 336f);
        double day = 2 * Math.PI * (now.toLocalTime().toSecondOfDay() / 86400.0 + elapsedTicks / 48.0);
        policy[0][6] = (float) Math.sin(day);
        policy[0][7] = (float) Math.cos(day);
        var actionMask = new boolean[1][4];
        actions.forEach(action -> actionMask[0][action.type()] = true);
        values.put("candidate_entity_types", types);
        values.put("candidate_entity_indices", indices);
        values.put("candidate_user_indices", candidateUsers);
        values.put("focus_entity_type", new long[] {0});
        values.put("focus_entity_index", new long[] {1});
        values.put("group_entity_types", groupTypes);
        values.put("group_entity_indices", groupIndices);
        values.put("group_entity_padding", groupPadding);
        values.put("group_scalar_features", groupFeatures);
        values.put("pair_features", new float[][][] {pairs});
        values.put("policy_scalar_features", policy);
        values.put("action_mask", actionMask);
        values.put("wait_mask", new boolean[][] {{true, true, true}});
        values.put("operation_mask", new boolean[][] {{true, true}});
        values.put("group_mask", groupMask);
        values.put("entity_mask", entityMask);
        values.put("user_mask", userMask);
        return values;
    }

    private int userIndex(long owner) {
        return users.computeIfAbsent(owner, unused -> {
            int index = users.size() + 1;
            var vector = node("user", index);
            vector[16 + bucket("project:" + topic.id(), 32)] = 1;
            vector[82] = 1;
            return index;
        });
    }

    private int skillIndex(String tag) {
        return skills.computeIfAbsent(tag, unused -> {
            int index = skills.size() + 1;
            if (index >= NODES.get("skill")) return 0;
            node("skill", index)[bucket(tag, 80)] = 1;
            return index;
        });
    }

    private void topicFeatures(float[] vector) {
        vector[bucket("category:" + topic.category(), 16)] = 1;
        vector[16 + bucket("project:" + topic.id(), 32)] = 1;
    }

    private float[] node(String type, int index) { return ((float[][]) staticInputs.get("node_" + type))[index]; }

    private void connect(String forward, String reverse, int source, int destination) {
        edge(forward, source, destination);
        edge(reverse, destination, source);
    }

    private void edge(String relation, int source, int destination) {
        var entries = (long[][]) staticInputs.get("edge_" + relation);
        int index = edgeOffsets.merge(relation, 1, Integer::sum) - 1;
        entries[0][index] = source;
        entries[1][index] = destination;
    }

    private int bucket(String tag, int size) {
        int number = ByteBuffer.wrap(digest.digest(tag.getBytes(StandardCharsets.UTF_8))).getInt();
        return Integer.remainderUnsigned(number, size);
    }

    private float deadline(RecruitmentSlot slot) {
        if (slot.getRecruitDeadline() == null) return 1;
        return Math.max(0, Math.min(1, Duration.between(now, slot.getRecruitDeadline()).toMinutes() / 7200f));
    }

    private static int available(RecruitmentSlot slot) { return slot.getSeats() - slot.getFilled() - slot.getReserved(); }
    private static float flag(boolean value) { return value ? 1 : 0; }
    private static float scaled(Integer value, int range) { return value == null ? 0 : (float) value / range; }
    private static float weight(float[] features) {
        float result = 0;
        for (int index = 0; index < POSITION_WEIGHTS.length; index++) result += POSITION_WEIGHTS[index] * features[index];
        return result;
    }

    private record Position(RecruitmentSlot row, Skill skill, float[] features) {}
    private record Recruitment(MatchingVO vo, long owner, List<Position> positions) {}
    record Action(int type, int group, int operation, int entity) {}

    static final class Group {
        final List<Integer> members = new ArrayList<>();
        int edits = 1;
        boolean shown;

        Group(int seed) { members.add(seed); }
    }
}
