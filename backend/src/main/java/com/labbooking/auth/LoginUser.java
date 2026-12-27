package com.labbooking.auth;

import java.util.List;

public class LoginUser {
    private long id;
    private String username;
    private String realName;
    private String roleCode;
    private String roleName;
    private String status;
    private List<String> permissions;

    public long getId() { return id; }
    public void setId(long id) { this.id = id; }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public String getRealName() { return realName; }
    public void setRealName(String realName) { this.realName = realName; }
    public String getRoleCode() { return roleCode; }
    public void setRoleCode(String roleCode) { this.roleCode = roleCode; }
    public String getRoleName() { return roleName; }
    public void setRoleName(String roleName) { this.roleName = roleName; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public List<String> getPermissions() { return permissions; }
    public void setPermissions(List<String> permissions) { this.permissions = permissions; }

    public boolean isAdmin() { return "LAB_ADMIN".equals(roleCode); }
    public boolean isTeacher() { return "TEACHER".equals(roleCode); }
    public boolean isStudent() { return "STUDENT".equals(roleCode); }
    public boolean isApplicant() { return isStudent() || isTeacher(); }
}
