package com.exciting.vvue.memory.repository.jpa;

import com.exciting.vvue.memory.model.MapPlaceLink;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MapPlaceLinkRepository extends JpaRepository<MapPlaceLink,Long> {
  List<MapPlaceLink> findByMarriedIdOrderById(Long marriedId);
  Optional<MapPlaceLink> findByMarriedIdAndSourceId(Long marriedId,Long sourceId);
}
