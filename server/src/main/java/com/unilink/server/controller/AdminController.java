package com.unilink.server.controller;

import com.unilink.server.common.R;
import com.unilink.server.common.UserContext;
import com.unilink.server.dto.ReviewReq;
import com.unilink.server.dto.DemoMailboxAdminVO;
import com.unilink.server.dto.VerificationVO;
import com.unilink.server.service.AdminService;
import com.unilink.server.service.DemoMailboxService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin")
public class AdminController {

    private final AdminService adminService;
    private final DemoMailboxService demoMailboxService;

    public AdminController(AdminService adminService, DemoMailboxService demoMailboxService) {
        this.adminService = adminService;
        this.demoMailboxService = demoMailboxService;
    }

    @GetMapping("/demo-mailboxes")
    public R<List<DemoMailboxAdminVO>> listDemoMailboxes() {
        return R.ok(demoMailboxService.listAssignments());
    }

    @GetMapping("/verifications")
    public R<List<VerificationVO>> listVerifications(
            @RequestParam(name = "status", required = false, defaultValue = "pending") String status) {
        return R.ok(adminService.listByStatus(status));
    }

    @PostMapping("/verifications/{id}/review")
    public R<VerificationVO> review(@PathVariable("id") Long id, @Valid @RequestBody ReviewReq req) {
        return R.ok(adminService.review(UserContext.requireUserId(), id, req));
    }
}
