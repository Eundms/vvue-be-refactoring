package com.exciting.vvue.memory;

import com.exciting.vvue.auth.AuthContext;
import com.exciting.vvue.common.annotation.AuthenticatedMarried;
import com.exciting.vvue.common.annotation.RequireMarried;
import com.exciting.vvue.married.model.Married;
import com.exciting.vvue.memory.model.MapPlaceLink.Destination;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import com.exciting.vvue.married.MarriedService;
import com.exciting.vvue.memory.dto.MemoryPlaceFindDto;
import com.exciting.vvue.memory.dto.res.PlaceMemoryMapResDto;
import com.exciting.vvue.memory.dto.res.PlaceMemoryToMapDto;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequestMapping("/memory-place")
@RequiredArgsConstructor
public class MemoryPlaceController implements MemoryPlaceApi {

  private final MemoryPlaceService memoryPlaceService;
  private final MarriedService marriedService;

  @PutMapping("/{sourceId}/link")
  @RequireMarried
  public void link(@AuthenticatedMarried Married married,
      @PathVariable Long sourceId,
      @RequestParam(required = false) Long previousKakaoId,
      @Valid @RequestBody Destination destination) {
    memoryPlaceService.link(married.getId(),sourceId,destination,previousKakaoId);
  }

  @org.springframework.web.bind.annotation.DeleteMapping("/{sourceId}/link")
  @RequireMarried
  public void unlink(@AuthenticatedMarried Married married, @PathVariable Long sourceId,
      @RequestParam Long previousKakaoId) {
    memoryPlaceService.unlink(married.getId(), sourceId, previousKakaoId);
  }

  @PutMapping("/{sourceId}/visits")
  @RequireMarried
  public void changeVisits(@AuthenticatedMarried Married married, @PathVariable Long sourceId,
      @Valid @RequestBody com.exciting.vvue.memory.dto.VisitLinkChange change) {
    memoryPlaceService.changeVisits(married.getId(), AuthContext.getUserId(), sourceId, change);
  }

  @GetMapping
  @Override
  public PlaceMemoryMapResDto searchMemoryPlace(
      @RequestParam(required = false) MemoryPlaceFindDto findCondition) {
    Long viewer = AuthContext.getUserId();
    var couple = marriedService.getMarriedByUserIdWithDetails(viewer);
    if (couple == null) return PlaceMemoryMapResDto.of(List.of(), List.of());
    var participants = java.util.stream.Stream.of(couple.getFirst(), couple.getSecond())
        .filter(java.util.Objects::nonNull)
        .map(user -> new PlaceMemoryMapResDto.Participant(user.getId(), user.getNickname(), viewer.equals(user.getId())))
        .toList();
    List<PlaceMemoryToMapDto> placeMemories = memoryPlaceService.getMemoriablePlaceByMarriedId(couple.getId(), viewer, findCondition);
    return PlaceMemoryMapResDto.of(placeMemories, participants);
  }
}
