package com.exciting.vvue.schedule.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.*;

@jakarta.persistence.Embeddable
public record PlannedStop(@NotBlank @Size(max = 120) String name,
                          @DecimalMin("-90") @DecimalMax("90") Double lat,
                          @DecimalMin("-180") @DecimalMax("180") Double lng,
                          @Size(max = 500) @jakarta.persistence.Column(length=500) String memo,
                          @Pattern(regexp = "[0-9]{1,20}") @jakarta.persistence.Column(length=20) String kakaoPlaceId,
                          @Size(max = 500) @jakarta.persistence.Column(length=500) String address) {
  public PlannedStop(String name, Double lat, Double lng) {
    this(name, lat, lng, null, null, null);
  }

  public PlannedStop {
    if (name != null) name = name.strip();
  }

  @AssertTrue @JsonIgnore
  public boolean isCoordinatePair() {
    return (lat == null) == (lng == null);
  }
}
