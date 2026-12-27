package com.labbooking.equipment;

import com.labbooking.auth.AuthContext;
import com.labbooking.common.ApiResponse;
import com.labbooking.common.PageResult;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/equipment")
public class EquipmentController {
    private final EquipmentService service;

    public EquipmentController(EquipmentService service) {
        this.service = service;
    }

    @GetMapping
    public ApiResponse<PageResult<Map<String, Object>>> page(@RequestParam(required = false) String keyword,
                                                             @RequestParam(required = false) Long labId,
                                                             @RequestParam(required = false) String status,
                                                             @RequestParam(required = false) Integer page,
                                                             @RequestParam(required = false) Integer size) {
        return ApiResponse.ok(service.page(AuthContext.require(), keyword, labId, status, page, size));
    }

    @GetMapping("/{id}")
    public ApiResponse<Map<String, Object>> detail(@PathVariable long id) {
        return ApiResponse.ok(service.detail(id));
    }

    @GetMapping("/{id}/occupancy")
    public ApiResponse<Map<String, Object>> occupancy(@PathVariable long id, @RequestParam String date) {
        return ApiResponse.ok(service.occupancy(AuthContext.require(), id, date));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<Map<String, Object>>> create(@RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(service.create(AuthContext.require(), body)));
    }

    @PutMapping("/{id}")
    public ApiResponse<Map<String, Object>> update(@PathVariable long id, @RequestBody Map<String, Object> body) {
        return ApiResponse.ok(service.update(AuthContext.require(), id, body));
    }

    @PutMapping("/{id}/status")
    public ApiResponse<Map<String, Object>> status(@PathVariable long id, @RequestBody Map<String, Object> body) {
        return ApiResponse.ok(service.updateStatus(AuthContext.require(), id, body.get("status") == null ? null : String.valueOf(body.get("status"))));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable long id) {
        service.delete(AuthContext.require(), id);
        return ApiResponse.okMessage("删除成功");
    }
}
