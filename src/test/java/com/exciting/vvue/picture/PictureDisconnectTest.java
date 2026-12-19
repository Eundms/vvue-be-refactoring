package com.exciting.vvue.picture;

import com.exciting.vvue.common.exception.handler.GlobalExceptionHandler;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.junit.jupiter.api.Test;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class PictureDisconnectTest {
  @RestController
  static class Images {
    @GetMapping("/image")
    void image(HttpServletResponse response) throws IOException {
      response.setContentType("image/webp");
      response.getOutputStream().write(42);
      response.flushBuffer();
      throw new AsyncRequestNotUsableException("Disconnected");
    }

    @GetMapping("/storage")
    void storage() throws IOException { throw new IOException("Storage unavailable"); }
  }

  @Test void disconnectedResponseIsNotRewrittenButStorageErrorsStillFail() throws Exception {
    var mvc = MockMvcBuilders.standaloneSetup(new Images())
        .setControllerAdvice(new GlobalExceptionHandler(null)).build();
    mvc.perform(get("/image")).andExpect(content().bytes(new byte[]{42}))
        .andExpect(content().contentType("image/webp"));
    mvc.perform(get("/storage")).andExpect(status().isInternalServerError());
  }
}
