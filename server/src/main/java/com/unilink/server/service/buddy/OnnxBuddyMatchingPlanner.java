package com.unilink.server.service.buddy;

import ai.onnxruntime.OrtException;
import com.unilink.server.service.buddy.BuddyMatchingPolicy.CandidateProposal;
import com.unilink.server.service.buddy.BuddyMatchingPolicy.MatchingEntity;
import com.unilink.server.service.buddy.BuddyMatchingPolicy.TimeWindow;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;

/** Replays the trained factorized PPO state machine around the native ONNX model. */
final class OnnxBuddyMatchingPlanner {
    private static final int ROLLOUTS = 2;
    private static final int MAXIMUM_ACTIONS = 48;
    private static final int MAXIMUM_POSTS = 3;
    private static final double TEMPERATURE = 0.8;
    private static final int TOP_K = 2;
    private static final int[] WAIT_MINUTES = {5, 30, 120};
    private static final String[] NODE_TYPES = {"user", "intent", "post", "activity", "keyword"};
    private static final String[] EDGE_NAMES = {
            "edge_user___publishes___intent", "edge_intent___owned_by___user",
            "edge_user___publishes___post", "edge_post___owned_by___user",
            "edge_activity___describes___intent", "edge_intent___in_activity___activity",
            "edge_activity___describes___post", "edge_post___in_activity___activity",
            "edge_keyword___describes___intent", "edge_intent___has_keyword___keyword",
            "edge_keyword___describes___post", "edge_post___has_keyword___keyword"};
    private static final Map<String, Integer> NODE_CAPACITY = Map.of(
            "user", 33, "intent", 33, "post", 33, "activity", 33, "keyword", 161);

    private final OnnxMatchingModel model;

    OnnxBuddyMatchingPlanner(OnnxMatchingModel model) {
        this.model = model;
    }

    List<CandidateProposal> plan(
            Long schoolId, List<MatchingEntity> input, int requestedLimit,
            LocalDateTime now, long requestSeed) throws OrtException {
        int limit = Math.max(1, Math.min(40, requestedLimit));
        List<MatchingEntity> eligible = input.stream()
                .filter(entity -> entity.deadline() != null && entity.deadline().isAfter(now))
                .filter(entity -> entity.timeWindows() != null && !entity.timeWindows().isEmpty())
                .toList();
        if (eligible.size() < 2) return List.of();

        Map<String, CandidateProposal> collected = new LinkedHashMap<>();
        for (int rollout = 0; rollout < ROLLOUTS && collected.size() < limit; rollout++) {
            State state = State.from(schoolId, eligible, now);
            SplittableRandom random = new SplittableRandom(requestSeed + rollout * 7919L);
            Set<String> shownGroups = new HashSet<>();
            for (int step = 0; step < MAXIMUM_ACTIONS; step++) {
                Observation observation = observe(state);
                OnnxMatchingModel.Output output = model.infer(observation.inputs());
                Action action = sample(output, observation.actions(), random);
                if (action.type() == 0) break;
                apply(state, action, shownGroups);
            }
            collect(state, shownGroups, collected, limit);
        }
        return collected.values().stream()
                .sorted(Comparator.comparingDouble(CandidateProposal::score).reversed())
                .limit(limit)
                .toList();
    }

    private Observation observe(State state) {
        EntityState focus = focus(state);
        List<EntityState> entities = candidateEntities(state, focus);
        List<GroupState> groups = candidateGroups(state);
        List<UserState> users = candidateUsers(state, groups, entities);
        List<Action> actions = actions(state, entities, groups, users);
        return new Observation(buildInputs(state, focus, entities, groups, users, actions), actions);
    }

    private EntityState focus(State state) {
        EntityState result = null;
        int longestWait = Integer.MIN_VALUE;
        for (EntityState entity : state.entities()) {
            int waited = -state.users().get(entity.ownerId()).arrivalStep();
            if (result == null || waited > longestWait) {
                result = entity;
                longestWait = waited;
            }
        }
        return result;
    }

    private List<EntityState> candidateEntities(State state, EntityState focus) {
        return state.entities().stream()
                .sorted(Comparator
                        .comparing((EntityState entity) -> !entity.key().equals(focus.key()))
                        .thenComparing(Comparator.comparingDouble(
                                (EntityState entity) -> compatibility(focus, entity)).reversed())
                        .thenComparing(EntityState::key))
                .limit(OnnxMatchingModel.MAXIMUM_ENTITIES)
                .toList();
    }

    private List<GroupState> candidateGroups(State state) {
        return state.groups().stream()
                .filter(group -> !group.entityKeys().isEmpty())
                .sorted(Comparator
                        .comparingInt((GroupState group) -> groupOwners(state, group).size()).reversed()
                        .thenComparingInt(group -> group.shownUsers().size())
                        .thenComparing(GroupState::id))
                .limit(OnnxMatchingModel.MAXIMUM_GROUPS)
                .toList();
    }

    private List<UserState> candidateUsers(
            State state, List<GroupState> groups, List<EntityState> entities) {
        LinkedHashSet<String> ids = new LinkedHashSet<>();
        for (GroupState group : groups) {
            groupOwners(state, group).stream().sorted().forEach(ids::add);
        }
        Set<String> candidateOwners = entities.stream()
                .map(EntityState::ownerId).collect(java.util.stream.Collectors.toSet());
        state.users().values().stream()
                .filter(user -> candidateOwners.contains(user.id()))
                .sorted(Comparator.comparingInt(UserState::arrivalStep).thenComparing(UserState::id))
                .map(UserState::id)
                .forEach(ids::add);
        return ids.stream().limit(OnnxMatchingModel.MAXIMUM_USERS).map(state.users()::get).toList();
    }

    private List<Action> actions(
            State state, List<EntityState> entities, List<GroupState> groups, List<UserState> users) {
        List<Action> result = new ArrayList<>();
        for (int wait = 0; wait < WAIT_MINUTES.length; wait++) result.add(Action.waitAction(wait));
        for (int entity = 0; entity < entities.size(); entity++) {
            String key = entities.get(entity).key();
            boolean duplicate = state.groups().stream()
                    .anyMatch(group -> group.entityKeys().equals(List.of(key)));
            if (!duplicate) result.add(Action.create(entity, key));
        }
        for (int group = 0; group < groups.size(); group++) {
            GroupState groupState = groups.get(group);
            for (int entity = 0; entity < entities.size(); entity++) {
                EntityState entityState = entities.get(entity);
                if (canAdd(state, groupState, entityState)) {
                    result.add(Action.edit(group, 0, entity, groupState.id(), entityState.key()));
                }
                if (groupState.entityKeys().size() > 1
                        && groupState.entityKeys().contains(entityState.key())) {
                    result.add(Action.edit(group, 1, entity, groupState.id(), entityState.key()));
                }
            }
            if (groupOwners(state, groupState).size() < 2) continue;
            for (int user = 0; user < users.size(); user++) {
                String userId = users.get(user).id();
                if (groupOwners(state, groupState).contains(userId)
                        && !groupState.shownUsers().contains(userId)) {
                    result.add(Action.show(group, user, groupState.id(), userId));
                }
            }
        }
        return result;
    }

    private void apply(State state, Action action, Set<String> shownGroups) {
        if (action.type() == 1) {
            state.groups().add(new GroupState(
                    "cg-" + state.nextGroupId(),
                    new ArrayList<>(List.of(action.entityKey())), 1, new HashSet<>()));
            state.incrementNextGroupId();
        } else if (action.type() == 2) {
            GroupState group = state.group(action.groupId());
            if (action.operation() == 0) group.entityKeys().add(action.entityKey());
            else group.entityKeys().remove(action.entityKey());
            group.incrementVersion();
        } else if (action.type() == 3) {
            GroupState group = state.group(action.groupId());
            group.shownUsers().add(action.userId());
            group.incrementVersion();
            shownGroups.add(group.id());
        }
    }

    private Action sample(
            OnnxMatchingModel.Output output, List<Action> actions, SplittableRandom random) {
        boolean[] typeMask = new boolean[4];
        boolean[] waitMask = new boolean[3];
        boolean[] createMask = new boolean[OnnxMatchingModel.MAXIMUM_ENTITIES];
        boolean[] editGroupMask = new boolean[OnnxMatchingModel.MAXIMUM_GROUPS];
        boolean[][] editOperationMask = new boolean[OnnxMatchingModel.MAXIMUM_GROUPS][2];
        boolean[][][] editEntityMask = new boolean[OnnxMatchingModel.MAXIMUM_GROUPS][2]
                [OnnxMatchingModel.MAXIMUM_ENTITIES];
        boolean[] showGroupMask = new boolean[OnnxMatchingModel.MAXIMUM_GROUPS];
        boolean[][] showUserMask = new boolean[OnnxMatchingModel.MAXIMUM_GROUPS]
                [OnnxMatchingModel.MAXIMUM_USERS];
        Map<ActionParameters, Action> byParameters = new HashMap<>();
        for (Action action : actions) {
            typeMask[action.type()] = true;
            if (action.type() == 0) waitMask[action.waitIndex()] = true;
            else if (action.type() == 1) createMask[action.entity()] = true;
            else if (action.type() == 2) {
                editGroupMask[action.group()] = true;
                editOperationMask[action.group()][action.operation()] = true;
                editEntityMask[action.group()][action.operation()][action.entity()] = true;
            } else {
                showGroupMask[action.group()] = true;
                showUserMask[action.group()][action.user()] = true;
            }
            byParameters.put(action.parameters(), action);
        }
        int type = sample(output.actionType()[0], typeMask, random);
        ActionParameters parameters;
        if (type == 0) {
            parameters = new ActionParameters(type, sample(output.waitDuration()[0], waitMask, random),
                    -1, -1, -1, -1);
        } else if (type == 1) {
            parameters = new ActionParameters(type, -1, -1, -1,
                    sample(output.entityPointer()[0], createMask, random), -1);
        } else if (type == 2) {
            int group = sample(output.groupPointer()[0], editGroupMask, random);
            int operation = sample(output.groupOperation()[0][group], editOperationMask[group], random);
            int entity = sample(output.editEntity()[0][group][operation],
                    editEntityMask[group][operation], random);
            parameters = new ActionParameters(type, -1, group, operation, entity, -1);
        } else {
            int group = sample(output.groupPointer()[0], showGroupMask, random);
            int user = sample(output.showUser()[0][group], showUserMask[group], random);
            parameters = new ActionParameters(type, -1, group, -1, -1, user);
        }
        Action selected = byParameters.get(parameters);
        if (selected == null) throw new IllegalStateException("sampled action is absent from the valid action set");
        return selected;
    }

    private int sample(float[] logits, boolean[] mask, SplittableRandom random) {
        List<Integer> valid = new ArrayList<>();
        for (int index = 0; index < mask.length; index++) if (mask[index]) valid.add(index);
        if (valid.isEmpty()) throw new IllegalStateException("factorized action branch has no valid option");
        valid.sort(Comparator.comparingDouble((Integer index) -> logits[index]).reversed());
        if (valid.size() > TOP_K) valid = new ArrayList<>(valid.subList(0, TOP_K));
        double maximum = valid.stream().mapToDouble(index -> logits[index] / TEMPERATURE).max().orElse(0);
        double[] weights = new double[valid.size()];
        double total = 0;
        for (int index = 0; index < valid.size(); index++) {
            double scaled = logits[valid.get(index)] / TEMPERATURE;
            weights[index] = Double.isFinite(scaled) ? Math.exp(scaled - maximum) : 0;
            total += weights[index];
        }
        if (!Double.isFinite(total) || total <= 0) return valid.get(0);
        double draw = random.nextDouble(total);
        for (int index = 0; index < weights.length; index++) {
            draw -= weights[index];
            if (draw <= 0) return valid.get(index);
        }
        return valid.get(valid.size() - 1);
    }

    private Map<String, Object> buildInputs(
            State state, EntityState focus, List<EntityState> entities,
            List<GroupState> groups, List<UserState> users, List<Action> actions) {
        Graph graph = graph(state, focus, entities, groups, users);
        Map<String, Object> input = new LinkedHashMap<>();
        for (String nodeType : NODE_TYPES) input.put("node_" + nodeType, graph.nodes().get(nodeType));
        for (String edgeName : EDGE_NAMES) input.put(edgeName, graph.edges().get(edgeName).values());

        long[][] candidateTypes = filledLongs(1, OnnxMatchingModel.MAXIMUM_ENTITIES, -1);
        long[][] candidateIndexes = new long[1][OnnxMatchingModel.MAXIMUM_ENTITIES];
        float[][][] pairFeatures = new float[1][OnnxMatchingModel.MAXIMUM_ENTITIES][6];
        for (int index = 0; index < entities.size(); index++) {
            EntityState entity = entities.get(index);
            NodeReference reference = graph.entityIndexes().get(entity.key());
            candidateTypes[0][index] = reference.type();
            candidateIndexes[0][index] = reference.index();
            pairFeatures[0][index] = pairFeatures(focus, entity);
        }
        long[][] candidateUsers = new long[1][OnnxMatchingModel.MAXIMUM_USERS];
        for (int index = 0; index < users.size(); index++) {
            candidateUsers[0][index] = graph.userIndexes().get(users.get(index).id());
        }
        NodeReference focusReference = graph.entityIndexes().get(focus.key());

        long[][][] groupTypes = filledLongs(
                1, OnnxMatchingModel.MAXIMUM_GROUPS, OnnxMatchingModel.MAXIMUM_GROUP_ENTITIES, -1);
        long[][][] groupIndexes = new long[1][OnnxMatchingModel.MAXIMUM_GROUPS]
                [OnnxMatchingModel.MAXIMUM_GROUP_ENTITIES];
        boolean[][][] groupPadding = filledBooleans(
                1, OnnxMatchingModel.MAXIMUM_GROUPS, OnnxMatchingModel.MAXIMUM_GROUP_ENTITIES, true);
        float[][][] groupScalars = new float[1][OnnxMatchingModel.MAXIMUM_GROUPS][8];
        for (int groupIndex = 0; groupIndex < groups.size(); groupIndex++) {
            GroupState group = groups.get(groupIndex);
            int count = Math.min(group.entityKeys().size(), OnnxMatchingModel.MAXIMUM_GROUP_ENTITIES);
            for (int member = 0; member < count; member++) {
                NodeReference reference = graph.entityIndexes().get(group.entityKeys().get(member));
                groupTypes[0][groupIndex][member] = reference.type();
                groupIndexes[0][groupIndex][member] = reference.index();
                groupPadding[0][groupIndex][member] = false;
            }
            groupScalars[0][groupIndex] = groupScalars(state, group, focus);
        }

        boolean[][] actionMask = new boolean[1][4];
        for (Action action : actions) actionMask[0][action.type()] = true;
        boolean[][] groupMask = pointerMask(groups.size(), OnnxMatchingModel.MAXIMUM_GROUPS);
        boolean[][] entityMask = pointerMask(entities.size(), OnnxMatchingModel.MAXIMUM_ENTITIES);
        boolean[][] userMask = pointerMask(users.size(), OnnxMatchingModel.MAXIMUM_USERS);
        float[][] policyScalars = new float[1][24];
        policyScalars[0][0] = Math.min(1f, state.users().size() / 160f);
        policyScalars[0][1] = Math.min(1f, entities.size() / 32f);
        policyScalars[0][2] = Math.min(1f, groups.size() / 10f);
        policyScalars[0][4] = 0.6f;
        policyScalars[0][7] = 1f;

        input.put("candidate_entity_types", candidateTypes);
        input.put("candidate_entity_indices", candidateIndexes);
        input.put("candidate_user_indices", candidateUsers);
        input.put("focus_entity_type", new long[] {focusReference.type()});
        input.put("focus_entity_index", new long[] {focusReference.index()});
        input.put("group_entity_types", groupTypes);
        input.put("group_entity_indices", groupIndexes);
        input.put("group_entity_padding", groupPadding);
        input.put("group_scalar_features", groupScalars);
        input.put("pair_features", pairFeatures);
        input.put("policy_scalar_features", policyScalars);
        input.put("action_mask", actionMask);
        input.put("wait_mask", filledBooleans(1, 3, true));
        input.put("operation_mask", filledBooleans(1, 2, true));
        input.put("group_mask", groupMask);
        input.put("entity_mask", entityMask);
        input.put("user_mask", userMask);
        return input;
    }

    private Graph graph(
            State state, EntityState focus, List<EntityState> candidates,
            List<GroupState> groups, List<UserState> candidateUsers) {
        LinkedHashSet<String> entityKeys = new LinkedHashSet<>();
        candidates.forEach(entity -> entityKeys.add(entity.key()));
        entityKeys.add(focus.key());
        groups.forEach(group -> entityKeys.addAll(group.entityKeys()));
        LinkedHashSet<String> userIds = new LinkedHashSet<>();
        candidateUsers.forEach(user -> userIds.add(user.id()));
        entityKeys.forEach(key -> userIds.add(state.byKey().get(key).ownerId()));

        Map<String, float[][]> nodes = new LinkedHashMap<>();
        for (String nodeType : NODE_TYPES) {
            nodes.put(nodeType, new float[NODE_CAPACITY.get(nodeType)][OnnxMatchingModel.EMBEDDING_DIMENSION]);
        }
        Map<String, Integer> userIndexes = new LinkedHashMap<>();
        int userIndex = 1;
        for (String userId : userIds) {
            userIndexes.put(userId, userIndex);
            nodes.get("user")[userIndex] = userEmbedding(state, state.users().get(userId));
            userIndex++;
        }
        Map<String, EdgeMatrix> edges = new LinkedHashMap<>();
        for (int index = 0; index < EDGE_NAMES.length; index++) {
            edges.put(EDGE_NAMES[index], new EdgeMatrix(index < 8 ? 32 : 160));
        }
        Map<String, Integer> activities = new LinkedHashMap<>();
        Map<String, Integer> keywords = new LinkedHashMap<>();
        Map<String, NodeReference> entityIndexes = new LinkedHashMap<>();
        int intentIndex = 1;
        int postIndex = 1;
        for (String key : entityKeys) {
            EntityState entity = state.byKey().get(key);
            boolean post = "POST".equals(entity.entityType());
            String nodeType = post ? "post" : "intent";
            int entityIndex = post ? postIndex++ : intentIndex++;
            entityIndexes.put(key, new NodeReference(post ? 1 : 0, entityIndex));
            nodes.get(nodeType)[entityIndex] = entityEmbedding(entity);
            int owner = userIndexes.get(entity.ownerId());
            edges.get("edge_user___publishes___" + nodeType).add(owner, entityIndex);
            edges.get("edge_" + nodeType + "___owned_by___user").add(entityIndex, owner);

            Integer activityIndex = activities.get(entity.activityProject());
            if (activityIndex == null) {
                activityIndex = activities.size() + 1;
                activities.put(entity.activityProject(), activityIndex);
                float[] vector = nodes.get("activity")[activityIndex];
                vector[stableBucket("category:" + entity.activityCategory(), 16)] = 1f;
                vector[16 + stableBucket("project:" + entity.activityProject(), 32)] = 1f;
            }
            edges.get("edge_activity___describes___" + nodeType).add(activityIndex, entityIndex);
            edges.get("edge_" + nodeType + "___in_activity___activity").add(entityIndex, activityIndex);
            for (String keyword : entity.keywords()) {
                Integer keywordIndex = keywords.get(keyword);
                if (keywordIndex == null) {
                    keywordIndex = keywords.size() + 1;
                    keywords.put(keyword, keywordIndex);
                    nodes.get("keyword")[keywordIndex][48 + stableBucket("keyword:" + keyword, 32)] = 1f;
                }
                edges.get("edge_keyword___describes___" + nodeType).add(keywordIndex, entityIndex);
                edges.get("edge_" + nodeType + "___has_keyword___keyword").add(entityIndex, keywordIndex);
            }
        }
        return new Graph(nodes, edges, userIndexes, entityIndexes);
    }

    private float[] entityEmbedding(EntityState entity) {
        float[] vector = new float[OnnxMatchingModel.EMBEDDING_DIMENSION];
        vector[stableBucket("category:" + entity.activityCategory(), 16)] = 1f;
        vector[16 + stableBucket("project:" + entity.activityProject(), 32)] = 1f;
        for (String keyword : entity.keywords()) {
            vector[48 + stableBucket("keyword:" + keyword, 32)] += 1f / entity.keywords().size();
        }
        vector[80] = "POST".equals(entity.entityType()) ? 1f : 0f;
        vector[81] = entity.organizerWillingness() ? 1f : 0f;
        vector[82] = entity.minimumPeople() / 10f;
        vector[83] = entity.maximumPeople() / 10f;
        vector[85] = clamp(entity.deadlineStep() / 144f);
        vector[86] = clamp(entity.windowStartStep() / 288f);
        vector[87] = 1f;
        return vector;
    }

    private float[] userEmbedding(State state, UserState user) {
        float[] vector = new float[OnnxMatchingModel.EMBEDDING_DIMENSION];
        for (String project : user.preferredProjects()) {
            vector[16 + stableBucket("project:" + project, 32)] += 1f / user.preferredProjects().size();
        }
        vector[80] = clamp(-user.arrivalStep() / 180f);
        vector[82] = 1f;
        long memberships = state.groups().stream()
                .filter(group -> groupOwners(state, group).contains(user.id()))
                .count();
        vector[84] = clamp(memberships / 10f);
        return vector;
    }

    private float[] pairFeatures(EntityState focus, EntityState candidate) {
        return new float[] {
                focus.activityProject().equals(candidate.activityProject()) ? 1f : 0f,
                focus.activityCategory().equals(candidate.activityCategory()) ? 1f : 0f,
                (float) timeScore(focus, candidate),
                (float) keywordScore(focus, candidate),
                Math.min(focus.maximumPeople(), candidate.maximumPeople()) / 10f,
                focus.organizerWillingness() || candidate.organizerWillingness() ? 1f : 0f};
    }

    private float[] groupScalars(State state, GroupState group, EntityState focus) {
        List<EntityState> members = group.entityKeys().stream().map(state.byKey()::get).toList();
        double compatibility = members.stream().mapToDouble(member -> compatibility(focus, member)).average().orElse(0);
        int owners = groupOwners(state, group).size();
        int capacity = members.stream().mapToInt(EntityState::maximumPeople).min().orElse(1);
        int oldestArrival = members.stream().map(EntityState::ownerId).map(state.users()::get)
                .mapToInt(UserState::arrivalStep).min().orElse(0);
        return new float[] {
                members.size() / 10f,
                (float) members.stream().filter(member -> "POST".equals(member.entityType())).count() / 3f,
                owners / 10f,
                clamp(group.version() / 20f),
                clamp(group.shownUsers().size() / 10f),
                (float) compatibility,
                clamp((float) owners / Math.max(1, capacity)),
                clamp(-oldestArrival / 144f)};
    }

    private boolean canAdd(State state, GroupState group, EntityState entity) {
        if (group.entityKeys().contains(entity.key())) return false;
        List<EntityState> members = group.entityKeys().stream().map(state.byKey()::get).toList();
        if (members.stream().anyMatch(member -> member.ownerId().equals(entity.ownerId()))) return false;
        // 与规则策略一致：同一候选组只收同一活动项目，避免把羽毛球、桌游等不同活动的人拼进一组。
        if (members.stream().anyMatch(member -> !member.activityProject().equals(entity.activityProject()))) return false;
        long posts = members.stream().filter(member -> "POST".equals(member.entityType())).count();
        if ("POST".equals(entity.entityType()) && posts >= MAXIMUM_POSTS) return false;
        int capacity = Math.min(entity.maximumPeople(),
                members.stream().mapToInt(EntityState::maximumPeople).min().orElse(Integer.MAX_VALUE));
        return groupOwners(state, group).size() + 1 <= capacity;
    }

    private Set<String> groupOwners(State state, GroupState group) {
        Set<String> result = new HashSet<>();
        for (String key : group.entityKeys()) result.add(state.byKey().get(key).ownerId());
        return result;
    }

    private void collect(
            State state, Set<String> shownGroups, Map<String, CandidateProposal> collected, int limit) {
        for (GroupState group : state.groups().stream()
                .sorted(Comparator.comparing((GroupState item) -> !shownGroups.contains(item.id()))
                        .thenComparing(GroupState::id)).toList()) {
            if (!shownGroups.contains(group.id()) || group.entityKeys().size() < 2
                    || groupOwners(state, group).size() < 2) continue;
            List<EntityState> members = group.entityKeys().stream().map(state.byKey()::get).toList();
            String signature = members.stream().map(EntityState::key).sorted()
                    .reduce((left, right) -> left + "|" + right).orElseThrow();
            if (collected.containsKey(signature)) continue;
            double score = pairAverage(members, this::compatibility);
            double timeScore = pairAverage(members, this::timeScore);
            int start = members.stream().mapToInt(EntityState::windowStartStep).max().orElse(0);
            int end = members.stream().mapToInt(EntityState::windowEndStep).min().orElse(start + 1);
            if (end <= start) end = members.stream().mapToInt(EntityState::windowEndStep).max().orElse(start + 1);
            if (end <= start) end = start + 1;
            LocalDateTime expires = members.stream().map(EntityState::deadline)
                    .min(LocalDateTime::compareTo).orElseThrow();
            collected.put(signature, new CandidateProposal(
                    members.stream().map(EntityState::source).toList(),
                    state.now().plusMinutes(5L * start), state.now().plusMinutes(5L * end),
                    clamp(score), clamp(timeScore), expires, model.policyName()));
            if (collected.size() >= limit) return;
        }
    }

    private double pairAverage(List<EntityState> members, PairMetric metric) {
        double total = 0;
        int count = 0;
        for (int left = 0; left < members.size(); left++) {
            for (int right = left + 1; right < members.size(); right++) {
                total += metric.value(members.get(left), members.get(right));
                count++;
            }
        }
        return count == 0 ? 0 : total / count;
    }

    private double compatibility(EntityState left, EntityState right) {
        double project = left.activityProject().equals(right.activityProject()) ? 1.0
                : left.activityCategory().equals(right.activityCategory()) ? 0.45 : 0.0;
        return clamp(0.5 * project + 0.32 * timeScore(left, right) + 0.18 * keywordScore(left, right));
    }

    private double timeScore(EntityState left, EntityState right) {
        int overlap = Math.max(0, Math.min(left.windowEndStep(), right.windowEndStep())
                - Math.max(left.windowStartStep(), right.windowStartStep()));
        if (overlap > 0) return 0.65 + 0.35 * (1.0 - Math.exp(-overlap / 18.0));
        int gap = left.windowEndStep() <= right.windowStartStep()
                ? right.windowStartStep() - left.windowEndStep()
                : left.windowStartStep() - right.windowEndStep();
        return 0.65 * Math.exp(-(gap * 5.0) / 120.0);
    }

    private double keywordScore(EntityState left, EntityState right) {
        Set<String> union = new HashSet<>(left.keywords());
        union.addAll(right.keywords());
        if (union.isEmpty()) return 0;
        Set<String> intersection = new HashSet<>(left.keywords());
        intersection.retainAll(right.keywords());
        return (double) intersection.size() / union.size();
    }

    private static int stableBucket(String value, int buckets) {
        byte[] digest;
        try {
            digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException("SHA-256 is unavailable", error);
        }
        long prefix = ((long) digest[0] & 0xff) << 24
                | ((long) digest[1] & 0xff) << 16
                | ((long) digest[2] & 0xff) << 8
                | ((long) digest[3] & 0xff);
        return (int) (prefix % buckets);
    }

    private static float clamp(float value) {
        return Math.max(0f, Math.min(1f, value));
    }

    private static double clamp(double value) {
        return Math.max(0.0, Math.min(1.0, value));
    }

    private static boolean[][] pointerMask(int size, int maximum) {
        boolean[][] result = new boolean[1][maximum];
        for (int index = 0; index < size; index++) result[0][index] = true;
        if (size == 0) result[0][0] = true;
        return result;
    }

    private static boolean[][] filledBooleans(int first, int second, boolean value) {
        boolean[][] result = new boolean[first][second];
        for (boolean[] row : result) Arrays.fill(row, value);
        return result;
    }

    private static boolean[][][] filledBooleans(int first, int second, int third, boolean value) {
        boolean[][][] result = new boolean[first][second][third];
        for (boolean[][] matrix : result) for (boolean[] row : matrix) Arrays.fill(row, value);
        return result;
    }

    private static long[][] filledLongs(int first, int second, long value) {
        long[][] result = new long[first][second];
        for (long[] row : result) Arrays.fill(row, value);
        return result;
    }

    private static long[][][] filledLongs(int first, int second, int third, long value) {
        long[][][] result = new long[first][second][third];
        for (long[][] matrix : result) for (long[] row : matrix) Arrays.fill(row, value);
        return result;
    }

    private record Observation(Map<String, Object> inputs, List<Action> actions) { }
    private record NodeReference(int type, int index) { }
    private record Graph(
            Map<String, float[][]> nodes, Map<String, EdgeMatrix> edges,
            Map<String, Integer> userIndexes, Map<String, NodeReference> entityIndexes) { }
    private record ActionParameters(
            int type, int waitIndex, int group, int operation, int entity, int user) { }

    private record Action(
            int type, int waitIndex, int group, int operation, int entity, int user,
            String groupId, String entityKey, String userId) {
        static Action waitAction(int wait) { return new Action(0, wait, -1, -1, -1, -1, null, null, null); }
        static Action create(int entity, String key) { return new Action(1, -1, -1, -1, entity, -1, null, key, null); }
        static Action edit(int group, int operation, int entity, String groupId, String key) {
            return new Action(2, -1, group, operation, entity, -1, groupId, key, null);
        }
        static Action show(int group, int user, String groupId, String userId) {
            return new Action(3, -1, group, -1, -1, user, groupId, null, userId);
        }
        ActionParameters parameters() {
            return new ActionParameters(type, waitIndex, group, operation, entity, user);
        }
    }

    private static final class EdgeMatrix {
        private final long[][] values;
        private int size;

        private EdgeMatrix(int capacity) {
            values = new long[2][capacity];
        }

        private void add(int source, int target) {
            if (size >= values[0].length) throw new IllegalStateException("ONNX edge capacity exceeded");
            values[0][size] = source;
            values[1][size] = target;
            size++;
        }

        private long[][] values() { return values; }
    }

    private static final class GroupState {
        private final String id;
        private final List<String> entityKeys;
        private int version;
        private final Set<String> shownUsers;

        private GroupState(String id, List<String> entityKeys, int version, Set<String> shownUsers) {
            this.id = id;
            this.entityKeys = entityKeys;
            this.version = version;
            this.shownUsers = shownUsers;
        }

        private String id() { return id; }
        private List<String> entityKeys() { return entityKeys; }
        private int version() { return version; }
        private Set<String> shownUsers() { return shownUsers; }
        private void incrementVersion() { version++; }
    }

    private static final class State {
        private final Long schoolId;
        private final LocalDateTime now;
        private final List<EntityState> entities;
        private final Map<String, EntityState> byKey;
        private final Map<String, UserState> users;
        private final List<GroupState> groups = new ArrayList<>();
        private int nextGroupId = 1;

        private State(Long schoolId, LocalDateTime now, List<EntityState> entities,
                Map<String, EntityState> byKey, Map<String, UserState> users) {
            this.schoolId = schoolId;
            this.now = now;
            this.entities = entities;
            this.byKey = byKey;
            this.users = users;
        }

        private static State from(Long schoolId, List<MatchingEntity> source, LocalDateTime now) {
            Map<Long, List<MatchingEntity>> byOwner = new LinkedHashMap<>();
            for (MatchingEntity entity : source) byOwner.computeIfAbsent(entity.ownerId(), ignored -> new ArrayList<>()).add(entity);
            Map<String, UserState> users = new LinkedHashMap<>();
            for (Map.Entry<Long, List<MatchingEntity>> entry : byOwner.entrySet()) {
                LocalDateTime created = entry.getValue().stream().map(MatchingEntity::createdAt)
                        .filter(java.util.Objects::nonNull).min(LocalDateTime::compareTo).orElse(now);
                int waited = Math.max(0, (int) ChronoUnit.MINUTES.between(created, now) / 5);
                List<String> projects = entry.getValue().stream().map(MatchingEntity::activityProject).distinct().toList();
                users.put(entry.getKey().toString(), new UserState(entry.getKey().toString(), projects, -waited));
            }
            List<EntityState> entities = new ArrayList<>();
            Map<String, EntityState> byKey = new LinkedHashMap<>();
            for (MatchingEntity entity : source) {
                TimeWindow window = representativeWindow(entity, source);
                String key = entity.entityType().toUpperCase() + ":" + entity.entityId();
                List<String> keywords = entity.keywords() == null ? List.of() : entity.keywords().stream()
                        .filter(value -> value != null && !value.isBlank()).map(String::trim).limit(5).toList();
                EntityState state = new EntityState(
                        entity, key, entity.entityType().toUpperCase(), entity.ownerId().toString(),
                        entity.activityCategory(), entity.activityProject(), keywords,
                        floorSteps(now, window.start()), Math.max(1, ceilSteps(now, window.end())),
                        Math.max(1, ceilSteps(now, entity.deadline())),
                        entity.minimumPeople(), entity.maximumPeople(), entity.deadline(),
                        entity.organizerWillingness());
                if (byKey.put(key, state) != null) throw new IllegalArgumentException("duplicate matching entity " + key);
                entities.add(state);
            }
            return new State(schoolId, now, entities, byKey, users);
        }

        private GroupState group(String id) {
            return groups.stream().filter(group -> group.id().equals(id)).findFirst().orElseThrow();
        }

        private Long schoolId() { return schoolId; }
        private LocalDateTime now() { return now; }
        private List<EntityState> entities() { return entities; }
        private Map<String, EntityState> byKey() { return byKey; }
        private Map<String, UserState> users() { return users; }
        private List<GroupState> groups() { return groups; }
        private int nextGroupId() { return nextGroupId; }
        private void incrementNextGroupId() { nextGroupId++; }
    }

    private record UserState(String id, List<String> preferredProjects, int arrivalStep) { }
    private record EntityState(
            MatchingEntity source, String key, String entityType, String ownerId,
            String activityCategory, String activityProject, List<String> keywords,
            int windowStartStep, int windowEndStep, int deadlineStep,
            int minimumPeople, int maximumPeople, LocalDateTime deadline,
            boolean organizerWillingness) { }

    private interface PairMetric { double value(EntityState left, EntityState right); }

    private static TimeWindow representativeWindow(MatchingEntity entity, List<MatchingEntity> all) {
        List<MatchingEntity> peers = all.stream()
                .filter(item -> !item.ownerId().equals(entity.ownerId()))
                .filter(item -> item.activityCategory().equals(entity.activityCategory()))
                .toList();
        if (peers.isEmpty()) return entity.timeWindows().get(0);
        TimeWindow best = null;
        double bestScore = Double.NEGATIVE_INFINITY;
        for (TimeWindow window : entity.timeWindows()) {
            double score = peers.stream().mapToDouble(peer -> peer.timeWindows().stream()
                    .mapToDouble(peerWindow -> windowScore(window, peerWindow)).max().orElse(0)).sum();
            if (best == null || score > bestScore) {
                best = window;
                bestScore = score;
            }
        }
        return best;
    }

    private static double windowScore(TimeWindow left, TimeWindow right) {
        long overlap = Duration.between(
                left.start().isAfter(right.start()) ? left.start() : right.start(),
                left.end().isBefore(right.end()) ? left.end() : right.end()).toMinutes();
        if (overlap > 0) return 0.65 + 0.35 * (1.0 - Math.exp(-overlap / 90.0));
        long gap = Math.min(Math.abs(Duration.between(left.end(), right.start()).toMinutes()),
                Math.abs(Duration.between(right.end(), left.start()).toMinutes()));
        return 0.65 * Math.exp(-gap / 120.0);
    }

    private static int floorSteps(LocalDateTime now, LocalDateTime value) {
        return (int) Math.floor(Duration.between(now, value).toSeconds() / 300.0);
    }

    private static int ceilSteps(LocalDateTime now, LocalDateTime value) {
        return (int) Math.ceil(Duration.between(now, value).toSeconds() / 300.0);
    }
}
