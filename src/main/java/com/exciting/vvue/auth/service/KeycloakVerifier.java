package com.exciting.vvue.auth.service;

import com.exciting.vvue.auth.model.OAuthUserInfo;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import com.exciting.vvue.common.exception.ErrorCode;
import com.exciting.vvue.common.exception.VvueException;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;

@Service
public class KeycloakVerifier {
  private final NimbusJwtDecoder decoder;
  private final String issuer;

  public KeycloakVerifier(@Value("${keycloak.issuer}") String issuer,
      @Value("${keycloak.jwks}") String jwks) {
    this.issuer = issuer;
    decoder = NimbusJwtDecoder.withJwkSetUri(jwks).build();
    decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(JwtValidators.createDefaultWithIssuer(issuer),
        new JwtClaimValidator<List<String>>("aud", a -> a != null && a.contains("vvue-api")),
        new JwtClaimValidator<String>("azp", "vvue-web"::equals),
        new JwtClaimValidator<String>("typ", "Bearer"::equals),
        new JwtClaimValidator<String>("sub", s -> s != null && !s.isBlank())));
  }

  public OAuthUserInfo verify(String authorization) {
    if (authorization == null || !authorization.startsWith("Bearer "))
      throw new VvueException(ErrorCode.INVALID_TOKEN);
    try {
      var jwt = decoder.decode(authorization.substring(7));
      return new Identity(issuer, jwt.getSubject(), jwt.getClaimAsString("email"),
          jwt.getClaimAsString("preferred_username"),
          Boolean.TRUE.equals(jwt.getClaims().get("email_verified")));
    } catch (JwtException invalid) {
      throw new VvueException(ErrorCode.INVALID_TOKEN);
    }
  }

  private record Identity(String getProvider, String getProviderId, String getEmail, String getNickName,
                          boolean isEmailVerified)
      implements OAuthUserInfo {}
}
