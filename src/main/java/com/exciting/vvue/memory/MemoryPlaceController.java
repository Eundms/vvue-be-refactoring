package com.exciting.vvue.memory;

import com.exciting.vvue.auth.AuthContext;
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

  @GetMapping
  @Override
  public PlaceMemoryMapResDto searchMemoryPlace(
      @RequestParam(required = false) MemoryPlaceFindDto findCondition) {
    Long marriedId = marriedService.getMarriedIdByUserId(AuthContext.getUserId());
    List<PlaceMemoryToMapDto> placeMemories = memoryPlaceService.getMemoriablePlaceByMarriedId(marriedId, findCondition);
    return PlaceMemoryMapResDto.of(placeMemories);
  }
}
