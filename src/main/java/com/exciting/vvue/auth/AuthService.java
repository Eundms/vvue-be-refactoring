package com.exciting.vvue.auth;

import com.exciting.vvue.user.model.User;

public interface AuthService {
  String accessToken(User user);
}
