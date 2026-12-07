package com.exciting.vvue.memory;

import com.exciting.vvue.memory.dto.MemoryPlaceFindDto;
import com.exciting.vvue.memory.dto.res.PlaceMemoryToMapDto;
import java.util.List;

public interface MemoryPlaceService {

  void link(Long marriedId, Long sourceId, com.exciting.vvue.memory.model.MapPlaceLink.Destination destination, Long previousKakaoId);

  void changeVisits(Long marriedId, Long viewer, Long sourceId, com.exciting.vvue.memory.dto.VisitLinkChange change);

  void unlink(Long marriedId, Long sourceId, Long previousKakaoId);

  List<PlaceMemoryToMapDto> getMemoriablePlaceByMarriedId(Long marriedId, Long viewer,
      MemoryPlaceFindDto findCondition);
}
