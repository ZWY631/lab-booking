package com.labbooking.reservation;

import com.labbooking.auth.AuthContext;
import com.labbooking.common.ApiResponse;
import com.labbooking.common.PageResult;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/reservations")
public class ReservationController {
    private final ReservationService service;

    public ReservationController(ReservationService service) {
        this.service = service;
    }

    @PostMapping("/conflict-check")
    public ApiResponse<Map<String, Object>> conflictCheck(@RequestBody Map<String, Object> body) {
        return ApiResponse.ok(service.conflictCheck(AuthContext.require(), body));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<Map<String, Object>>> submit(@RequestBody Map<String, Object> body) {
        Map<String, Object> data = service.submit(AuthContext.require(), body);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("预约提交成功，等待管理员审核", data));
    }

    @GetMapping("/mine")
    public ApiResponse<PageResult<Map<String, Object>>> mine(@RequestParam(required = false) String status,
                                                             @RequestParam(required = false) Long equipmentId,
                                                             @RequestParam(required = false) String startDate,
                                                             @RequestParam(required = false) String endDate,
                                                             @RequestParam(required = false) Integer page,
                                                             @RequestParam(required = false) Integer size) {
        return ApiResponse.ok(service.mine(AuthContext.require(), status, equipmentId, startDate, endDate, page, size));
    }

    @GetMapping
    public ApiResponse<PageResult<Map<String, Object>>> all(@RequestParam(required = false) String status,
                                                            @RequestParam(required = false) Long equipmentId,
                                                            @RequestParam(required = false) Long applicantId,
                                                            @RequestParam(required = false) String applicantKeyword,
                                                            @RequestParam(required = false) String startDate,
                                                            @RequestParam(required = false) String endDate,
                                                            @RequestParam(required = false) Integer page,
                                                            @RequestParam(required = false) Integer size) {
        return ApiResponse.ok(service.all(AuthContext.require(), status, equipmentId, applicantId, applicantKeyword, startDate, endDate, page, size));
    }

    @GetMapping("/{id}")
    public ApiResponse<Map<String, Object>> detail(@PathVariable long id) {
        return ApiResponse.ok(service.detail(AuthContext.require(), id));
    }

    @GetMapping("/{id}/status-logs")
    public ApiResponse<List<Map<String, Object>>> logs(@PathVariable long id) {
        return ApiResponse.ok(service.statusLogs(AuthContext.require(), id));
    }

    @PostMapping("/{id}/cancel")
    public ApiResponse<Map<String, Object>> cancel(@PathVariable long id, @RequestBody(required = false) Map<String, Object> body) {
        String reason = body == null || body.get("reason") == null ? null : String.valueOf(body.get("reason"));
        return ApiResponse.ok("取消成功", service.cancel(AuthContext.require(), id, reason));
    }

    @PostMapping("/{id}/audit")
    public ApiResponse<Map<String, Object>> audit(@PathVariable long id, @RequestBody Map<String, Object> body) {
        String action = body.get("action") == null ? null : String.valueOf(body.get("action"));
        String comment = body.get("comment") == null ? null : String.valueOf(body.get("comment"));
        return ApiResponse.ok(service.audit(AuthContext.require(), id, action, comment));
    }
}
