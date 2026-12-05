package com.exciting.vvue.common.interceptor;

import com.exciting.vvue.auth.jwt.util.JwtUtil;
import com.exciting.vvue.user.UserService;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(OutputCaptureExtension.class)
class AuthenticationLogTest {
  @Test void rejectedCredentialsDoNotAppearInLogs(CapturedOutput output) {
    String marker = "synthetic-credential-for-log-check";
    JwtUtil jwt = mock(JwtUtil.class);
    when(jwt.validateToken(marker)).thenThrow(new JwtException(marker));
    var request = new MockHttpServletRequest("GET", "/users");
    request.addHeader("Authorization", "Bearer " + marker);
    var response = new MockHttpServletResponse();
    assertThat(new AccessTokenInterceptor(jwt, mock(UserService.class))
        .preHandle(request, response, new Object())).isFalse();
    assertThat(response.getStatus()).isEqualTo(401);
    assertThat(output.getAll()).doesNotContain(marker);
  }
}
