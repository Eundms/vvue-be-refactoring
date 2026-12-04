package com.exciting.vvue.memory.dto.res;

import com.exciting.vvue.memory.model.PlaceMemory;
import com.exciting.vvue.picture.dto.PictureDto;
import com.exciting.vvue.place.dto.res.PlaceResDto;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.ToString;

@ToString
@Getter
@NoArgsConstructor
public class PlaceMemoryResDto {

  private PlaceResDto place; // 장소
  private List<PictureDto> pictures; // 장소별 이미지 리스트

  private List<PlaceCommentResDto> comments;

  @Builder
  public PlaceMemoryResDto(PlaceResDto place, List<PictureDto> pictures,
      List<PlaceCommentResDto> comments) {
    this.place = place;
    this.pictures = pictures;
    this.comments = comments;
  }

  public static List<PlaceMemoryResDto> from(List<PlaceMemory> placeMemories) {
    // 1. 장소 ID 별로 그룹화된 코멘트
    Map<Long, List<PlaceCommentResDto>> comments = placeMemories.stream()
        .collect(
            Collectors.groupingBy(
                x -> x.getPlace().getId(),
                Collectors.mapping(PlaceCommentResDto::from, Collectors.toList())
            )
        );
    // 2. 장소 ID 별로 장소 정보 매핑
    Map<Long, PlaceResDto> places = placeMemories.stream()
        .collect(Collectors.toMap(
            x -> x.getPlace().getId(),
            x -> PlaceResDto.from(x.getPlace()),
            (existing, replacement) -> existing
        ));

    Map<Long, List<PictureDto>> pictures = placeMemories.stream()
        .collect(
            Collectors.groupingBy(
                x -> x.getPlace().getId(),
                Collectors.flatMapping(
                    memory -> memory.getPlaceMemoryImageList().stream()
                        .map(x -> PictureDto.from(x.getPicture())),
                    Collectors.toList()
                )
            )
        );
    return placeMemories.stream()
        .sorted(java.util.Comparator.comparing(PlaceMemory::getId))
        .map(memory -> memory.getPlace().getId())
        .distinct()
        .map(placeId -> PlaceMemoryResDto.builder()
            .place(places.get(placeId))
            .pictures(pictures.get(placeId))
            .comments(comments.get(placeId))
            .build())
        .collect(Collectors.toList());
  }
}
