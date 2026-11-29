package com.unilink.server.controller.treehole;

import com.unilink.server.common.R;
import com.unilink.server.dto.treehole.TreeholeDtos.*;
import com.unilink.server.service.treehole.TreeholeService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/admin")
public class TreeholeAdminController {
    private final TreeholeService service;
    public TreeholeAdminController(TreeholeService service) { this.service = service; }
    @GetMapping("/treehole/reports")
    public R<PageVO<TreeholeReportVO>> reports(@RequestParam Long schoolId,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize) { return R.ok(service.adminReports(schoolId, status, page, pageSize)); }
    @PutMapping("/treehole/reports/{id}/resolve")
    public R<Void> resolve(@PathVariable Long id, @Valid @RequestBody ResolveReq req) { service.adminResolve(id, req); return R.ok(); }
    @GetMapping("/treehole/posts")
    public R<PageVO<TreeholeAdminPostVO>> posts(@RequestParam Long schoolId, @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize) { return R.ok(service.adminPosts(schoolId, page, pageSize)); }
    @GetMapping("/treehole/posts/{id}/comments")
    public R<List<TreeholeAdminCommentVO>> comments(@PathVariable Long id, @RequestParam Long schoolId) {
        return R.ok(service.adminComments(schoolId, id));
    }
    @PutMapping("/treehole/comments/{id}/hide")
    public R<Void> hideComment(@PathVariable Long id, @RequestParam Long schoolId) {
        service.adminHideComment(schoolId, id);
        return R.ok();
    }
}
