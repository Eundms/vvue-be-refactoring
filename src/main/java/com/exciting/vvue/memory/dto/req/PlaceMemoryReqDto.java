package com.exciting.vvue.memory.dto.req;

import com.exciting.vvue.place.dto.req.PlaceReqDto;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class PlaceMemoryReqDto {

  @jakarta.validation.constraints.NotNull
  private PlaceReqDto place;
  @jakarta.validation.constraints.NotNull
  @jakarta.validation.constraints.Min(-1)
  @jakarta.validation.constraints.Max(5)
  private Float rating;
  private String comment;
  @jakarta.validation.constraints.NotNull
  private List<@jakarta.validation.constraints.NotNull @jakarta.validation.constraints.Positive Long> pictureIds;
}
