package com.unilink.server.controller.buddy;

import com.unilink.server.common.R;
import com.unilink.server.dto.buddy.BuddyDtos.PageVO;
import com.unilink.server.dto.buddy.BuddyMatchingDtos.CandidateAdminVO;
import com.unilink.server.dto.buddy.BuddyMatchingDtos.MatchingPolicyStatusVO;
import com.unilink.server.service.buddy.BuddyMatchingService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin/buddy/candidate-groups")
public class BuddyMatchingAdminController {
    private final BuddyMatchingService service;

    public BuddyMatchingAdminController(BuddyMatchingService service) { this.service = service; }

    @GetMapping
    public R<PageVO<CandidateAdminVO>> groups(@RequestParam Long schoolId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize) {
        return R.ok(service.adminGroups(schoolId, page, pageSize));
    }

    @GetMapping("/policy-status")
    public R<MatchingPolicyStatusVO> policyStatus(@RequestParam Long schoolId) {
        return R.ok(service.adminPolicyStatus(schoolId));
    }
}
