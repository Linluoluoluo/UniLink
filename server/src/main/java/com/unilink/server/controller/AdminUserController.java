package com.unilink.server.controller;

import com.unilink.server.common.R;
import com.unilink.server.dto.admin.AdminUserDtos.AdminUserDetailVO;
import com.unilink.server.dto.admin.AdminUserDtos.AdminUserStatsVO;
import com.unilink.server.dto.admin.AdminUserDtos.AdminUserVO;
import com.unilink.server.dto.admin.AdminUserDtos.ModerationReq;
import com.unilink.server.dto.chat.ChatDtos.PageVO;
import com.unilink.server.service.AdminUserService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 管理后台「成员管理」，/admin/** 由 AdminInterceptor 限定为管理员。 */
@RestController
@RequestMapping("/admin/users")
public class AdminUserController {

    private final AdminUserService service;

    public AdminUserController(AdminUserService service) {
        this.service = service;
    }

    @GetMapping
    public R<PageVO<AdminUserVO>> list(@RequestParam Long schoolId,
            @RequestParam(required = false) String keyword, @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int pageSize) {
        return R.ok(service.list(schoolId, keyword, status, page, pageSize));
    }

    @GetMapping("/stats")
    public R<AdminUserStatsVO> stats(@RequestParam Long schoolId) {
        return R.ok(service.stats(schoolId));
    }

    @GetMapping("/{id}")
    public R<AdminUserDetailVO> detail(@RequestParam Long schoolId, @PathVariable Long id) {
        return R.ok(service.detail(schoolId, id));
    }

    @PutMapping("/{id}/mute")
    public R<AdminUserVO> mute(@PathVariable Long id, @Valid @RequestBody ModerationReq req) {
        return R.ok(service.mute(id, req));
    }

    @PutMapping("/{id}/ban")
    public R<AdminUserVO> ban(@PathVariable Long id, @Valid @RequestBody ModerationReq req) {
        return R.ok(service.ban(id, req));
    }

    @DeleteMapping("/{id}")
    public R<Void> delete(@RequestParam Long schoolId, @PathVariable Long id) {
        service.delete(schoolId, id);
        return R.ok(null);
    }
}
