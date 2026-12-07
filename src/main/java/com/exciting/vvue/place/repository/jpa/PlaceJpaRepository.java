package com.exciting.vvue.place.repository.jpa;

import com.exciting.vvue.place.model.Place;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

@Repository
public interface PlaceJpaRepository extends JpaRepository<Place, Long> {

  @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
  @Query("select p from Place p where p.id=:sourceId and exists (select m.id from PlaceMemory m "
      + "where m.place=p and m.scheduleMemory.married.id=:marriedId)")
  java.util.Optional<Place> lockRecordedPlace(Long sourceId, Long marriedId);

  @Query("select p from FavoritePlace f left join Place p on f.user.id=:userId and f.place.id = p.id")
  List<Place> findByUser_Id(long userId);

}