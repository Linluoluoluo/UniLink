package com.unilink.server.controller.activity;

import com.unilink.server.common.R;
import com.unilink.server.dto.activity.ActivityDtos.*;
import com.unilink.server.service.activity.ActivityService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.*;

@RestController
public class ActivityController {
    private final ActivityService service;
    public ActivityController(ActivityService service) { this.service=service; }
    @PostMapping("/activities/{id}/changes") public R<Void> change(@PathVariable long id,@Valid @RequestBody ChangeReq req) { service.change(id,req); return R.ok(); }
    @PostMapping("/activities/{id}/cancel") public R<Void> cancel(@PathVariable long id,@Valid @RequestBody ReasonReq req) { service.cancel(id,req); return R.ok(); }
    @PostMapping("/activities/{id}/transfer") public R<Void> transfer(@PathVariable long id,@Valid @RequestBody TransferReq req) { service.transfer(id,req); return R.ok(); }
    @GetMapping("/activities/changes/{id}") public R<ChangeVO> detail(@PathVariable long id) { return R.ok(service.detail(id)); }
    @PostMapping("/activities/changes/{id}/response") public R<Void> respond(@PathVariable long id,@Valid @RequestBody RespondReq req) { service.respond(id,req); return R.ok(); }
    @GetMapping("/activities/me") public R<List<ActivityVO>> mine() { return R.ok(service.mine()); }
    @GetMapping("/notices/me") public R<List<NoticeVO>> notices() { return R.ok(service.notices()); }
    @PutMapping("/notices/{id}/read") public R<Void> read(@PathVariable long id) { service.read(id); return R.ok(); }
    @GetMapping("/admin/workflow/audit") public R<List<AuditVO>> audits(@RequestParam long schoolId) { return R.ok(service.audits(schoolId)); }
}
