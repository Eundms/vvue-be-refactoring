package com.exciting.vvue.memory.dto.res;

import com.exciting.vvue.memory.model.UserMemory;
import com.exciting.vvue.picture.dto.PictureDto;
import lombok.Builder;
import com.exciting.vvue.memory.model.DayMood;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.ToString;

@Getter
@NoArgsConstructor
@ToString
public class UserMemoryResDto {

  private Long id;
  private String comment;
  private DayMood mood;
  private PictureDto picture;
  private CommentedUserDto user;

  @Builder
  public UserMemoryResDto(Long id, String comment, DayMood mood, PictureDto picture, CommentedUserDto user) {
    this.id = id;
    this.comment = comment;
    this.mood = mood;
    this.picture = picture;
    this.user = user;
  }

  public static UserMemoryResDto from(UserMemory userMemory) {
    return UserMemoryResDto.builder()
        .id(userMemory.getId())
        .comment(userMemory.getComment())
        .mood(userMemory.getMood())
        .picture(userMemory.getPicture() == null ? null : PictureDto.from(userMemory.getPicture()))
        .user(CommentedUserDto.from(userMemory.getUser()))
        .build();
  }

}
