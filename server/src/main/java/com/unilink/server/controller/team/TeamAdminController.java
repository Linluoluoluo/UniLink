package com.unilink.server.controller.team;

import com.unilink.server.common.R;
import com.unilink.server.dto.team.TeamDtos.*;
import com.unilink.server.service.team.TeamService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/admin")
public class TeamAdminController {

    private final TeamService service;

    public TeamAdminController(TeamService service) {
        this.service = service;
    }

    @GetMapping("/team/matching/status")
    public R<MatchingStatusVO> matchingStatus() {
        return R.ok(service.matchingStatus());
    }

    @GetMapping("/team/teams")
    public R<PageVO<TeamVO>> teams(@RequestParam Long schoolId,
            @RequestParam(required = false) Long competitionId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize) {
        return R.ok(service.adminTeams(schoolId, competitionId, page, pageSize));
    }

    @GetMapping("/team/teams/{id}")
    public R<TeamVO> detail(@RequestParam Long schoolId, @PathVariable Long id) {
        return R.ok(service.adminTeam(schoolId, id));
    }

    @PutMapping("/team/teams/{id}/moderation")
    public R<TeamVO> moderate(@PathVariable Long id, @Valid @RequestBody ModerateReq req) {
        return R.ok(service.moderate(id, req));
    }
}
