package com.unilink.server.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class ReviewReq {

    @NotNull
    private Boolean approved;

    private Long schoolId;
}
