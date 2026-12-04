package com.exciting.vvue.memory.dto.res;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
@Schema(description = "추억 지도 응답")
public class PlaceMemoryMapResDto {

  @Schema(description = "장소 개수")
  private int count;

  @Schema(description = "장소별 추억 목록")
  private List<PlaceMemoryToMapDto> placeMemories;

  private List<Participant> participants;

  public record Participant(Long id, String nickname, boolean viewer) {}

  public static PlaceMemoryMapResDto of(List<PlaceMemoryToMapDto> places, List<Participant> participants) {
    return new PlaceMemoryMapResDto(places.size(), places, participants);
  }
}
