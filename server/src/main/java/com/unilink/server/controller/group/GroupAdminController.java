package com.unilink.server.controller.group;

import com.unilink.server.common.R;
import com.unilink.server.dto.group.GroupDtos.AdminGroupVO;
import com.unilink.server.dto.group.GroupDtos.MemberVO;
import com.unilink.server.dto.group.GroupDtos.MessagePageVO;
import com.unilink.server.dto.group.GroupDtos.PageVO;
import com.unilink.server.service.group.GroupService;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin/groups")
public class GroupAdminController {

    private final GroupService service;

    public GroupAdminController(GroupService service) {
        this.service = service;
    }

    @GetMapping
    public R<PageVO<AdminGroupVO>> groups(@RequestParam Long schoolId, @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize) {
        return R.ok(service.adminGroups(schoolId, page, pageSize));
    }

    @GetMapping("/{id}/members")
    public R<List<MemberVO>> members(@RequestParam Long schoolId, @PathVariable Long id) {
        return R.ok(service.adminMembers(schoolId, id));
    }

    @GetMapping("/{id}/messages")
    public R<MessagePageVO> messages(@RequestParam Long schoolId, @PathVariable Long id,
            @RequestParam(defaultValue = "50") int limit) {
        return R.ok(service.adminMessages(schoolId, id, limit));
    }
}
