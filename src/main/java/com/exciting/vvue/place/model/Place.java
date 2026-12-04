package com.exciting.vvue.place.model;

import com.exciting.vvue.place.dto.req.PlaceReqDto;
import java.math.BigDecimal;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@NoArgsConstructor
public class Place {

  @Id
  private Long id;
  private String addressName;
  private String categoryGroupCode;
  private String categoryGroupName;
  private String categoryName;
  private String phone;
  private String placeName;
  private String placeUrl;
  private String roadAddressName;
  @Column(precision = 20, scale = 17)
  private BigDecimal x;
  @Column(precision = 20, scale = 17)
  private BigDecimal y;

  @Builder
  public Place(Long id, String addressName, String categoryGroupCode,
      String categoryGroupName, String categoryName, String phone,
      String placeName,
      String placeUrl, String roadAddressName, BigDecimal x, BigDecimal y) {
    this.id = id;
    this.addressName = addressName;
    this.categoryGroupCode = categoryGroupCode;
    this.categoryGroupName = categoryGroupName;
    this.categoryName = categoryName;
    this.phone = phone;
    this.placeName = placeName;
    this.placeUrl = placeUrl;
    this.roadAddressName = roadAddressName;
    this.x = x;
    this.y = y;
  }

  public static long memoryPlaceId(PlaceReqDto request, long coupleId) {
    if (request.getId() != null && !request.getId().isBlank()) {
      long id = Long.parseLong(request.getId());
      if (id > 0) return id;
      throw new com.exciting.vvue.common.exception.VvueException(com.exciting.vvue.common.exception.ErrorCode.PLACE_REQUIRED);
    }
    if (request.getPlace_name() == null || request.getPlace_name().isBlank() || request.getPlace_name().strip().length() > 120)
      throw new com.exciting.vvue.common.exception.VvueException(com.exciting.vvue.common.exception.ErrorCode.PLACE_REQUIRED);
    // Provider IDs are positive. Keep a couple's named stops in a separate namespace.
    String key = coupleId + ":" + request.getPlace_name().strip();
    if (request.getX() != null && !request.getX().isBlank()) {
      key += ":" + coordinate(request.getX(), 180) + ":" + coordinate(request.getY(), 90);
    } else if (request.getY() != null && !request.getY().isBlank()) {
      throw new com.exciting.vvue.common.exception.VvueException(com.exciting.vvue.common.exception.ErrorCode.PLACE_REQUIRED);
    }
    return java.util.UUID.nameUUIDFromBytes(key.getBytes(java.nio.charset.StandardCharsets.UTF_8))
        .getMostSignificantBits() | Long.MIN_VALUE;
  }

  private static BigDecimal coordinate(String value, int limit) {
    try {
      BigDecimal number = new BigDecimal(value == null ? "" : value);
      if (number.abs().compareTo(BigDecimal.valueOf(limit)) <= 0) return number.stripTrailingZeros();
    } catch (NumberFormatException ignored) {
      // Report malformed coordinates as an invalid place.
    }
    throw new com.exciting.vvue.common.exception.VvueException(com.exciting.vvue.common.exception.ErrorCode.PLACE_REQUIRED);
  }

  public static Place named(long id, PlaceReqDto request) {
    var builder = Place.builder().id(id).placeName(request.getPlace_name().strip());
    if (request.getX() != null && !request.getX().isBlank()) {
      builder.x(coordinate(request.getX(), 180)).y(coordinate(request.getY(), 90));
    }
    return builder.build();
  }

  public static Place from(PlaceReqDto placeReqDto) {
    return Place.builder()
        .id(Long.parseLong(placeReqDto.getId()))
        .addressName(placeReqDto.getAddress_name())
        .categoryGroupCode(placeReqDto.getCategory_group_code())
        .categoryGroupName(placeReqDto.getCategory_group_name())
        .categoryName(placeReqDto.getCategory_name())
        .phone(placeReqDto.getPhone())
        .placeName(placeReqDto.getPlace_name())
        .placeUrl(placeReqDto.getPlace_url())
        .roadAddressName(placeReqDto.getRoad_address_name())
        .x(new BigDecimal(placeReqDto.getX()))
        .y(new BigDecimal(placeReqDto.getY()))
        .build();
  }
}
