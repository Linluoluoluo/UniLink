package com.unilink.server.controller.treehole;

import com.unilink.server.common.R;
import com.unilink.server.dto.treehole.TreeholeDtos.*;
import com.unilink.server.service.treehole.TreeholeService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/treehole")
public class TreeholeController {
    private final TreeholeService service;
    public TreeholeController(TreeholeService service) { this.service = service; }
    @GetMapping("/topics")
    public R<List<String>> topics() { return R.ok(service.topics()); }
    @GetMapping("/posts")
    public R<PageVO<TreeholePostVO>> posts(@RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize,
            @RequestParam(required = false) String topic,
            @RequestParam(defaultValue = "latest") String sort) { return R.ok(service.list(page, pageSize, topic, sort)); }
    @GetMapping("/posts/{id}")
    public R<TreeholePostVO> detail(@PathVariable Long id) { return R.ok(service.detail(id)); }
    @PostMapping("/posts")
    public R<TreeholePostVO> create(@Valid @RequestBody CreateReq req) { return R.ok(service.create(req)); }
    @PostMapping("/posts/{id}/hug")
    public R<TreeholePostVO> hug(@PathVariable Long id) { return R.ok(service.hug(id)); }
    @DeleteMapping("/posts/{id}/hug")
    public R<TreeholePostVO> unhug(@PathVariable Long id) { return R.ok(service.unhug(id)); }
    @GetMapping("/posts/{id}/comments")
    public R<List<TreeholeCommentVO>> comments(@PathVariable Long id) { return R.ok(service.comments(id)); }
    @PostMapping("/posts/{id}/comments")
    public R<TreeholeCommentVO> comment(@PathVariable Long id, @Valid @RequestBody CommentReq req) { return R.ok(service.comment(id, req)); }
    @PostMapping("/posts/{id}/report")
    public R<Void> report(@PathVariable Long id, @Valid @RequestBody ReportReq req) { service.report(id, req); return R.ok(); }
    @PostMapping("/comments/{id}/report")
    public R<Void> reportComment(@PathVariable Long id, @Valid @RequestBody ReportReq req) { service.reportComment(id, req); return R.ok(); }
}
