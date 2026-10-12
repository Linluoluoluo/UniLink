package com.unilink.server.controller.treehole;

import com.unilink.server.common.R;
import com.unilink.server.dto.treehole.TreeholeDtos.*;
import com.unilink.server.service.treehole.TreeholeService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/treehole")
public class TreeholeController {
    private final TreeholeService service;
    public TreeholeController(TreeholeService service) { this.service = service; }
    @GetMapping("/posts")
    public R<PageVO<TreeholePostVO>> posts(@RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize) { return R.ok(service.list(page, pageSize)); }
    @GetMapping("/posts/{id}")
    public R<TreeholePostVO> detail(@PathVariable Long id) { return R.ok(service.detail(id)); }
    @PostMapping("/posts")
    public R<TreeholePostVO> create(@Valid @RequestBody CreateReq req) { return R.ok(service.create(req)); }
    @PostMapping("/posts/{id}/hug")
    public R<TreeholePostVO> hug(@PathVariable Long id) { return R.ok(service.hug(id)); }
    @DeleteMapping("/posts/{id}/hug")
    public R<TreeholePostVO> unhug(@PathVariable Long id) { return R.ok(service.unhug(id)); }
    @PostMapping("/posts/{id}/report")
    public R<Void> report(@PathVariable Long id, @Valid @RequestBody ReportReq req) { service.report(id, req); return R.ok(); }
}
