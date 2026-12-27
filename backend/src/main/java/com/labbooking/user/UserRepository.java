package com.labbooking.user;

import com.labbooking.auth.LoginUser;
import com.labbooking.support.SqlHelper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Repository
public class UserRepository {
    private final JdbcTemplate jdbc;

    public UserRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private static final RowMapper<LoginUser> LOGIN_MAPPER = (rs, i) -> {
        LoginUser u = new LoginUser();
        u.setId(rs.getLong("id"));
        u.setUsername(rs.getString("username"));
        u.setRealName(rs.getString("real_name"));
        u.setRoleCode(rs.getString("role_code"));
        u.setRoleName(rs.getString("role_name"));
        u.setStatus(rs.getString("status"));
        return u;
    };

    public LoginUser findLoginUser(long id) {
        List<LoginUser> list = jdbc.query("""
                SELECT u.id, u.username, u.real_name, u.status, r.role_code, r.role_name
                  FROM sys_user u JOIN sys_role r ON r.id = u.role_id
                 WHERE u.id = ?
                """, LOGIN_MAPPER, id);
        if (list.isEmpty()) return null;
        LoginUser u = list.get(0);
        u.setPermissions(listPermissions(u.getRoleCode()));
        return u;
    }

    public Map<String, Object> findAuthRowByUsername(String username) {
        List<Map<String, Object>> list = jdbc.queryForList("""
                SELECT u.id, u.username, u.password_hash, u.real_name, u.status, r.role_code, r.role_name
                  FROM sys_user u JOIN sys_role r ON r.id = u.role_id
                 WHERE u.username = ?
                """, username);
        return list.isEmpty() ? null : list.get(0);
    }

    public List<String> listPermissions(String roleCode) {
        return jdbc.queryForList("""
                SELECT p.perm_code
                  FROM sys_role r
                  JOIN sys_role_permission rp ON rp.role_id = r.id
                  JOIN sys_permission p ON p.id = rp.permission_id
                 WHERE r.role_code = ?
                 ORDER BY p.perm_code
                """, String.class, roleCode);
    }

    public void updatePasswordHash(long userId, String hash) {
        jdbc.update("UPDATE sys_user SET password_hash = ? WHERE id = ?", hash, userId);
    }

    public String getPasswordHash(long userId) {
        List<String> list = jdbc.queryForList("SELECT password_hash FROM sys_user WHERE id = ?", String.class, userId);
        return list.isEmpty() ? null : list.get(0);
    }

    public List<Map<String, Object>> listDemoPlaceholderUsers() {
        return jdbc.queryForList("SELECT id, username, password_hash FROM sys_user WHERE password_hash LIKE '{DEMO}%'");
    }

    public Long findRoleId(String roleCode) {
        List<Long> list = jdbc.queryForList("SELECT id FROM sys_role WHERE role_code = ?", Long.class, roleCode);
        return list.isEmpty() ? null : list.get(0);
    }

    public boolean usernameExists(String username, Long excludeId) {
        if (excludeId == null) {
            Integer c = jdbc.queryForObject("SELECT COUNT(*) FROM sys_user WHERE username = ?", Integer.class, username);
            return c != null && c > 0;
        }
        Integer c = jdbc.queryForObject("SELECT COUNT(*) FROM sys_user WHERE username = ? AND id <> ?", Integer.class, username, excludeId);
        return c != null && c > 0;
    }

    public boolean userNoExists(String userNo, Long excludeId) {
        if (userNo == null || userNo.isBlank()) return false;
        if (excludeId == null) {
            Integer c = jdbc.queryForObject("SELECT COUNT(*) FROM sys_user WHERE user_no = ?", Integer.class, userNo);
            return c != null && c > 0;
        }
        Integer c = jdbc.queryForObject("SELECT COUNT(*) FROM sys_user WHERE user_no = ? AND id <> ?", Integer.class, userNo, excludeId);
        return c != null && c > 0;
    }

    public boolean departmentExists(Long id) {
        if (id == null) return true;
        Integer c = jdbc.queryForObject("SELECT COUNT(*) FROM department WHERE id = ?", Integer.class, id);
        return c != null && c > 0;
    }

    public long insertUser(String username, String userNo, String hash, String realName, long roleId,
                           Long departmentId, String phone, String email) {
        jdbc.update("""
                INSERT INTO sys_user (username, user_no, password_hash, real_name, role_id, department_id, phone, email, status)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'ACTIVE')
                """, username, userNo, hash, realName, roleId, departmentId, phone, email);
        return jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    public Map<String, Object> findUserDetail(long id) {
        List<Map<String, Object>> list = jdbc.queryForList("""
                SELECT u.id, u.username, u.user_no, u.real_name, u.phone, u.email, u.status,
                       u.department_id, d.dept_name AS department_name,
                       r.role_code, r.role_name, u.created_at, u.updated_at
                  FROM sys_user u
                  JOIN sys_role r ON r.id = u.role_id
                  LEFT JOIN department d ON d.id = u.department_id
                 WHERE u.id = ?
                """, id);
        return list.isEmpty() ? null : list.get(0);
    }

    public int updateBasic(long id, String realName, String userNo, Long departmentId, String phone, String email) {
        return jdbc.update("""
                UPDATE sys_user SET real_name = ?, user_no = ?, department_id = ?, phone = ?, email = ?
                 WHERE id = ?
                """, realName, userNo, departmentId, phone, email, id);
    }

    public int updateStatus(long id, String status) {
        return jdbc.update("UPDATE sys_user SET status = ? WHERE id = ?", status, id);
    }

    public long countUsers(String keyword, String roleCode, String status, Long departmentId) {
        StringBuilder sql = new StringBuilder("""
                SELECT COUNT(*) FROM sys_user u JOIN sys_role r ON r.id = u.role_id WHERE 1=1
                """);
        List<Object> args = new ArrayList<>();
        appendUserFilters(sql, args, keyword, roleCode, status, departmentId);
        Long c = jdbc.queryForObject(sql.toString(), Long.class, args.toArray());
        return c == null ? 0 : c;
    }

    public List<Map<String, Object>> pageUsers(String keyword, String roleCode, String status, Long departmentId, int offset, int size) {
        StringBuilder sql = new StringBuilder("""
                SELECT u.id, u.username, u.user_no, u.real_name, u.phone, u.email, u.status,
                       u.department_id, d.dept_name AS department_name,
                       r.role_code, r.role_name, u.created_at
                  FROM sys_user u
                  JOIN sys_role r ON r.id = u.role_id
                  LEFT JOIN department d ON d.id = u.department_id
                 WHERE 1=1
                """);
        List<Object> args = new ArrayList<>();
        appendUserFilters(sql, args, keyword, roleCode, status, departmentId);
        sql.append(" ORDER BY u.id LIMIT ? OFFSET ?");
        args.add(size);
        args.add(offset);
        return jdbc.queryForList(sql.toString(), args.toArray());
    }

    public List<Map<String, Object>> options(String keyword, String roleCode) {
        StringBuilder sql = new StringBuilder("""
                SELECT u.id, u.username, u.user_no, u.real_name, r.role_code
                  FROM sys_user u JOIN sys_role r ON r.id = u.role_id
                 WHERE u.status = 'ACTIVE' AND r.role_code IN ('STUDENT', 'TEACHER')
                """);
        List<Object> args = new ArrayList<>();
        if (roleCode != null && !roleCode.isBlank()) {
            sql.append(" AND r.role_code = ?");
            args.add(roleCode);
        }
        if (keyword != null && !keyword.isBlank()) {
            sql.append(" AND (u.username LIKE ? OR u.real_name LIKE ? OR IFNULL(u.user_no,'') LIKE ?)");
            String k = "%" + keyword.trim() + "%";
            args.add(k); args.add(k); args.add(k);
        }
        sql.append(" ORDER BY u.id LIMIT 100");
        return jdbc.queryForList(sql.toString(), args.toArray());
    }

    public Map<String, Object> findById(long id) {
        List<Map<String, Object>> list = jdbc.queryForList("""
                SELECT u.id, u.username, u.user_no, u.real_name, u.status, r.role_code
                  FROM sys_user u JOIN sys_role r ON r.id = u.role_id WHERE u.id = ?
                """, id);
        return list.isEmpty() ? null : list.get(0);
    }

    public List<Map<String, Object>> listDepartments() {
        return jdbc.queryForList("SELECT id, dept_code, dept_name FROM department ORDER BY id");
    }

    private void appendUserFilters(StringBuilder sql, List<Object> args, String keyword, String roleCode, String status, Long departmentId) {
        if (keyword != null && !keyword.isBlank()) {
            sql.append(" AND (u.username LIKE ? OR u.real_name LIKE ? OR IFNULL(u.user_no,'') LIKE ?)");
            String k = "%" + keyword.trim() + "%";
            args.add(k); args.add(k); args.add(k);
        }
        if (roleCode != null && !roleCode.isBlank()) {
            sql.append(" AND r.role_code = ?");
            args.add(roleCode);
        }
        if (status != null && !status.isBlank()) {
            sql.append(" AND u.status = ?");
            args.add(status);
        }
        if (departmentId != null) {
            sql.append(" AND u.department_id = ?");
            args.add(departmentId);
        }
    }
}
