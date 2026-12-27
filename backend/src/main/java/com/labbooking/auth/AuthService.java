package com.labbooking.auth;

import com.labbooking.common.BizException;
import com.labbooking.common.ErrorCodes;
import com.labbooking.common.RoleCodes;
import com.labbooking.user.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class AuthService {
    private final UserRepository userRepository;
    private final TokenService tokenService;
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

    public AuthService(UserRepository userRepository, TokenService tokenService) {
        this.userRepository = userRepository;
        this.tokenService = tokenService;
    }

    public Map<String, Object> login(String username, String password) {
        if (username == null || username.isBlank() || password == null || password.isBlank()) {
            throw new BizException(HttpStatus.BAD_REQUEST, ErrorCodes.BAD_REQUEST, "账号和密码不能为空");
        }
        Map<String, Object> row = userRepository.findAuthRowByUsername(username.trim());
        if (row == null) {
            throw new BizException(HttpStatus.UNAUTHORIZED, ErrorCodes.LOGIN_FAILED, "账号或密码错误");
        }
        String hash = String.valueOf(row.get("password_hash"));
        if (hash.startsWith("{DEMO}") || !encoder.matches(password, hash)) {
            throw new BizException(HttpStatus.UNAUTHORIZED, ErrorCodes.LOGIN_FAILED, "账号或密码错误");
        }
        if (!"ACTIVE".equals(String.valueOf(row.get("status")))) {
            throw new BizException(HttpStatus.UNAUTHORIZED, ErrorCodes.ACCOUNT_DISABLED, "账号已停用，请联系管理员");
        }
        long id = ((Number) row.get("id")).longValue();
        String roleCode = String.valueOf(row.get("role_code"));
        String token = tokenService.issue(id);
        Map<String, Object> user = new HashMap<>();
        user.put("id", id);
        user.put("username", row.get("username"));
        user.put("realName", row.get("real_name"));
        user.put("roleCode", roleCode);
        user.put("roleName", row.get("role_name"));
        Map<String, Object> data = new HashMap<>();
        data.put("token", token);
        data.put("tokenType", "Bearer");
        data.put("expiresIn", tokenService.ttlSeconds());
        data.put("user", user);
        data.put("permissions", userRepository.listPermissions(roleCode));
        return data;
    }

    public void logout(String token) {
        tokenService.invalidate(token);
    }

    public Map<String, Object> me(LoginUser current) {
        Map<String, Object> detail = userRepository.findUserDetail(current.getId());
        if (detail == null) {
            throw new BizException(HttpStatus.UNAUTHORIZED, ErrorCodes.UNAUTHORIZED, "未登录或登录凭证无效");
        }
        Map<String, Object> data = new HashMap<>();
        data.put("id", detail.get("id"));
        data.put("username", detail.get("username"));
        data.put("userNo", detail.get("user_no"));
        data.put("realName", detail.get("real_name"));
        data.put("roleCode", detail.get("role_code"));
        data.put("roleName", detail.get("role_name"));
        data.put("departmentId", detail.get("department_id"));
        data.put("departmentName", detail.get("department_name"));
        data.put("phone", detail.get("phone"));
        data.put("email", detail.get("email"));
        data.put("permissions", userRepository.listPermissions(String.valueOf(detail.get("role_code"))));
        return data;
    }

    @Transactional
    public void changePassword(LoginUser current, String oldPassword, String newPassword) {
        validatePassword(newPassword);
        String hash = userRepository.getPasswordHash(current.getId());
        if (hash == null || !encoder.matches(oldPassword, hash)) {
            throw new BizException(HttpStatus.CONFLICT, ErrorCodes.OLD_PASSWORD_WRONG, "原密码错误");
        }
        userRepository.updatePasswordHash(current.getId(), encoder.encode(newPassword));
        tokenService.invalidateUser(current.getId());
    }

    public void validatePassword(String password) {
        if (password == null || password.length() < 6 || password.length() > 32) {
            throw new BizException(HttpStatus.BAD_REQUEST, ErrorCodes.PASSWORD_INVALID, "新密码长度须为 6～32 位");
        }
    }

    public String encode(String raw) {
        return encoder.encode(raw);
    }

    public void requireAdmin(LoginUser user) {
        if (!user.isAdmin()) {
            throw new BizException(HttpStatus.FORBIDDEN, ErrorCodes.FORBIDDEN, "无权执行该操作");
        }
    }

    public void requireRoles(LoginUser user, String... roles) {
        for (String r : roles) {
            if (r.equals(user.getRoleCode())) return;
        }
        throw new BizException(HttpStatus.FORBIDDEN, ErrorCodes.FORBIDDEN, "无权执行该操作");
    }

    public void requireApplicant(LoginUser user) {
        if (!user.isApplicant()) {
            throw new BizException(HttpStatus.FORBIDDEN, ErrorCodes.FORBIDDEN, "无权执行该操作");
        }
    }

    public void requireStats(LoginUser user) {
        if (!(user.isAdmin() || user.isTeacher())) {
            throw new BizException(HttpStatus.FORBIDDEN, ErrorCodes.FORBIDDEN, "无权查看统计");
        }
    }
}
