package com.exciting.vvue.memory.dto.req;

import java.util.List;
import com.exciting.vvue.memory.model.DayMood;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

@AllArgsConstructor
@NoArgsConstructor
@Getter
@ToString
@Setter
@Builder
public class MemoryAddReqDto {

  @NotNull(message = "[필수] scheduleId")
  private Long scheduleId; //어떤 스캐줄에 대한 추억
  @NotNull(message = "[필수] scheduleName")
  private String scheduleName;
  @NotNull(message = "[필수] scheduleDate")
  private String scheduleDate;

  @Size(max = 300)
  private String comment;

  @Positive
  private Long pictureId;

  private List<@NotNull @Valid PlaceMemoryReqDto> placeMemories; // 해당 추억에 갔던 장소들

  @Positive
  private Long occurrenceId;

  private boolean together;
  @jakarta.validation.constraints.Pattern(regexp = "[0-9a-f]{24}")
  private String previewPalette;
  private DayMood mood;

  public MemoryAddReqDto(Long scheduleId, String scheduleName, String scheduleDate, String comment,
      Long pictureId, List<PlaceMemoryReqDto> places) {
    this(scheduleId, scheduleName, scheduleDate, comment, pictureId, places, null, false, null, null);
  }

}
