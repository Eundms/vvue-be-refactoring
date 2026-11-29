package com.exciting.vvue.common.interceptor;

import com.exciting.vvue.auth.AuthContext;
import com.exciting.vvue.married.MarriedService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
@RequiredArgsConstructor
public class CoupleAccessInterceptor implements HandlerInterceptor {
  private final MarriedService married;

  @Override
  public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
    if ("OPTIONS".equals(request.getMethod())) return true;
    Long user = AuthContext.getUserId();
    if (user != null && married.countByUserId(user) > 0) return true;
    response.setStatus(user == null ? HttpServletResponse.SC_UNAUTHORIZED : HttpServletResponse.SC_FORBIDDEN);
    return false;
  }
}
