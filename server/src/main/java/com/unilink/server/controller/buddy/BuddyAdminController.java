package com.unilink.server.controller.buddy;

import com.unilink.server.common.R;
import com.unilink.server.dto.buddy.BuddyDtos.*;
import com.unilink.server.service.buddy.BuddyService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/admin")
public class BuddyAdminController {
    private final BuddyService service;
    public BuddyAdminController(BuddyService service) { this.service=service; }
    @GetMapping("/buddy/posts")
    public R<PageVO<PostVO>> posts(@RequestParam Long schoolId,@RequestParam(defaultValue="1") int page,
            @RequestParam(defaultValue="20") int pageSize) { return R.ok(service.adminPosts(schoolId,page,pageSize)); }
    @GetMapping("/buddy/posts/{id}")
    public R<PostVO> detail(@RequestParam Long schoolId,@PathVariable Long id) { return R.ok(service.adminDetail(schoolId,id)); }
    @PutMapping("/buddy/posts/{id}/moderation")
    public R<PostVO> moderate(@PathVariable Long id,@Valid @RequestBody ModerateReq req) { return R.ok(service.moderate(id,req)); }
    @GetMapping("/punctuality/users")
    public R<PageVO<ProfileVO>> profiles(@RequestParam Long schoolId,@RequestParam(defaultValue="1") int page,
            @RequestParam(defaultValue="20") int pageSize) { return R.ok(service.adminProfiles(schoolId,page,pageSize)); }
    @GetMapping("/punctuality/records")
    public R<PageVO<OutcomeVO>> records(@RequestParam Long schoolId,@RequestParam(defaultValue="1") int page,
            @RequestParam(defaultValue="20") int pageSize) { return R.ok(service.adminOutcomes(schoolId,page,pageSize)); }
    @GetMapping("/punctuality/posts/{id}/votes")
    public R<List<VoteVO>> votes(@RequestParam Long schoolId,@PathVariable Long id) { return R.ok(service.adminVotes(schoolId,id)); }
}
