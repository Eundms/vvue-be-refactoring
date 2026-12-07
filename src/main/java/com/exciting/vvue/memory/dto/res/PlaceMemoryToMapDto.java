package com.exciting.vvue.memory.dto.res;

import com.exciting.vvue.place.dto.res.PlaceResDto;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

@AllArgsConstructor
@NoArgsConstructor
@Getter
public class PlaceMemoryToMapDto {

  public record Source(String id, String placeName, List<Visit> visits) {}
  public record Visit(Long memoryId, java.time.LocalDate date, String title, String placeId) {}
  private List<Source> linkedSources;
  private PlaceResDto place; // 장소 정보
  List<MemoryAtPlaceDto> memoryAtPlaceDtos;

}
