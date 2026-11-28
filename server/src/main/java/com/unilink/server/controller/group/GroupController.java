package com.unilink.server.controller.group;

import com.unilink.server.common.R;
import com.unilink.server.dto.group.GroupDtos.AddReq;
import com.unilink.server.dto.group.GroupDtos.BuddyReq;
import com.unilink.server.dto.group.GroupDtos.CreateReq;
import com.unilink.server.dto.group.GroupDtos.GroupDetailVO;
import com.unilink.server.dto.group.GroupDtos.GroupItemVO;
import com.unilink.server.dto.group.GroupDtos.GroupMessageVO;
import com.unilink.server.dto.group.GroupDtos.MessagePageVO;
import com.unilink.server.dto.group.GroupDtos.PageVO;
import com.unilink.server.dto.group.GroupDtos.SendReq;
import com.unilink.server.service.group.GroupService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/groups")
public class GroupController {

    private final GroupService service;

    public GroupController(GroupService service) {
        this.service = service;
    }

    @PostMapping
    public R<GroupDetailVO> create(@Valid @RequestBody CreateReq request) {
        return R.ok(service.create(request.name(), request.memberIds()));
    }

    @PostMapping("/from-buddy")
    public R<GroupDetailVO> fromBuddy(@Valid @RequestBody BuddyReq request) {
        return R.ok(service.createFromBuddy(request.postId(), request.name()));
    }

    @GetMapping
    public R<PageVO<GroupItemVO>> list(@RequestParam(defaultValue = "active") String status,
            @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int pageSize) {
        return R.ok(service.list(status, page, pageSize));
    }

    @GetMapping("/{id}")
    public R<GroupDetailVO> detail(@PathVariable Long id) {
        return R.ok(service.detail(id));
    }

    @PostMapping("/{id}/members")
    public R<GroupDetailVO> addMembers(@PathVariable Long id, @Valid @RequestBody AddReq request) {
        return R.ok(service.addMembers(id, request.userIds()));
    }

    @PostMapping("/{id}/join")
    public R<GroupDetailVO> join(@PathVariable Long id) {
        return R.ok(service.join(id));
    }

    @DeleteMapping("/{id}/members/me")
    public R<Void> leave(@PathVariable Long id) {
        service.leave(id);
        return R.ok();
    }

    @DeleteMapping("/{id}")
    public R<Void> disband(@PathVariable Long id) {
        service.disband(id);
        return R.ok();
    }

    @GetMapping("/{id}/messages")
    public R<MessagePageVO> messages(@PathVariable Long id, @RequestParam(required = false) Long beforeId,
            @RequestParam(required = false) Long afterId, @RequestParam(defaultValue = "30") int limit) {
        return R.ok(service.messages(id, beforeId, afterId, limit));
    }

    @PostMapping("/{id}/messages")
    public R<GroupMessageVO> send(@PathVariable Long id, @Valid @RequestBody SendReq request) {
        return R.ok(service.send(id, request.content(),request.clientId()));
    }
}
