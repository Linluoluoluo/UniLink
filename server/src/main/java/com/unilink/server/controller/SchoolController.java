package com.unilink.server.controller;

import com.unilink.server.common.R;
import com.unilink.server.dto.SchoolVO;
import com.unilink.server.service.SchoolService;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/schools")
public class SchoolController {

    private final SchoolService schoolService;

    public SchoolController(SchoolService schoolService) {
        this.schoolService = schoolService;
    }

    @GetMapping
    public R<List<SchoolVO>> list() {
        return R.ok(schoolService.list());
    }
}
