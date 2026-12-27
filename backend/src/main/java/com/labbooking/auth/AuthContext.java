package com.labbooking.auth;

public final class AuthContext {
    private static final ThreadLocal<LoginUser> HOLDER = new ThreadLocal<>();

    private AuthContext() {}

    public static void set(LoginUser user) { HOLDER.set(user); }
    public static LoginUser get() { return HOLDER.get(); }
    public static LoginUser require() {
        LoginUser u = HOLDER.get();
        if (u == null) {
            throw new com.labbooking.common.BizException(
                    org.springframework.http.HttpStatus.UNAUTHORIZED,
                    com.labbooking.common.ErrorCodes.UNAUTHORIZED,
                    "未登录或登录凭证无效");
        }
        return u;
    }
    public static void clear() { HOLDER.remove(); }
}
