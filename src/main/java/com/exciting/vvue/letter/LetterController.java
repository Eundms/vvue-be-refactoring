package com.exciting.vvue.letter;

import com.exciting.vvue.common.annotation.AuthenticatedUser;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequiredArgsConstructor
public class LetterController {
  private final LetterService service;

  @ModelAttribute
  void privateResponse(HttpServletResponse response) {
    response.setHeader("Cache-Control", "private, no-store");
  }

  @ExceptionHandler(ResponseStatusException.class)
  ResponseEntity<Void> rejectLetterRequest(ResponseStatusException error) {
    return ResponseEntity.status(error.getStatusCode()).build();
  }

  @GetMapping("/event-banner")
  public LetterService.Banner banner(@AuthenticatedUser Long me) {
    return service.banner(me);
  }

  @GetMapping("/event-banners")
  public java.util.List<LetterService.Banner> banners(@AuthenticatedUser Long me) {
    return service.banners(me);
  }

  @GetMapping("/me/letters/summary")
  public LetterService.Summary summary(@AuthenticatedUser Long me) {
    return service.summary(me);
  }

  @GetMapping("/me/letters")
  public LetterService.Page list(
      @AuthenticatedUser Long me,
      @RequestParam(defaultValue = "received") String box,
      @RequestParam(required = false) String cursor) {
    return service.list(me, box, cursor);
  }

  @GetMapping("/letters/{id}")
  public LetterService.Envelope detail(@AuthenticatedUser Long me, @PathVariable long id) {
    return service.detail(me, id);
  }

  @PostMapping("/letters/{id}/open")
  public LetterService.Envelope open(@AuthenticatedUser Long me, @PathVariable long id) {
    return service.open(me, id);
  }

  public record Draft(String body) {}

  @PutMapping("/letters/{id}")
  public LetterService.Envelope edit(
      @AuthenticatedUser Long me, @PathVariable long id, @RequestBody Draft draft) {
    return service.edit(me, id, draft.body());
  }

  @PostMapping("/event-occurrences/{id}/letters")
  public long send(@AuthenticatedUser Long me, @PathVariable long id, @RequestBody Draft draft) {
    return service.send(me, id, draft.body());
  }
}
