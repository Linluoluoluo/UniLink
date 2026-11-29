package com.unilink.server.service.team;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

final class TeamOnnxModel implements AutoCloseable {
    static final String LOCATION = "classpath:/models/unilink-team-matching.onnx";
    static final String TYPE = "team_hgt_set_transformer_v1";
    private static final Set<String> OUTPUTS = Set.of("action_type_logits", "wait_duration_logits",
            "group_pointer_logits", "entity_pointer_logits", "group_operation_logits", "edit_entity_logits",
            "show_user_logits", "position_logits");

    private final OrtEnvironment environment;
    private final OrtSession session;
    private final String name;

    TeamOnnxModel(String location) throws IOException, OrtException {
        environment = OrtEnvironment.getEnvironment();
        try (var options = new OrtSession.SessionOptions()) {
            options.setIntraOpNumThreads(1);
            options.setInterOpNumThreads(1);
            options.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT);
            session = environment.createSession(readModel(location), options);
        }
        try {
            var properties = session.getMetadata().getCustomMetadata();
            name = properties.get("unilink.policyName");
            if (!session.getInputNames().equals(TeamMatchingGraph.inputNames())
                    || !session.getOutputNames().containsAll(OUTPUTS)
                    || !TYPE.equals(properties.get("unilink.modelType"))
                    || !"0.8".equals(properties.get("unilink.decodeTemperature"))
                    || !"2".equals(properties.get("unilink.decodeTopK"))
                    || name == null || name.isBlank()) {
                throw new IOException("Incompatible team matching ONNX contract");
            }
        } catch (IOException | OrtException | RuntimeException error) {
            try {
                session.close();
            } catch (OrtException closeError) {
                error.addSuppressed(closeError);
            }
            throw error;
        }
    }

    String name() { return name; }

    Output infer(Map<String, Object> inputs) throws OrtException {
        var tensors = new LinkedHashMap<String, OnnxTensor>();
        try {
            for (var entry : inputs.entrySet()) {
                tensors.put(entry.getKey(), OnnxTensor.createTensor(environment, entry.getValue()));
            }
            try (var result = session.run(tensors, OUTPUTS)) {
                return new Output(
                        ((float[][]) value(result, "action_type_logits"))[0],
                        ((float[][]) value(result, "wait_duration_logits"))[0],
                        ((float[][]) value(result, "group_pointer_logits"))[0],
                        ((float[][]) value(result, "entity_pointer_logits"))[0],
                        ((float[][][]) value(result, "group_operation_logits"))[0],
                        ((float[][][][]) value(result, "edit_entity_logits"))[0],
                        ((float[][][]) value(result, "show_user_logits"))[0],
                        (float[]) value(result, "position_logits"));
            }
        } finally {
            for (OnnxTensor tensor : tensors.values()) tensor.close();
        }
    }

    private static Object value(OrtSession.Result result, String key) throws OrtException {
        return result.get(key).orElseThrow().getValue();
    }

    private static byte[] readModel(String location) throws IOException {
        if (!location.startsWith("classpath:")) return Files.readAllBytes(Path.of(location));
        String path = location.substring("classpath:".length());
        try (InputStream input = TeamOnnxModel.class.getResourceAsStream(path.startsWith("/") ? path : "/" + path)) {
            if (input == null) throw new IOException("Missing team matching model " + location);
            return input.readAllBytes();
        }
    }

    @Override
    public void close() throws OrtException {
        session.close();
    }

    record Output(float[] action, float[] waitDuration, float[] group, float[] entity,
            float[][] operation, float[][][] edit, float[][] show, float[] position) {}
}
