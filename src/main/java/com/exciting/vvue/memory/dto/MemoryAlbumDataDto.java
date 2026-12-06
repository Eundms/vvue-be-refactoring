package com.exciting.vvue.memory.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

@Getter
@Setter
@ToString
@lombok.AllArgsConstructor
@NoArgsConstructor
public class MemoryAlbumDataDto {

  private Long scheduleMemoryId;
  private String pictureUrl;

  private String scheduleName;
  private java.time.LocalDate scheduleDate;
  private String note;
  private String letterSender;
  private String previewPalette;
}
