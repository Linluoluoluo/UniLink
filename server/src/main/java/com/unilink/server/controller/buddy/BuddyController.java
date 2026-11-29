package com.unilink.server.controller.buddy;

import com.unilink.server.common.R;
import com.unilink.server.dto.buddy.BuddyDtos.*;
import com.unilink.server.service.buddy.BuddyService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/buddy/posts")
public class BuddyController {
    private final BuddyService service;
    public BuddyController(BuddyService service) { this.service=service; }
    @GetMapping
    public R<PageVO<PostVO>> list(@RequestParam(defaultValue="active") String mode,
            @RequestParam(required=false) String category, @RequestParam(defaultValue="1") int page,
            @RequestParam(defaultValue="20") int pageSize) { return R.ok(service.list(mode,category,page,pageSize)); }
    @GetMapping("/{id}")
    public R<PostVO> detail(@PathVariable Long id) { return R.ok(service.detail(id)); }
    @PostMapping
    public R<PostVO> create(@Valid @RequestBody CreateReq req) { return R.ok(service.create(req)); }
    @PostMapping("/{id}/join")
    public R<PostVO> join(@PathVariable Long id) { return R.ok(service.join(id)); }
    @DeleteMapping("/{id}/join")
    public R<PostVO> leave(@PathVariable Long id) { return R.ok(service.leave(id)); }
    @PostMapping("/{id}/leave-requests")
    public R<PostVO> requestLeave(@PathVariable Long id, @Valid @RequestBody LeaveReq req) { return R.ok(service.requestLeave(id,req)); }
}
