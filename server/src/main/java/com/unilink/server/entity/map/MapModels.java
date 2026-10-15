package com.unilink.server.entity.map;

import java.math.BigDecimal;
import lombok.Data;

public final class MapModels {
    private MapModels() { }

    @Data
    public static class Profile {
        private Long id;
        private Long schoolId;
        private String nickname;
        private String identity;
        private String authStatus;
    }

    @Data
    public static class Member {
        private Long userId;
        private String nickname;
    }

    @Data
    public static class Place {
        private Long id;
        private String name;
        private BigDecimal lng;
        private BigDecimal lat;
    }

    @Data
    public static class AlumniUser {
        private Long id;
        private String nickname;
        private String realName;
        private String email;
        private String identity;
        private Integer graduationYear;
        private String authStatus;
    }
}
