package com.exciting.vvue.auth;

import com.exciting.vvue.auth.dto.res.AuthResDto;
import com.exciting.vvue.auth.jwt.exception.InvalidTokenException;
import com.exciting.vvue.auth.jwt.model.JwtDto;
import com.exciting.vvue.auth.model.Auth;
import com.exciting.vvue.auth.model.OAuthUserInfo;
import com.exciting.vvue.auth.service.KeycloakVerifier;
import com.exciting.vvue.auth.service.OAuthUserRegistrationService;
import com.exciting.vvue.common.annotation.NoAuth;
import com.exciting.vvue.landing.LandingService;
import com.exciting.vvue.landing.model.LandingStatus;
import com.exciting.vvue.picture.service.CloudFrontService;
import com.exciting.vvue.user.model.User;
import java.util.List;
import java.util.Map;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthController implements AuthApi {

  private final AuthService authService;
  private final LandingService landingService;
  private final CloudFrontService cloudFrontService;
  private final KeycloakVerifier keycloak;
  private final OAuthUserRegistrationService oAuthUserRegistrationService;

  @NoAuth
  @PostMapping
  @Override
  public AuthResDto loginOrRegister(@RequestHeader(value = "Authorization", required = false) String authorization,
      HttpServletResponse response) {
    OAuthUserInfo oauthUser = keycloak.verify(authorization);

    User saved = oAuthUserRegistrationService.registerIfNotExists(oauthUser);

    return createSession(saved, response);
  }

  @NoAuth
  @PostMapping("/session/{userId}")
  public AuthResDto renewSession(@org.springframework.web.bind.annotation.PathVariable long userId,
      @RequestHeader("Authorization") String authorization, HttpServletResponse response) {
    User user = oAuthUserRegistrationService.requireExisting(keycloak.verify(authorization), userId);
    return createSession(user, response);
  }

  private AuthResDto createSession(User saved, HttpServletResponse response) {
    String accessToken = authService.accessToken(saved);

    LandingStatus status = LandingStatus.from(landingService.getAllRelatedInfo(saved.getId()));

    List<String> signedCookies = cloudFrontService.generateSignedCookies();
    for (String cookie : signedCookies) {
      response.addHeader(HttpHeaders.SET_COOKIE, cookie);
    }

    return new AuthResDto(saved.getId(), accessToken, status.toString().toLowerCase(java.util.Locale.ROOT));
  }

}
