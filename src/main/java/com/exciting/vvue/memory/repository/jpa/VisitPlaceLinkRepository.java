package com.exciting.vvue.memory.repository.jpa;

import com.exciting.vvue.memory.model.VisitPlaceLink;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VisitPlaceLinkRepository extends JpaRepository<VisitPlaceLink,Long> {
  List<VisitPlaceLink> findByMemoryMarriedId(Long marriedId);
  List<VisitPlaceLink> findByMemoryMarriedIdAndSourceId(Long marriedId, Long sourceId);
}
