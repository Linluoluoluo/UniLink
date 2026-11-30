package com.unilink.server.service.team;

import ai.onnxruntime.OrtException;
import com.unilink.server.dto.team.TeamDtos.MatchingStatusVO;
import com.unilink.server.dto.team.TeamDtos.MatchingVO;
import com.unilink.server.entity.team.TeamModels.Profile;
import com.unilink.server.entity.team.TeamModels.RecruitmentSlot;
import com.unilink.server.mapper.team.TeamMapper;
import com.unilink.server.service.team.TeamMatchingGraph.Action;
import com.unilink.server.service.team.TeamMatchingGraph.Group;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.SplittableRandom;
import java.util.concurrent.Semaphore;
import java.util.function.ToIntFunction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import static com.unilink.server.service.team.TeamMatchingGraph.*;

@Service
public class TeamMatchingPlanner {
    private static final Logger LOG = LoggerFactory.getLogger(TeamMatchingPlanner.class);
    private static final int MAX_RESULTS = 10;
    private static final int ROLLOUTS = 2;
    private static final int MAX_ACTIONS = 48;
    private static final int TOP_K = 2;
    private static final double TEMPERATURE = 0.8;

    private final TeamMapper mapper;
    private final String location;
    private final boolean enabled;
    private final Semaphore concurrency = new Semaphore(2);
    private final Map<CacheKey, List<MatchingVO>> cache = new LinkedHashMap<>(128, 0.75f, true);
    private TeamMatchingLabels labels;
    private TeamOnnxModel model;
    private volatile String error;

    public TeamMatchingPlanner(TeamMapper mapper,
            @Value("${team.matching.model-path:classpath:/models/unilink-team-matching.onnx}") String location,
            @Value("${team.matching.enabled:true}") boolean enabled) {
        this.mapper = mapper;
        this.location = location.isBlank() ? TeamOnnxModel.LOCATION : location;
        this.enabled = enabled;
    }

    @PostConstruct
    void load() {
        if (!enabled) return;
        try {
            labels = new TeamMatchingLabels();
            model = new TeamOnnxModel(location);
            LOG.info("Loaded native team matching policy {}", model.name());
        } catch (IOException | OrtException | RuntimeException | LinkageError failure) {
            error = "模型加载失败";
            LOG.warn("Team matching ONNX could not load; using SQL recommendations", failure);
        }
    }

    @PreDestroy
    void close() {
        if (model == null) return;
        try {
            model.close();
        } catch (OrtException failure) {
            LOG.warn("Could not close team matching ONNX session", failure);
        }
    }

    MatchingStatusVO status() {
        return new MatchingStatusVO(enabled, model != null && error == null, model == null ? null : model.name(), error);
    }

    Optional<List<MatchingVO>> recommend(long schoolId, long userId, Profile profile,
            List<String> tags, LocalDateTime now) {
        return recommend(schoolId, userId, profile, tags, null, now);
    }

    Optional<List<MatchingVO>> recommend(long schoolId, long userId, Profile profile,
            List<String> tags, String category, LocalDateTime now) {
        if (model == null) return Optional.empty();
        var slots = List.copyOf(mapper.matchingRecruitmentSlots(schoolId, userId, profile.getTargetEvent(), category));
        var key = new CacheKey(schoolId, userId, profile.getTargetEvent(), category, List.copyOf(tags),
                profile.getWeeklyHours(), now.toEpochSecond(ZoneOffset.ofHours(8)) / 300, slots);
        synchronized (cache) {
            var stored = cache.get(key);
            if (stored != null) return Optional.of(stored);
        }
        if (!concurrency.tryAcquire()) return Optional.empty();
        try {
            var byEvent = new LinkedHashMap<String, List<RecruitmentSlot>>();
            for (var slot : slots) {
                byEvent.computeIfAbsent(slot.getCompetitionName(), unused -> new ArrayList<>()).add(slot);
            }
            var combined = new ArrayList<MatchingVO>();
            for (var entry : byEvent.entrySet()) {
                if (combined.size() >= MAX_RESULTS) break;
                var graph = new TeamMatchingGraph(labels.topic(entry.getKey()), userId, tags, key.hours(), entry.getValue(), now);
                var planned = plan(graph, java.util.Objects.hash(key.hashCode(), entry.getKey()));
                if (graph.entityCount() > 1) error = null;
                for (var item : planned) {
                    if (combined.size() >= MAX_RESULTS) break;
                    combined.add(item);
                }
            }
            var result = List.copyOf(combined);
            synchronized (cache) {
                cache.put(key, result);
                if (cache.size() > 128) cache.remove(cache.keySet().iterator().next());
            }
            return Optional.of(result);
        } catch (OrtException | RuntimeException failure) {
            if (error == null) LOG.warn("Team matching ONNX inference failed; using SQL recommendations", failure);
            error = "推理失败，已切换规则推荐";
            return Optional.empty();
        } finally {
            concurrency.release();
        }
    }

    private List<MatchingVO> plan(TeamMatchingGraph graph, long seed) throws OrtException {
        if (graph.entityCount() == 1) return List.of();
        var recommended = new LinkedHashSet<Integer>();
        var positionScores = new double[graph.entityCount()];
        java.util.Arrays.fill(positionScores, Double.NEGATIVE_INFINITY);
        for (int rollout = 0; rollout < ROLLOUTS && recommended.size() < MAX_RESULTS; rollout++) {
            var random = new SplittableRandom(seed + rollout * 7919L);
            var groups = new ArrayList<Group>();
            int elapsed = 0;
            for (int step = 0; step < MAX_ACTIONS && elapsed < 336; step++) {
                var actions = legalActions(graph, groups, recommended);
                var output = model.infer(graph.inputs(groups, actions, elapsed));
                if (rollout == 0 && step == 0) {
                    for (int pair = 0; pair < graph.positionCount(); pair++) {
                        int team = graph.teamForPosition(pair);
                        if (Float.isFinite(output.position()[pair])) {
                            positionScores[team] = Math.max(positionScores[team], output.position()[pair]);
                        }
                    }
                    if (java.util.Arrays.stream(positionScores).noneMatch(Double::isFinite)) {
                        throw new IllegalStateException("Team model returned no finite position scores");
                    }
                }
                if (recommended.size() >= graph.entityCount() - 1) break;
                Action action = decode(output, actions, random);
                switch (action.type()) {
                    case WAIT -> elapsed += WAIT_TICKS[action.entity()];
                    case CREATE -> groups.add(new Group(action.entity()));
                    case EDIT -> {
                        Group group = groups.get(action.group());
                        if (action.operation() == 0) group.members.add(action.entity());
                        else group.members.remove(Integer.valueOf(action.entity()));
                        group.edits++;
                    }
                    case SHOW -> {
                        Group group = groups.get(action.group());
                        group.members.stream().filter(entity -> entity != 0).forEach(recommended::add);
                        group.shown = true;
                        group.edits++;
                    }
                    default -> throw new IllegalStateException("Unknown action " + action.type());
                }
                if (recommended.size() >= MAX_RESULTS) break;
            }
        }
        // Fill remaining recommendations with the same model's position head.
        return java.util.stream.IntStream.range(1, graph.entityCount()).boxed()
                .sorted(Comparator.<Integer, Boolean>comparing(recommended::contains).reversed()
                        .thenComparing(Comparator.comparingDouble((Integer index) -> positionScores[index]).reversed()))
                .limit(MAX_RESULTS).map(graph::result).toList();
    }

    static List<Action> legalActions(TeamMatchingGraph graph, List<Group> groups, java.util.Set<Integer> shown) {
        var actions = new ArrayList<Action>();
        for (int index = 0; index < WAIT_TICKS.length; index++) actions.add(new Action(WAIT, -1, -1, index));
        if (groups.size() < GROUPS) {
            var singletonSeeds = new java.util.HashSet<Integer>();
            groups.stream().filter(group -> group.members.size() == 1)
                    .forEach(group -> singletonSeeds.add(group.members.get(0)));
            for (int entity = 0; entity < graph.entityCount(); entity++) {
                if (!singletonSeeds.contains(entity)) {
                    actions.add(new Action(CREATE, -1, -1, entity));
                }
            }
        }
        for (int groupIndex = 0; groupIndex < groups.size(); groupIndex++) {
            var group = groups.get(groupIndex);
            long postCount = group.members.stream().filter(entity -> entity != 0).count();
            for (int entity = 0; entity < graph.entityCount(); entity++) {
                if (group.members.contains(entity)) {
                    if (group.members.size() > 1) actions.add(new Action(EDIT, groupIndex, 1, entity));
                } else if ((entity == 0 || postCount < 3) && acceptsOwner(graph, group, entity)) {
                    actions.add(new Action(EDIT, groupIndex, 0, entity));
                }
            }
            if (!group.shown && group.members.contains(0)
                    && group.members.stream().anyMatch(entity -> entity > 0 && !shown.contains(entity))) {
                actions.add(new Action(SHOW, groupIndex, -1, 0));
            }
        }
        return actions;
    }

    private static boolean acceptsOwner(TeamMatchingGraph graph, Group group, int entity) {
        long owner = graph.owner(entity);
        return group.members.stream().noneMatch(member -> graph.owner(member) == owner);
    }

    private static Action decode(TeamOnnxModel.Output output, List<Action> actions, SplittableRandom random) {
        int kind = pick(output.action(), actions, Action::type, random);
        var branch = actions.stream().filter(action -> action.type() == kind).toList();
        if (kind == WAIT || kind == CREATE) {
            int entity = pick(kind == WAIT ? output.waitDuration() : output.entity(), branch, Action::entity, random);
            return branch.stream().filter(action -> action.entity() == entity).findFirst().orElseThrow();
        }
        int group = pick(output.group(), branch, Action::group, random);
        var grouped = branch.stream().filter(action -> action.group() == group).toList();
        if (kind == SHOW) {
            int user = pick(output.show()[group], grouped, Action::entity, random);
            return grouped.stream().filter(action -> action.entity() == user).findFirst().orElseThrow();
        }
        int operation = pick(output.operation()[group], grouped, Action::operation, random);
        var edits = grouped.stream().filter(action -> action.operation() == operation).toList();
        int entity = pick(output.edit()[group][operation], edits, Action::entity, random);
        return edits.stream().filter(action -> action.entity() == entity).findFirst().orElseThrow();
    }

    private static int pick(float[] logits, List<Action> actions, ToIntFunction<Action> index, SplittableRandom random) {
        var top = actions.stream().mapToInt(index).distinct().boxed()
                .filter(value -> Float.isFinite(logits[value]))
                .sorted(Comparator.comparingDouble((Integer value) -> logits[value]).reversed())
                .limit(TOP_K).toList();
        if (top.isEmpty()) throw new IllegalStateException("No finite legal matching action");
        if (top.size() == 1) return top.get(0);
        double second = Math.exp((logits[top.get(1)] - logits[top.get(0)]) / TEMPERATURE);
        return random.nextDouble(1 + second) < 1 ? top.get(0) : top.get(1);
    }

    private record CacheKey(long schoolId, long userId, String event, String category, List<String> tags,
            Integer hours, long timeBucket, List<RecruitmentSlot> slots) {}
}
