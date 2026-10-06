package com.unilink.server.controller.buddy;

import com.unilink.server.common.R;
import com.unilink.server.dto.buddy.BuddyDtos.*;
import com.unilink.server.service.buddy.BuddyService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/punctuality")
public class PunctualityController {
    private final BuddyService service;
    public PunctualityController(BuddyService service) { this.service=service; }
    @GetMapping("/me")
    public R<ProfileVO> me() { return R.ok(service.me()); }
    @PostMapping("/posts/{id}/marks")
    public R<OutcomeVO> mark(@PathVariable Long id,@Valid @RequestBody MarkReq req) { return R.ok(service.mark(id,req)); }
    @GetMapping("/notices")
    public R<List<NoticeVO>> notices() { return R.ok(service.notices()); }
    @PutMapping("/notices/{id}/read")
    public R<Void> read(@PathVariable Long id) { service.readNotice(id); return R.ok(); }
}
