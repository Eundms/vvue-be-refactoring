package com.exciting.vvue.letter;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.exciting.vvue.auth.AuthContext;
import com.exciting.vvue.common.exception.handler.GlobalExceptionHandler;
import com.exciting.vvue.common.resolver.AuthenticatedUserArgumentResolver;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

class LetterHttpStatusTest {
  @ParameterizedTest
  @EnumSource(value = HttpStatus.class, names = {"CONFLICT", "NOT_FOUND"})
  void rejectedOpenPreservesStatusWithoutReturningContent(HttpStatus status) throws Exception {
    var service = mock(LetterService.class);
    when(service.open(2L, 5L)).thenThrow(new ResponseStatusException(status));
    var mvc = MockMvcBuilders.standaloneSetup(new LetterController(service))
        .setControllerAdvice(new GlobalExceptionHandler(null))
        .setCustomArgumentResolvers(new AuthenticatedUserArgumentResolver()).build();
    AuthContext.setUserId(2L);
    try {
      mvc.perform(post("/letters/5/open")).andExpect(status().is(status.value()))
          .andExpect(header().string("Cache-Control", "private, no-store"))
          .andExpect(content().string(""));
    } finally {
      AuthContext.clear();
    }
  }
}
