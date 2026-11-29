package com.exciting.vvue.married.dto;

import com.exciting.vvue.married.model.Married;
import com.exciting.vvue.picture.dto.PictureDto;
import com.exciting.vvue.user.dto.UserDto;
import jakarta.validation.constraints.NotNull;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

@Getter
@Setter
@ToString
@NoArgsConstructor
public class MarriedDto {

  @NotNull(message = "[필수] marriedId")
  private Long id;

  private String marriedDay;
  private String homeDayName;
  private java.time.LocalDate homeDayDate;

  private PictureDto picture;

  private UserDto first;
  private UserDto second;

  @Builder
  public MarriedDto(Long id, String marriedDay, PictureDto picture, UserDto first,
      UserDto second) {
    this.id = id;
    this.marriedDay = marriedDay;
    this.picture = picture;
    this.first = first;
    this.second = second;
  }

  public static MarriedDto from(Married married) {
    MarriedDto dto = MarriedDto.builder()
        .id(married.getId())
        .marriedDay(married.getMarriedDay() == null ? null : married.getMarriedDay().toString())
        .picture(married.getPicture() == null ? null : PictureDto.from(married.getPicture()))
        .first(UserDto.from(married.getFirst()))
        .second(UserDto.from(married.getSecond()))
        .build();
    dto.setHomeDayName(married.getHomeDayName());
    dto.setHomeDayDate(married.getHomeDayDate());
    return dto;
  }
}
