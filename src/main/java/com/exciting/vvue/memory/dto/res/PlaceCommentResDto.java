package com.exciting.vvue.memory.dto.res;

import com.exciting.vvue.memory.model.PlaceMemory;
import java.util.List;
import com.exciting.vvue.picture.dto.PictureDto;
import lombok.Builder;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

@Getter
@Setter
@ToString
public class PlaceCommentResDto {

  private List<PictureDto> pictures;
  private Long id;
  private Float rating;
  private String comment;

  private CommentedUserDto user;

  @Builder
  public PlaceCommentResDto(Long id, Float rating, String comment, CommentedUserDto user) {
    this.id = id;
    this.rating = rating;
    this.comment = comment;
    this.user = user;
  }

  public static PlaceCommentResDto from(PlaceMemory placeMemory) {
    var result = PlaceCommentResDto.builder()
        .id(placeMemory.getId())
        .rating(placeMemory.getRating())
        .comment(placeMemory.getComment())
        .user(CommentedUserDto.from(placeMemory.getUser()))
        .build();
    result.setPictures(placeMemory.getPlaceMemoryImageList().stream()
        .map(image -> PictureDto.from(image.getPicture())).toList());
    return result;
  }
}
