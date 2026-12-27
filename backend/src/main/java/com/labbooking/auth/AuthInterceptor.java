package com.labbooking.auth;

import com.labbooking.common.BizException;
import com.labbooking.common.ErrorCodes;
import com.labbooking.user.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class AuthInterceptor implements HandlerInterceptor {
    private final TokenService tokenService;
    private final UserRepository userRepository;

    public AuthInterceptor(TokenService tokenService, UserRepository userRepository) {
        this.tokenService = tokenService;
        this.userRepository = userRepository;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        String path = request.getRequestURI();
        if ("/api/auth/login".equals(path) && "POST".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        String header = request.getHeader("Authorization");
        String token = null;
        if (header != null && header.startsWith("Bearer ")) {
            token = header.substring(7).trim();
        }
        Long userId = tokenService.resolve(token);
        if (userId == null) {
            throw new BizException(HttpStatus.UNAUTHORIZED, ErrorCodes.TOKEN_INVALID, "登录凭证已失效，请重新登录");
        }
        LoginUser user = userRepository.findLoginUser(userId);
        if (user == null) {
            tokenService.invalidate(token);
            throw new BizException(HttpStatus.UNAUTHORIZED, ErrorCodes.UNAUTHORIZED, "未登录或登录凭证无效");
        }
        if (!"ACTIVE".equals(user.getStatus())) {
            tokenService.invalidateUser(userId);
            throw new BizException(HttpStatus.UNAUTHORIZED, ErrorCodes.ACCOUNT_DISABLED, "账号已停用，请联系管理员");
        }
        AuthContext.set(user);
        request.setAttribute("AUTH_TOKEN", token);
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        AuthContext.clear();
    }
}
