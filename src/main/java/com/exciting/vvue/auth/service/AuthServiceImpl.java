package com.exciting.vvue.auth.service;

import com.exciting.vvue.auth.AuthService;
import com.exciting.vvue.auth.jwt.util.JwtUtil;
import com.exciting.vvue.user.model.User;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {
  private final JwtUtil jwtUtil;
  @Value("${jwt.access-token-expiration}") private long expiration;

  @Override
  public String accessToken(User user) {
    return jwtUtil.generateToken("access-token", Map.of("id", user.getId()), expiration);
  }
}
