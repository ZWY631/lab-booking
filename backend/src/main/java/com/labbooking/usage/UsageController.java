package com.labbooking.usage;

import com.labbooking.auth.AuthContext;
import com.labbooking.common.ApiResponse;
import com.labbooking.common.PageResult;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
public class UsageController {
    private final UsageService service;

    public UsageController(UsageService service) {
        this.service = service;
    }

    @PostMapping("/api/reservations/{id}/usage/start")
    public ResponseEntity<ApiResponse<Map<String, Object>>> start(@PathVariable("id") long id,
                                                                  @RequestBody(required = false) Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(service.start(AuthContext.require(), id, body == null ? Map.of() : body)));
    }

    @PostMapping("/api/reservations/{id}/usage/finish")
    public ApiResponse<Map<String, Object>> finish(@PathVariable("id") long id,
                                                   @RequestBody(required = false) Map<String, Object> body) {
        return ApiResponse.ok(service.finish(AuthContext.require(), id, body == null ? Map.of() : body));
    }

    @PostMapping("/api/reservations/{id}/no-show")
    public ApiResponse<Map<String, Object>> noShow(@PathVariable("id") long id,
                                                   @RequestBody(required = false) Map<String, Object> body) {
        String note = body == null || body.get("note") == null ? null : String.valueOf(body.get("note"));
        return ApiResponse.ok(service.noShow(AuthContext.require(), id, note));
    }

    @GetMapping("/api/usage-records")
    public ApiResponse<PageResult<Map<String, Object>>> page(@RequestParam(required = false) Long equipmentId,
                                                             @RequestParam(required = false) Long actualUserId,
                                                             @RequestParam(required = false) String startDate,
                                                             @RequestParam(required = false) String endDate,
                                                             @RequestParam(required = false) Boolean finished,
                                                             @RequestParam(required = false) Integer page,
                                                             @RequestParam(required = false) Integer size) {
        return ApiResponse.ok(service.page(AuthContext.require(), equipmentId, actualUserId, startDate, endDate, finished, page, size));
    }

    @GetMapping("/api/usage-records/{id}")
    public ApiResponse<Map<String, Object>> detail(@PathVariable long id) {
        return ApiResponse.ok(service.detail(AuthContext.require(), id));
    }
}
