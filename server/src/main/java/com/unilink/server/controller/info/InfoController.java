package com.unilink.server.controller.info;

import com.unilink.server.common.R;
import com.unilink.server.dto.info.InfoDtos.*;
import com.unilink.server.service.info.InfoService;
import java.util.List;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/info")
public class InfoController {
    private final InfoService service;
    public InfoController(InfoService service) { this.service = service; }

    @GetMapping("/items")
    public R<PageVO<InfoItemVO>> items(@RequestParam(required = false) String category,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "false") boolean favorites,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize) {
        return R.ok(service.list(category, keyword, favorites, page, pageSize));
    }

    @GetMapping("/items/{id}")
    public R<InfoItemVO> detail(@PathVariable Long id) { return R.ok(service.detail(id)); }

    @PostMapping("/items/{id}/favorite")
    public R<InfoItemVO> favorite(@PathVariable Long id) { return R.ok(service.favorite(id)); }

    @DeleteMapping("/items/{id}/favorite")
    public R<InfoItemVO> unfavorite(@PathVariable Long id) { return R.ok(service.unfavorite(id)); }

    @GetMapping("/moments")
    public R<List<MomentVO>> moments() { return R.ok(service.moments()); }
}
