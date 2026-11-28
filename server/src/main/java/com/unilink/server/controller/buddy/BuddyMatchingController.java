package com.unilink.server.controller.buddy;

import com.unilink.server.common.R;
import com.unilink.server.dto.buddy.BuddyMatchingDtos.ActivityOptionVO;
import com.unilink.server.dto.buddy.BuddyMatchingDtos.CandidateDecisionReq;
import com.unilink.server.dto.buddy.BuddyMatchingDtos.CandidateGroupVO;
import com.unilink.server.dto.buddy.BuddyMatchingDtos.IntentReq;
import com.unilink.server.dto.buddy.BuddyMatchingDtos.IntentVO;
import com.unilink.server.service.buddy.BuddyMatchingService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/buddy/matching")
public class BuddyMatchingController {
    private final BuddyMatchingService service;

    public BuddyMatchingController(BuddyMatchingService service) { this.service = service; }

    @GetMapping("/catalog")
    public R<List<ActivityOptionVO>> catalog() { return R.ok(service.catalog()); }

    @GetMapping("/intents")
    public R<List<IntentVO>> intents() { return R.ok(service.intents()); }

    @PostMapping("/intents")
    public R<IntentVO> create(@Valid @RequestBody IntentReq request) { return R.ok(service.createIntent(request)); }

    @PutMapping("/intents/{id}")
    public R<IntentVO> update(@PathVariable Long id, @Valid @RequestBody IntentReq request) {
        return R.ok(service.updateIntent(id, request));
    }

    @DeleteMapping("/intents/{id}")
    public R<Void> cancel(@PathVariable Long id) { service.cancelIntent(id); return R.ok(); }

    @GetMapping("/candidate-groups")
    public R<List<CandidateGroupVO>> candidates() { return R.ok(service.candidates()); }

    @PostMapping("/candidate-groups/{id}/decision")
    public R<CandidateGroupVO> decide(@PathVariable Long id, @Valid @RequestBody CandidateDecisionReq request) {
        return R.ok(service.decide(id, request));
    }
}
