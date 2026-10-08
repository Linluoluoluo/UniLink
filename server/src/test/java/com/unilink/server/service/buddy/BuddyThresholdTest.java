package com.unilink.server.service.buddy;

import static org.junit.jupiter.api.Assertions.*;

import com.unilink.server.dto.buddy.BuddyDtos.CreateReq;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.time.LocalDateTime;
import org.junit.jupiter.api.*;

class BuddyThresholdTest {
    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll static void initialize() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }
    @AfterAll static void close() { factory.close(); }
    private CreateReq request(String threshold) {
        return new CreateReq("竞赛组队招聘", "", "other", LocalDateTime.of(2026, 10, 10, 19, 0), "讨论室", 4, threshold);
    }
    @Test void customRequirementsAndLegacyValuesAreAccepted() {
        for (String value : new String[]{"菜鸟友好", "熟悉 Python 或建模，愿意一起讨论", "beginner", "basic"}) {
            assertTrue(validator.validate(request(value)).isEmpty(), value);
        }
    }
    @Test void omittedOrBlankRequirementsAreOptional() {
        for (String value : new String[]{null, "", "  "}) {
            assertTrue(validator.validate(request(value)).isEmpty());
        }
    }
    @Test void eightyCharactersAreAccepted() {
        assertTrue(validator.validate(request("学".repeat(80))).isEmpty());
    }
    @Test void eightyOneCharactersAreRejectedOnThreshold() {
        var violations = validator.validate(request("学".repeat(81)));
        assertEquals(1, violations.size());
        assertEquals("threshold", violations.iterator().next().getPropertyPath().toString());
    }
}
