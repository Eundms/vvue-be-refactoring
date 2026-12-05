package com.exciting.vvue.user.dto;

import com.exciting.vvue.picture.dto.PictureDto;
import com.exciting.vvue.user.model.User;
import java.time.LocalDate;

public record MyProfileDto(Long id, String nickname, String email, PictureDto picture,
                           LocalDate birthday, String statusMessage) {

  public static MyProfileDto from(User user) {
    UserDto profile = UserDto.from(user);
    return new MyProfileDto(profile.getId(), profile.getNickname(), profile.getEmail(),
        profile.getPicture(), user.getBirthday(), user.getStatusMessage());
  }
}
