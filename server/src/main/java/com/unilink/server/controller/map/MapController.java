package com.unilink.server.controller.map;

import com.unilink.server.common.R;
import com.unilink.server.dto.map.MapDtos.*;
import com.unilink.server.service.map.MapService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/map")
public class MapController {
    private final MapService service;
    public MapController(MapService service) { this.service = service; }
    @GetMapping("/places")
    public R<List<MapPlaceVO>> places() { return R.ok(service.places()); }
    @GetMapping("/tags")
    public R<List<String>> tags() { return R.ok(service.tags()); }
    @GetMapping("/posts")
    public R<PageVO<MapPostVO>> posts(@RequestParam(defaultValue = "all") String mode,
            @RequestParam(required = false) String tag,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize) { return R.ok(service.list(mode, tag, page, pageSize)); }
    @GetMapping("/posts/{id}")
    public R<MapPostVO> detail(@PathVariable Long id) { return R.ok(service.detail(id)); }
    @PostMapping("/posts")
    public R<MapPostVO> create(@Valid @RequestBody CreateReq req) { return R.ok(service.create(req)); }
    @PostMapping("/posts/{id}/like")
    public R<MapPostVO> like(@PathVariable Long id) { return R.ok(service.like(id)); }
    @DeleteMapping("/posts/{id}/like")
    public R<MapPostVO> unlike(@PathVariable Long id) { return R.ok(service.unlike(id)); }
    @GetMapping("/posts/{id}/comments")
    public R<List<MapCommentVO>> comments(@PathVariable Long id) { return R.ok(service.comments(id)); }
    @PostMapping("/posts/{id}/comments")
    public R<MapCommentVO> comment(@PathVariable Long id, @Valid @RequestBody CommentReq req) { return R.ok(service.comment(id, req)); }
    @GetMapping("/capsules/unlocked")
    public R<List<MapPostVO>> unlocked() { return R.ok(service.unlocked()); }
}
