package com.unilink.server.controller.activity;
import com.unilink.server.common.R;
import com.unilink.server.dto.activity.AttendanceDtos.*;
import com.unilink.server.service.activity.AttendanceService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.*;
@RestController public class AttendanceController {
 private final AttendanceService service;public AttendanceController(AttendanceService service){this.service=service;}
 @PostMapping("/activities/{id}/reports") public R<Void> submit(@PathVariable long id,@Valid @RequestBody ReportReq req){service.submit(id,req,false);return R.ok();}
 @PostMapping("/activities/{id}/appeals") public R<Void> appeal(@PathVariable long id,@Valid @RequestBody ReportReq req){service.submit(id,req,true);return R.ok();}
 @GetMapping("/attendance/reports/me") public R<List<ReportVO>> mine(){return R.ok(service.mine());}
 @GetMapping("/attendance/reports/{id}") public R<ReportVO> detail(@PathVariable long id){return R.ok(service.detail(id));}
 @PostMapping("/attendance/reports/{id}/reply") public R<Void> reply(@PathVariable long id,@Valid @RequestBody ReplyReq req){service.reply(id,req.explanation());return R.ok();}
 @GetMapping("/admin/attendance/reports") public R<List<ReportVO>> admin(@RequestParam long schoolId){return R.ok(service.admin(schoolId));}
 @PostMapping("/admin/attendance/reports/{id}/resolve") public R<Void> resolve(@PathVariable long id,@Valid @RequestBody ResolveReq req){service.resolve(id,req);return R.ok();}
}
