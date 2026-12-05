package com.exciting.vvue.user.dto;

import com.exciting.vvue.user.model.Gender;
import java.time.LocalDate;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

@ToString
@Getter
@Setter
public class UserModifyDto {

  private Long pictureId;
  private Gender gender;
  private String nickname;
  private LocalDate birthday;

  @jakarta.validation.constraints.Size(max = 80)
  @jakarta.validation.constraints.Pattern(regexp = "[^\\r\\n\\u0085\\u2028\\u2029]*")
  private String statusMessage;
}
