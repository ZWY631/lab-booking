package com.labbooking.auth;

import com.labbooking.common.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    public static class LoginRequest {
        @NotBlank
        public String username;
        @NotBlank
        public String password;
    }

    public static class PasswordRequest {
        public String oldPassword;
        public String newPassword;
    }

    @PostMapping("/login")
    public ResponseEntity<ApiResponse<Map<String, Object>>> login(@RequestBody LoginRequest req) {
        Map<String, Object> data = authService.login(req.username, req.password);
        return ResponseEntity.ok(ApiResponse.ok("登录成功", data));
    }

    @PostMapping("/logout")
    public ApiResponse<Void> logout(HttpServletRequest request) {
        Object token = request.getAttribute("AUTH_TOKEN");
        authService.logout(token == null ? null : String.valueOf(token));
        return ApiResponse.okMessage("已退出登录");
    }

    @GetMapping("/me")
    public ApiResponse<Map<String, Object>> me() {
        return ApiResponse.ok(authService.me(AuthContext.require()));
    }

    @PutMapping("/password")
    public ApiResponse<Void> password(@RequestBody PasswordRequest req) {
        authService.changePassword(AuthContext.require(), req.oldPassword, req.newPassword);
        return ApiResponse.okMessage("密码修改成功");
    }
}
