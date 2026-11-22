package com.unilink.server.controller.team;
import com.unilink.server.common.R;
import com.unilink.server.dto.activity.ActivityDtos.*;
import com.unilink.server.dto.team.TeamDtos.ApplicationVO;
import com.unilink.server.service.team.TeamInvitationService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.*;
@RestController public class TeamInvitationController {
    private final TeamInvitationService service;
    public TeamInvitationController(TeamInvitationService service){this.service=service;}
    @GetMapping("/team/invitations/{id}") public R<ApplicationVO> detail(@PathVariable long id){return R.ok(service.detail(id));}
    @PostMapping("/team/invitations/{id}/response") public R<Void> respond(@PathVariable long id,@Valid @RequestBody RespondReq req){service.respond(id,req.action());return R.ok();}
    @DeleteMapping("/team/invitations/{id}") public R<Void> withdraw(@PathVariable long id){service.withdraw(id);return R.ok();}
    @PostMapping("/team/teams/{id}/cancel") public R<Void> cancel(@PathVariable long id,@Valid @RequestBody ReasonReq req){service.cancel(id,req.reason());return R.ok();}
    @GetMapping("/admin/team/invitations") public R<List<ApplicationVO>> admin(@RequestParam long schoolId){return R.ok(service.admin(schoolId));}
}
