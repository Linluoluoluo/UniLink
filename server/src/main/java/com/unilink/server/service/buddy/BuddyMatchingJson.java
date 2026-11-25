package com.unilink.server.service.buddy;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.unilink.server.common.BizException;
import com.unilink.server.common.ErrorCode;
import com.unilink.server.dto.buddy.BuddyMatchingDtos.TimeWindowReq;
import java.time.LocalDateTime;
import java.util.List;

final class BuddyMatchingJson {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final TypeReference<List<String>> STRINGS = new TypeReference<>() { };
    private static final TypeReference<List<List<String>>> WINDOWS = new TypeReference<>() { };

    private BuddyMatchingJson() { }

    static String writeStrings(List<String> values) {
        try { return JSON.writeValueAsString(values == null ? List.of() : values); }
        catch (JsonProcessingException error) { throw new BizException(ErrorCode.BAD_REQUEST, "关键词格式无效"); }
    }

    static List<String> readStrings(String value) {
        if (value == null || value.isBlank()) return List.of();
        try { return JSON.readValue(value, STRINGS); }
        catch (JsonProcessingException error) { return List.of(); }
    }

    static String writeWindows(List<TimeWindowReq> windows) {
        List<List<String>> values = windows.stream()
                .map(window -> List.of(window.start().toString(), window.end().toString())).toList();
        try { return JSON.writeValueAsString(values); }
        catch (JsonProcessingException error) { throw new BizException(ErrorCode.BAD_REQUEST, "时间段格式无效"); }
    }

    static List<Window> readWindows(String value) {
        if (value == null || value.isBlank()) return List.of();
        try {
            return JSON.readValue(value, WINDOWS).stream()
                    .filter(item -> item.size() == 2)
                    .map(item -> new Window(LocalDateTime.parse(item.get(0)), LocalDateTime.parse(item.get(1))))
                    .toList();
        } catch (RuntimeException | JsonProcessingException error) { return List.of(); }
    }

    record Window(LocalDateTime start, LocalDateTime end) { }
}
