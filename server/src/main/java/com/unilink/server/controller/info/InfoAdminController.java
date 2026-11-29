package com.unilink.server.controller.info;

import com.unilink.server.common.R;
import com.unilink.server.dto.info.InfoDtos.*;
import com.unilink.server.service.info.InfoService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/admin/info")
public class InfoAdminController {
    private final InfoService service;
    public InfoAdminController(InfoService service) { this.service = service; }

    @GetMapping("/items")
    public R<PageVO<InfoItemVO>> items(@RequestParam Long schoolId,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize) {
        return R.ok(service.adminList(schoolId, category, keyword, page, pageSize));
    }

    @PostMapping("/items")
    public R<InfoItemVO> create(@Valid @RequestBody SaveReq req) { return R.ok(service.adminCreate(req)); }

    @PutMapping("/items/{id}")
    public R<InfoItemVO> update(@PathVariable Long id, @Valid @RequestBody SaveReq req) { return R.ok(service.adminUpdate(id, req)); }

    @DeleteMapping("/items/{id}")
    public R<Void> delete(@PathVariable Long id, @RequestParam Long schoolId) {
        service.adminDelete(schoolId, id);
        return R.ok();
    }
}
