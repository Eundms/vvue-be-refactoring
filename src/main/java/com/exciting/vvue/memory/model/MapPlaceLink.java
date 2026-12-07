package com.exciting.vvue.memory.model;

import com.exciting.vvue.place.dto.res.PlaceResDto;
import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@NoArgsConstructor
@Table(uniqueConstraints=@UniqueConstraint(name="uq_map_link_source",columnNames={"married_id","source_id"}))
public class MapPlaceLink {
  @Id @GeneratedValue(strategy=GenerationType.IDENTITY)
  private Long id;
  @Column(name="married_id",nullable=false) private Long marriedId;
  @Column(name="source_id",nullable=false) private Long sourceId;
  @Column(nullable=false) private Long kakaoId;
  @Column(nullable=false,length=150) private String name;
  @Column(length=500) private String address;
  @Column(nullable=false,precision=20,scale=17) private BigDecimal longitude;
  @Column(nullable=false,precision=20,scale=17) private BigDecimal latitude;

  @Embeddable
  public record Destination(@NotNull @Positive Long kakaoId, @NotBlank @Size(max=150) @Column(length=150) String name,
      @Size(max=500) @Column(length=500) String address,
      @NotNull @DecimalMin("-180") @DecimalMax("180") @Digits(integer=3,fraction=17) @Column(precision=20,scale=17) BigDecimal longitude,
      @NotNull @DecimalMin("-90") @DecimalMax("90") @Digits(integer=3,fraction=17) @Column(precision=20,scale=17) BigDecimal latitude) {
    public PlaceResDto mapPlace() {
      return PlaceResDto.builder().id(kakaoId.toString()).placeName(name.strip()).addressName(address)
          .x(longitude.toPlainString()).y(latitude.toPlainString()).build();
    }
  }

  public MapPlaceLink(Long marriedId,Long sourceId,Destination target) {
    this.marriedId=marriedId;
    this.sourceId=sourceId;
    changeDestination(target);
  }

  public void changeDestination(Destination target) {
    kakaoId=target.kakaoId();
    name=target.name().strip();
    address=target.address();
    longitude=target.longitude();
    latitude=target.latitude();
  }

  public PlaceResDto mapPlace() {
    return PlaceResDto.builder().id(kakaoId.toString()).placeName(name).addressName(address)
        .x(longitude.toPlainString()).y(latitude.toPlainString()).build();
  }
}
