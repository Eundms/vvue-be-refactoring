package com.exciting.vvue.memory.dto;

import com.exciting.vvue.memory.model.MapPlaceLink.Destination;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;

public record VisitLinkChange(@NotNull Scope scope, @NotEmpty List<@NotNull @Valid Expected> visits,
    @Valid Destination destination) {
  public enum Scope { ONE, ALL }
  public record Expected(@NotNull Long memoryId, @NotNull Long placeId) {}
}
