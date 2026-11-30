package com.unilink.server.controller.team;

import com.unilink.server.common.R;
import com.unilink.server.dto.team.TeamDtos.*;
import com.unilink.server.service.team.TeamService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/team")
public class TeamController {

    private final TeamService service;

    public TeamController(TeamService service) {
        this.service = service;
    }

    @GetMapping("/skill-tags")
    public R<List<SkillTagVO>> skillTags() {
        return R.ok(service.skillTags());
    }

    @PostMapping("/skill-tags")
    public R<SkillTagVO> createSkillTag(@Valid @RequestBody NameReq req) {
        return R.ok(service.createSkillTag(req));
    }

    @GetMapping("/competitions")
    public R<List<CompetitionVO>> competitions() {
        return R.ok(service.competitions());
    }

    @PostMapping("/competitions")
    public R<CompetitionVO> createCompetition(@Valid @RequestBody CompetitionReq req) {
        return R.ok(service.createCompetition(req));
    }

    @GetMapping("/profile/me")
    public R<ProfileVO> myProfile() {
        return R.ok(service.myProfile());
    }

    @PutMapping("/profile/me")
    public R<ProfileVO> saveProfile(@Valid @RequestBody SaveProfileReq req) {
        return R.ok(service.saveProfile(req));
    }

    @GetMapping("/teams")
    public R<PageVO<TeamVO>> list(@RequestParam(defaultValue = "recruiting") String mode,
            @RequestParam(required = false) Long competitionId,
            @RequestParam(required = false) String category,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize) {
        return R.ok(service.list(mode, competitionId, category, page, pageSize));
    }

    @GetMapping("/teams/{id}")
    public R<TeamVO> detail(@PathVariable Long id) {
        return R.ok(service.detail(id));
    }

    @PostMapping("/teams")
    public R<TeamVO> create(@Valid @RequestBody CreateTeamReq req) {
        return R.ok(service.create(req));
    }

    @DeleteMapping("/teams/{id}/membership")
    public R<Void> leave(@PathVariable Long id) {
        service.leave(id);
        return R.ok();
    }

    @PostMapping("/teams/{id}/applications")
    public R<Void> apply(@PathVariable Long id, @Valid @RequestBody ApplyReq req) {
        service.apply(id, req);
        return R.ok();
    }

    @GetMapping("/teams/{id}/applications")
    public R<List<ApplicationVO>> applications(@PathVariable Long id) {
        return R.ok(service.applications(id));
    }

    @PostMapping("/teams/{id}/applications/{userId}/decision")
    public R<ApplicationVO> decide(@PathVariable Long id, @PathVariable Long userId,
            @Valid @RequestBody DecideReq req) {
        return R.ok(service.decide(id, userId, req));
    }

    @GetMapping("/applications/me")
    public R<List<ApplicationVO>> myApplications() {
        return R.ok(service.myApplications());
    }

    @GetMapping("/matching")
    public R<List<MatchingVO>> matching(@RequestParam(required = false) String category) {
        return R.ok(service.matching(category));
    }
}
