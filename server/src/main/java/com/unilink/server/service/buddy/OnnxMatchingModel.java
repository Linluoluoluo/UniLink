package com.unilink.server.service.buddy;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OnnxValue;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Owns the JVM-native ONNX Runtime session and its fixed deployment contract. */
final class OnnxMatchingModel implements AutoCloseable {
    static final int EMBEDDING_DIMENSION = 128;
    static final int MAXIMUM_ENTITIES = 32;
    static final int MAXIMUM_GROUPS = 10;
    static final int MAXIMUM_USERS = 24;
    static final int MAXIMUM_GROUP_ENTITIES = 10;
    static final String DEFAULT_LOCATION = "classpath:/models/unilink-matching.onnx";

    private static final Set<String> INPUT_NAMES = Set.of(
            "node_user", "node_intent", "node_post", "node_activity", "node_keyword",
            "edge_user___publishes___intent", "edge_intent___owned_by___user",
            "edge_user___publishes___post", "edge_post___owned_by___user",
            "edge_activity___describes___intent", "edge_intent___in_activity___activity",
            "edge_activity___describes___post", "edge_post___in_activity___activity",
            "edge_keyword___describes___intent", "edge_intent___has_keyword___keyword",
            "edge_keyword___describes___post", "edge_post___has_keyword___keyword",
            "candidate_entity_types", "candidate_entity_indices", "candidate_user_indices",
            "focus_entity_type", "focus_entity_index", "group_entity_types",
            "group_entity_indices", "group_entity_padding", "group_scalar_features",
            "pair_features", "policy_scalar_features", "action_mask", "wait_mask",
            "operation_mask", "group_mask", "entity_mask", "user_mask");
    private static final Set<String> REQUIRED_OUTPUTS = Set.of(
            "action_type_logits", "wait_duration_logits", "group_pointer_logits",
            "entity_pointer_logits", "group_operation_logits", "edit_entity_logits",
            "show_user_logits", "compatibility_logits");

    private final OrtEnvironment environment;
    private final OrtSession session;
    private final String sha256;
    private final String policyName;

    OnnxMatchingModel(String location) throws IOException, OrtException {
        byte[] model = readModel(location);
        sha256 = sha256(model);
        environment = OrtEnvironment.getEnvironment("unilink-matching");
        try (OrtSession.SessionOptions options = new OrtSession.SessionOptions()) {
            options.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT);
            session = environment.createSession(model, options);
        }
        if (!session.getInputNames().equals(INPUT_NAMES)) {
            close();
            throw new IOException("ONNX input contract mismatch: " + session.getInputNames());
        }
        if (!session.getOutputNames().containsAll(REQUIRED_OUTPUTS)) {
            close();
            throw new IOException("ONNX output contract mismatch: " + session.getOutputNames());
        }
        Map<String, String> metadata = session.getMetadata().getCustomMetadata();
        if (!"online_hgt_set_transformer_v1".equals(metadata.get("unilink.modelType"))) {
            close();
            throw new IOException("ONNX model type metadata is missing or incompatible");
        }
        Map<String, String> deploymentContract = Map.of(
                "unilink.embeddingDimension", "128",
                "unilink.maximumEntities", "32",
                "unilink.maximumGroups", "10",
                "unilink.maximumUsers", "24",
                "unilink.maximumGroupEntities", "10",
                "unilink.decodeTemperature", "0.8",
                "unilink.decodeTopK", "2",
                "unilink.rollouts", "2",
                "unilink.maximumActions", "48");
        if (!deploymentContract.entrySet().stream()
                .allMatch(entry -> entry.getValue().equals(metadata.get(entry.getKey())))) {
            close();
            throw new IOException("ONNX deployment metadata does not match the Java planner");
        }
        policyName = metadata.get("unilink.policyName");
        if (policyName == null || policyName.isBlank() || policyName.length() > 64) {
            close();
            throw new IOException("ONNX policy name metadata is missing or invalid");
        }
    }

    String sha256() {
        return sha256;
    }

    String runtimeVersion() {
        return environment.getVersion();
    }

    String policyName() {
        return policyName;
    }

    synchronized Output infer(Map<String, Object> values) throws OrtException {
        if (!values.keySet().equals(INPUT_NAMES)) {
            throw new IllegalArgumentException("ONNX input values do not match the deployment contract");
        }
        Map<String, OnnxTensor> tensors = new LinkedHashMap<>();
        try {
            for (Map.Entry<String, Object> entry : values.entrySet()) {
                tensors.put(entry.getKey(), OnnxTensor.createTensor(environment, entry.getValue()));
            }
            try (OrtSession.Result result = session.run(tensors)) {
                return new Output(
                        floats2(result, "action_type_logits"),
                        floats2(result, "wait_duration_logits"),
                        floats2(result, "group_pointer_logits"),
                        floats2(result, "entity_pointer_logits"),
                        floats3(result, "group_operation_logits"),
                        floats4(result, "edit_entity_logits"),
                        floats3(result, "show_user_logits"),
                        floats2(result, "compatibility_logits"));
            }
        } finally {
            List<OnnxTensor> created = new ArrayList<>(tensors.values());
            for (OnnxTensor tensor : created) tensor.close();
        }
    }

    @Override
    public void close() {
        try {
            session.close();
        } catch (OrtException ignored) {
            // There is no useful recovery during bean shutdown.
        }
    }

    private static float[][] floats2(OrtSession.Result result, String name) throws OrtException {
        return (float[][]) value(result, name).getValue();
    }

    private static float[][][] floats3(OrtSession.Result result, String name) throws OrtException {
        return (float[][][]) value(result, name).getValue();
    }

    private static float[][][][] floats4(OrtSession.Result result, String name) throws OrtException {
        return (float[][][][]) value(result, name).getValue();
    }

    private static OnnxValue value(OrtSession.Result result, String name) {
        return result.get(name).orElseThrow(() -> new IllegalStateException("missing ONNX output " + name));
    }

    private static byte[] readModel(String configuredLocation) throws IOException {
        String location = configuredLocation == null || configuredLocation.isBlank()
                ? DEFAULT_LOCATION : configuredLocation.trim();
        if (location.startsWith("classpath:")) {
            String resource = location.substring("classpath:".length());
            if (!resource.startsWith("/")) resource = "/" + resource;
            try (InputStream input = OnnxMatchingModel.class.getResourceAsStream(resource)) {
                if (input == null) throw new IOException("ONNX classpath resource not found: " + resource);
                return input.readAllBytes();
            }
        }
        return Files.readAllBytes(Path.of(location));
    }

    private static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException("SHA-256 is unavailable", error);
        }
    }

    record Output(
            float[][] actionType, float[][] waitDuration, float[][] groupPointer,
            float[][] entityPointer, float[][][] groupOperation,
            float[][][][] editEntity, float[][][] showUser, float[][] compatibility) { }
}
