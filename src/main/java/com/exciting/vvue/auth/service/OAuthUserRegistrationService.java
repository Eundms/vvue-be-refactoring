package com.exciting.vvue.auth.service;

import com.exciting.vvue.auth.model.OAuthUserInfo;
import com.exciting.vvue.user.model.User;
import com.exciting.vvue.user.service.UserRepository;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class OAuthUserRegistrationService {

  private final UserRepository userRepository;

  public User requireExisting(OAuthUserInfo identity, long userId) {
    return userRepository.findByProviderAndProviderId(identity.getProvider(), identity.getProviderId())
        .filter(user -> user.getId() == userId)
        .orElseThrow(() -> new com.exciting.vvue.common.exception.VvueException(
            com.exciting.vvue.common.exception.ErrorCode.UNAUTHORIZED_USER, "세션이 종료되었습니다."));
  }

  public User registerIfNotExists(OAuthUserInfo oauthUser) {
    return userRepository.findByProviderAndProviderId(oauthUser.getProvider(),
            oauthUser.getProviderId())
        .map(user -> {
          String verifiedEmail = oauthUser.getEmail();
          if (oauthUser.isEmailVerified() && verifiedEmail != null && !verifiedEmail.isBlank()
              && !Objects.equals(verifiedEmail, user.getEmail())) {
            userRepository.updateEmail(user.getId(), verifiedEmail);
          }
          return user;
        })
        .orElseGet(() -> {
          User newUser = User.builder()
              .email(oauthUser.getEmail())
              .provider(oauthUser.getProvider())
              .providerId(oauthUser.getProviderId())
              .nickname(oauthUser.getNickName())
              .build();
          return userRepository.save(newUser);
        });
  }
}
