package com.exciting.vvue.cycle.controller;

import com.exciting.vvue.auth.AuthContext;
import com.exciting.vvue.cycle.dto.request.CycleEdit;
import com.exciting.vvue.cycle.dto.request.DisplayEdit;
import com.exciting.vvue.cycle.dto.response.CycleView;
import com.exciting.vvue.cycle.service.CycleService;
import java.util.function.LongFunction;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/cycle")
@RequiredArgsConstructor
public class CycleController {
  private final CycleService service;

  @GetMapping
  public ResponseEntity<CycleView> get() {
    return respond(service::get);
  }

  @PutMapping
  public ResponseEntity<CycleView> update(@RequestBody CycleEdit edit) {
    return respond(viewer -> service.update(viewer, edit));
  }

  @PutMapping("/display")
  public ResponseEntity<CycleView> updateDisplay(@RequestBody DisplayEdit edit) {
    return respond(viewer -> service.updateDisplay(viewer, edit));
  }

  private ResponseEntity<CycleView> respond(LongFunction<CycleService.Result> action) {
    Long viewer = AuthContext.getUserId();
    if (viewer == null) return ResponseEntity.status(401).build();
    return switch (action.apply(viewer)) {
      case CycleService.Success result ->
          ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(result.view());
      case CycleService.Rejection.FORBIDDEN -> ResponseEntity.status(403).build();
      case CycleService.Rejection.INVALID -> ResponseEntity.badRequest().build();
      case CycleService.Rejection.CONFLICT -> ResponseEntity.status(409).build();
    };
  }
}
