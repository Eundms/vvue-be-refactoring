package com.exciting.vvue.married.dto;

import com.exciting.vvue.picture.dto.PictureDto;
import com.exciting.vvue.user.model.User;
import java.time.LocalDate;

public record PartnerProfileDto(String nickname, PictureDto picture, LocalDate birthday,
                                String statusMessage) {

  public static PartnerProfileDto from(User partner) {
    PictureDto picture = partner.getPicture() == null ? null : PictureDto.from(partner.getPicture());
    return new PartnerProfileDto(partner.getNickname(), picture, partner.getBirthday(),
        partner.getStatusMessage());
  }
}
