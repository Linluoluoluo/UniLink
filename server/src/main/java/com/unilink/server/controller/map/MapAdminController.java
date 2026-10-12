package com.unilink.server.controller.map;

import com.unilink.server.common.R;
import com.unilink.server.dto.map.MapDtos.*;
import com.unilink.server.service.map.AlumniService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/admin")
public class MapAdminController {
    private final AlumniService service;
    public MapAdminController(AlumniService service) { this.service = service; }
    @GetMapping("/users")
    public R<PageVO<AlumniUserVO>> users(@RequestParam Long schoolId, @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize) { return R.ok(service.users(schoolId, page, pageSize)); }
    @PutMapping("/users/{id}/identity")
    public R<AlumniUserVO> identity(@PathVariable Long id, @Valid @RequestBody IdentityReq req) { return R.ok(service.updateIdentity(id, req)); }
    @PostMapping("/users/graduate")
    public R<GraduateResult> graduate(@Valid @RequestBody GraduateReq req) { return R.ok(service.graduate(req)); }
}
