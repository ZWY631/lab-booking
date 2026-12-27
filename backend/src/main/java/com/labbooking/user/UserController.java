package com.labbooking.user;

import com.labbooking.auth.AuthContext;
import com.labbooking.common.ApiResponse;
import com.labbooking.common.PageResult;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
public class UserController {
    private final UserService userService;
    private final LabQueryService labQueryService;

    public UserController(UserService userService, LabQueryService labQueryService) {
        this.userService = userService;
        this.labQueryService = labQueryService;
    }

    @GetMapping("/api/departments")
    public ApiResponse<List<Map<String, Object>>> departments() {
        return ApiResponse.ok(userService.departments());
    }

    @GetMapping("/api/laboratories")
    public ApiResponse<List<Map<String, Object>>> laboratories(@RequestParam(required = false) String status) {
        return ApiResponse.ok(labQueryService.laboratories(status));
    }

    @GetMapping("/api/users/options")
    public ApiResponse<List<Map<String, Object>>> options(@RequestParam(required = false) String keyword,
                                                          @RequestParam(required = false) String roleCode) {
        return ApiResponse.ok(userService.options(AuthContext.require(), keyword, roleCode));
    }

    @GetMapping("/api/users")
    public ApiResponse<PageResult<Map<String, Object>>> page(@RequestParam(required = false) String keyword,
                                                             @RequestParam(required = false) String roleCode,
                                                             @RequestParam(required = false) String status,
                                                             @RequestParam(required = false) Long departmentId,
                                                             @RequestParam(required = false) Integer page,
                                                             @RequestParam(required = false) Integer size) {
        return ApiResponse.ok(userService.page(AuthContext.require(), keyword, roleCode, status, departmentId, page, size));
    }

    @GetMapping("/api/users/{id}")
    public ApiResponse<Map<String, Object>> detail(@PathVariable long id) {
        return ApiResponse.ok(userService.detail(AuthContext.require(), id));
    }

    @PostMapping("/api/users")
    public ResponseEntity<ApiResponse<Map<String, Object>>> create(@RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(userService.create(AuthContext.require(), body)));
    }

    @PutMapping("/api/users/{id}")
    public ApiResponse<Map<String, Object>> update(@PathVariable long id, @RequestBody Map<String, Object> body) {
        return ApiResponse.ok(userService.update(AuthContext.require(), id, body));
    }

    @PutMapping("/api/users/{id}/status")
    public ApiResponse<Void> status(@PathVariable long id, @RequestBody Map<String, Object> body) {
        userService.updateStatus(AuthContext.require(), id, body.get("status") == null ? null : String.valueOf(body.get("status")));
        return ApiResponse.okMessage("成功");
    }

    @PutMapping("/api/users/{id}/password")
    public ApiResponse<Void> resetPassword(@PathVariable long id, @RequestBody Map<String, Object> body) {
        userService.resetPassword(AuthContext.require(), id, body.get("newPassword") == null ? null : String.valueOf(body.get("newPassword")));
        return ApiResponse.okMessage("密码已重置");
    }
}
