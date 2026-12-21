package com.exciting.vvue.taste;

import com.exciting.vvue.common.annotation.AuthenticatedUser;
import com.exciting.vvue.taste.TasteQuestion.Submission;
import com.exciting.vvue.taste.TasteService.Round;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/taste")
@RequiredArgsConstructor
public class TasteController {
  private final TasteService service;

  @ModelAttribute
  void privateResponse(HttpServletResponse response) {
    response.setHeader("Cache-Control", "private, no-store");
  }

  @ExceptionHandler(ResponseStatusException.class)
  ResponseEntity<Void> rejected(ResponseStatusException error) {
    return ResponseEntity.status(error.getStatusCode()).build();
  }

  @ExceptionHandler(HttpMessageNotReadableException.class)
  ResponseEntity<Void> malformed() {
    // Don't log the Jackson exception, which can contain a fragment of a private answer.
    return ResponseEntity.badRequest().build();
  }

  @GetMapping("/rounds/current")
  public ResponseEntity<Round> current(@AuthenticatedUser Long me) {
    return service.current(me).map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
  }

  @GetMapping("/rounds/{id}")
  public Round detail(@AuthenticatedUser Long me, @PathVariable long id) {
    return service.open(me, id);
  }

  @PutMapping("/rounds/{id}/answers/me")
  public Round answer(@AuthenticatedUser Long me, @PathVariable long id, @RequestBody Submission input) {
    return service.submit(me, id, input);
  }

  @DeleteMapping("/rounds/{id}/answers/me")
  public Round delete(@AuthenticatedUser Long me, @PathVariable long id) {
    return service.delete(me, id);
  }

  @GetMapping("/notes")
  public List<Round> notes(@AuthenticatedUser Long me, @RequestParam(defaultValue = "me") String owner) {
    return service.notes(me, owner);
  }
}
