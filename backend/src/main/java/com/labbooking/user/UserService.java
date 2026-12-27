package com.labbooking.user;

import com.labbooking.auth.AuthService;
import com.labbooking.auth.LoginUser;
import com.labbooking.auth.TokenService;
import com.labbooking.common.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.util.*;

@Service
public class UserService {
    private final UserRepository repo;
    private final AuthService authService;
    private final TokenService tokenService;

    public UserService(UserRepository repo, AuthService authService, TokenService tokenService) {
        this.repo = repo;
        this.authService = authService;
        this.tokenService = tokenService;
    }

    public List<Map<String, Object>> departments() {
        List<Map<String, Object>> rows = repo.listDepartments();
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> r : rows) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", r.get("id"));
            m.put("deptCode", r.get("dept_code"));
            m.put("deptName", r.get("dept_name"));
            out.add(m);
        }
        return out;
    }

    public List<Map<String, Object>> options(LoginUser user, String keyword, String roleCode) {
        authService.requireAdmin(user);
        if (roleCode != null && !roleCode.isBlank()
                && !RoleCodes.STUDENT.equals(roleCode) && !RoleCodes.TEACHER.equals(roleCode)) {
            throw new BizException(HttpStatus.BAD_REQUEST, ErrorCodes.BAD_REQUEST, "roleCode 只能是 STUDENT 或 TEACHER");
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> r : repo.options(keyword, roleCode)) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", r.get("id"));
            m.put("username", r.get("username"));
            m.put("userNo", r.get("user_no"));
            m.put("realName", r.get("real_name"));
            m.put("roleCode", r.get("role_code"));
            out.add(m);
        }
        return out;
    }

    public PageResult<Map<String, Object>> page(LoginUser user, String keyword, String roleCode, String status,
                                                Long departmentId, Integer page, Integer size) {
        authService.requireAdmin(user);
        int p = PageParams.page(page);
        int s = PageParams.size(size);
        long total = repo.countUsers(keyword, roleCode, status, departmentId);
        List<Map<String, Object>> list = new ArrayList<>();
        for (Map<String, Object> r : repo.pageUsers(keyword, roleCode, status, departmentId, PageParams.offset(p, s), s)) {
            list.add(toUserVo(r, false));
        }
        return new PageResult<>(list, total, p, s);
    }

    public Map<String, Object> detail(LoginUser user, long id) {
        authService.requireAdmin(user);
        Map<String, Object> r = repo.findUserDetail(id);
        if (r == null) throw new BizException(HttpStatus.NOT_FOUND, ErrorCodes.NOT_FOUND, "用户不存在");
        return toUserVo(r, true);
    }

    @Transactional
    public Map<String, Object> create(LoginUser admin, Map<String, Object> body) {
        authService.requireAdmin(admin);
        String username = str(body, "username", true);
        String password = str(body, "password", true);
        String realName = str(body, "realName", true);
        String roleCode = str(body, "roleCode", true);
        String userNo = blank(str(body, "userNo", false));
        Long departmentId = longOrNull(body.get("departmentId"));
        String phone = blank(str(body, "phone", false));
        String email = blank(str(body, "email", false));
        authService.validatePassword(password);
        if (!Set.of(RoleCodes.STUDENT, RoleCodes.TEACHER, RoleCodes.LAB_ADMIN).contains(roleCode)) {
            throw new BizException(HttpStatus.BAD_REQUEST, ErrorCodes.BAD_REQUEST, "roleCode 不合法");
        }
        if (repo.usernameExists(username, null)) {
            throw new BizException(HttpStatus.CONFLICT, ErrorCodes.USERNAME_EXISTS, "登录账号已存在");
        }
        if (repo.userNoExists(userNo, null)) {
            throw new BizException(HttpStatus.CONFLICT, ErrorCodes.USER_NO_EXISTS, "学号或工号已存在");
        }
        if (!repo.departmentExists(departmentId)) {
            throw new BizException(HttpStatus.NOT_FOUND, ErrorCodes.NOT_FOUND, "院系不存在");
        }
        Long roleId = repo.findRoleId(roleCode);
        long id = repo.insertUser(username, userNo, authService.encode(password), realName, roleId, departmentId, phone, email);
        return detail(admin, id);
    }

    @Transactional
    public Map<String, Object> update(LoginUser admin, long id, Map<String, Object> body) {
        authService.requireAdmin(admin);
        if (repo.findById(id) == null) throw new BizException(HttpStatus.NOT_FOUND, ErrorCodes.NOT_FOUND, "用户不存在");
        String realName = str(body, "realName", true);
        String userNo = blank(str(body, "userNo", false));
        Long departmentId = longOrNull(body.get("departmentId"));
        String phone = blank(str(body, "phone", false));
        String email = blank(str(body, "email", false));
        if (repo.userNoExists(userNo, id)) {
            throw new BizException(HttpStatus.CONFLICT, ErrorCodes.USER_NO_EXISTS, "学号或工号已存在");
        }
        if (!repo.departmentExists(departmentId)) {
            throw new BizException(HttpStatus.NOT_FOUND, ErrorCodes.NOT_FOUND, "院系不存在");
        }
        repo.updateBasic(id, realName, userNo, departmentId, phone, email);
        return detail(admin, id);
    }

    @Transactional
    public void updateStatus(LoginUser admin, long id, String status) {
        authService.requireAdmin(admin);
        if (!"ACTIVE".equals(status) && !"DISABLED".equals(status)) {
            throw new BizException(HttpStatus.BAD_REQUEST, ErrorCodes.BAD_REQUEST, "状态取值不合法");
        }
        if (repo.findById(id) == null) throw new BizException(HttpStatus.NOT_FOUND, ErrorCodes.NOT_FOUND, "用户不存在");
        if (id == admin.getId() && "DISABLED".equals(status)) {
            throw new BizException(HttpStatus.CONFLICT, ErrorCodes.CANNOT_DISABLE_SELF, "不能停用自己的账号");
        }
        repo.updateStatus(id, status);
        if ("DISABLED".equals(status)) {
            tokenService.invalidateUser(id);
        }
    }

    @Transactional
    public void resetPassword(LoginUser admin, long id, String newPassword) {
        authService.requireAdmin(admin);
        if (repo.findById(id) == null) throw new BizException(HttpStatus.NOT_FOUND, ErrorCodes.NOT_FOUND, "用户不存在");
        authService.validatePassword(newPassword);
        repo.updatePasswordHash(id, authService.encode(newPassword));
        tokenService.invalidateUser(id);
    }

    private Map<String, Object> toUserVo(Map<String, Object> r, boolean withUpdated) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", r.get("id"));
        m.put("username", r.get("username"));
        m.put("userNo", r.get("user_no"));
        m.put("realName", r.get("real_name"));
        m.put("roleCode", r.get("role_code"));
        m.put("roleName", r.get("role_name"));
        m.put("departmentId", r.get("department_id"));
        m.put("departmentName", r.get("department_name"));
        m.put("phone", r.get("phone"));
        m.put("email", r.get("email"));
        m.put("status", r.get("status"));
        m.put("createdAt", ts(r.get("created_at")));
        if (withUpdated) m.put("updatedAt", ts(r.get("updated_at")));
        return m;
    }

    private static String ts(Object o) {
        if (o == null) return null;
        if (o instanceof Timestamp t) return t.toLocalDateTime().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        return String.valueOf(o);
    }

    private static String str(Map<String, Object> body, String key, boolean required) {
        Object v = body.get(key);
        if (v == null || String.valueOf(v).isBlank()) {
            if (required) throw new BizException(HttpStatus.BAD_REQUEST, ErrorCodes.BAD_REQUEST, key + " 不能为空");
            return null;
        }
        return String.valueOf(v).trim();
    }

    private static String blank(String s) { return s == null || s.isBlank() ? null : s; }

    private static Long longOrNull(Object o) {
        if (o == null || String.valueOf(o).isBlank()) return null;
        return Long.valueOf(String.valueOf(o));
    }
}
