package com.unilink.server.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ManualVerifyReq {

    @NotBlank
    @Size(max = 7000000, message = "学生证照片过大")
    private String photo;

    @Size(max = 32)
    private String realName;
}
