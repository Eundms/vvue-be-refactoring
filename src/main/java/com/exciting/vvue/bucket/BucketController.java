package com.exciting.vvue.bucket;

import com.exciting.vvue.bucket.BucketService.Board;
import com.exciting.vvue.common.annotation.AuthenticatedUser;
import jakarta.servlet.http.HttpServletResponse;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/bucket")
@RequiredArgsConstructor
public class BucketController {
  private final BucketService service;
  public record Create(long coupleId, String title) {}
  public record Title(String title) {}
  public record Completion(Boolean done, LocalDate day) {}

  @ModelAttribute
  void privateResponse(HttpServletResponse response) {
    response.setHeader("Cache-Control", "private, no-store");
  }

  @ExceptionHandler(ResponseStatusException.class)
  ResponseEntity<Void> rejected(ResponseStatusException error) {
    return ResponseEntity.status(error.getStatusCode()).build();
  }

  @ExceptionHandler(HttpMessageNotReadableException.class)
  ResponseEntity<Void> malformed() { return ResponseEntity.badRequest().build(); }

  @GetMapping
  public Board list(@AuthenticatedUser Long me) { return service.list(me); }

  @PostMapping
  public Board add(@AuthenticatedUser Long me, @RequestBody Create input) {
    return service.add(me, input.coupleId(), input.title());
  }

  @PutMapping("/{id}")
  public Board rename(@AuthenticatedUser Long me, @PathVariable long id, @RequestParam long version,
                      @RequestBody Title input) {
    return service.rename(me, id, version, input.title());
  }

  @PutMapping("/{id}/completion")
  public Board complete(@AuthenticatedUser Long me, @PathVariable long id, @RequestParam long version,
                        @RequestBody Completion input) {
    return service.complete(me, id, version, input.done(), input.day());
  }

  @DeleteMapping("/{id}")
  public Board delete(@AuthenticatedUser Long me, @PathVariable long id, @RequestParam long version) {
    return service.delete(me, id, version);
  }
}
