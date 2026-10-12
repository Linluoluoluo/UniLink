package com.unilink.server.controller.map;

import com.unilink.server.common.R;
import com.unilink.server.dto.map.MapDtos.*;
import com.unilink.server.service.map.ReunionService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/reunion/posts")
public class ReunionController {
    private final ReunionService service;
    public ReunionController(ReunionService service) { this.service = service; }
    @GetMapping
    public R<PageVO<ReunionPostVO>> list(@RequestParam(defaultValue = "active") String mode,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize) { return R.ok(service.list(mode, page, pageSize)); }
    @GetMapping("/{id}")
    public R<ReunionPostVO> detail(@PathVariable Long id) { return R.ok(service.detail(id)); }
    @PostMapping
    public R<ReunionPostVO> create(@Valid @RequestBody ReunionCreateReq req) { return R.ok(service.create(req)); }
    @PostMapping("/{id}/join")
    public R<ReunionPostVO> join(@PathVariable Long id) { return R.ok(service.join(id)); }
    @DeleteMapping("/{id}/join")
    public R<ReunionPostVO> leave(@PathVariable Long id) { return R.ok(service.leave(id)); }
}
