package com.labbooking.consumable;

import com.labbooking.auth.AuthContext;
import com.labbooking.common.ApiResponse;
import com.labbooking.common.PageResult;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
public class ConsumableController {
    private final ConsumableService service;

    public ConsumableController(ConsumableService service) {
        this.service = service;
    }

    @GetMapping("/api/consumable-categories")
    public ApiResponse<List<Map<String, Object>>> categories() {
        return ApiResponse.ok(service.categories());
    }

    @GetMapping("/api/consumables")
    public ApiResponse<PageResult<Map<String, Object>>> page(@RequestParam(required = false) String keyword,
                                                             @RequestParam(required = false) Long categoryId,
                                                             @RequestParam(required = false) String status,
                                                             @RequestParam(required = false) Boolean warningOnly,
                                                             @RequestParam(required = false) Integer page,
                                                             @RequestParam(required = false) Integer size) {
        return ApiResponse.ok(service.page(AuthContext.require(), keyword, categoryId, status, warningOnly, page, size));
    }

    @GetMapping("/api/consumables/{id}")
    public ApiResponse<Map<String, Object>> detail(@PathVariable long id) {
        return ApiResponse.ok(service.detail(id));
    }

    @PostMapping("/api/consumables")
    public ResponseEntity<ApiResponse<Map<String, Object>>> create(@RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(service.create(AuthContext.require(), body)));
    }

    @PutMapping("/api/consumables/{id}")
    public ApiResponse<Map<String, Object>> update(@PathVariable long id, @RequestBody Map<String, Object> body) {
        return ApiResponse.ok(service.update(AuthContext.require(), id, body));
    }

    @PutMapping("/api/consumables/{id}/status")
    public ApiResponse<Void> status(@PathVariable long id, @RequestBody Map<String, Object> body) {
        service.updateStatus(AuthContext.require(), id, body.get("status") == null ? null : String.valueOf(body.get("status")));
        return ApiResponse.okMessage("成功");
    }

    @DeleteMapping("/api/consumables/{id}")
    public ApiResponse<Void> delete(@PathVariable long id) {
        service.delete(AuthContext.require(), id);
        return ApiResponse.okMessage("删除成功");
    }
}
