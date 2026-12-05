package com.exciting.vvue.common.interceptor;

import com.exciting.vvue.auth.AuthContext;
import com.exciting.vvue.auth.jwt.exception.InvalidTokenException;
import com.exciting.vvue.auth.jwt.util.JwtUtil;
import com.exciting.vvue.common.annotation.NoAuth;
import com.exciting.vvue.user.UserService;
import com.exciting.vvue.common.exception.ErrorCode;
import com.exciting.vvue.common.exception.VvueException;
import io.jsonwebtoken.JwtException;
import java.lang.reflect.Method;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.AsyncHandlerInterceptor;

@Slf4j
@Component
public class AccessTokenInterceptor implements AsyncHandlerInterceptor {

  private final JwtUtil jwtUtil;
  private final UserService userService;

  public AccessTokenInterceptor(JwtUtil jwtUtil, UserService userService) {
    this.jwtUtil = jwtUtil;
    this.userService = userService;
  }

  @Override
  public boolean preHandle(HttpServletRequest request, HttpServletResponse response,
      Object handler) {

    if (isPreflightRequest(request) || isNoAuthAnnotated(handler)) {
      return true;
    }

    String token = resolveToken(request);
    Long userId;
    AuthContext.clear();
    try {
      validateToken(token);
      userId = Long.valueOf(jwtUtil.getClaimBy(token, "id"));
    } catch (Exception e) {
      response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
      return false;
    }
    if (!userService.existsById(userId)) {
      response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
      return false;
    }
    AuthContext.setUserId(userId);

    return true;
  }

  @Override
  public void afterConcurrentHandlingStarted(HttpServletRequest request, HttpServletResponse response, Object handler) {
    AuthContext.clear();
  }

  @Override
  public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
      Object handler,
      Exception ex) throws Exception {
    // 요청 처리 후 ThreadLocal 정리
    AuthContext.clear();
  }

  private boolean isPreflightRequest(HttpServletRequest request) {
    return HttpMethod.OPTIONS.name().equalsIgnoreCase(request.getMethod());
  }

  private boolean isNoAuthAnnotated(Object handler) {
    if (handler instanceof HandlerMethod handlerMethod) {
      Method method = handlerMethod.getMethod();
      log.info("No Auth Added?");
      log.info(method.getName());
      return method.isAnnotationPresent(NoAuth.class);
    }
    return false;
  }

  private String resolveToken(HttpServletRequest request) {
    String bearerToken = request.getHeader("Authorization");
    if (bearerToken != null && bearerToken.startsWith("Bearer ")) {
      return bearerToken.substring(7);
    }
    return null;
  }

  private void validateToken(String token) {
    if (token == null || token.isBlank()) {
      log.info("validateToken : No Token provided");
      throw new InvalidTokenException("Token Not Provided");
    }

    try {
      if (!jwtUtil.validateToken(token) || !"access-token".equals(jwtUtil.extractSubject(token))) {

        throw new InvalidTokenException("Token is Invalid");
      }

    } catch (JwtException e) {
      log.debug("JWT validation rejected");
      throw new InvalidTokenException("Exception Occur Validate Token");
    }
  }

}
