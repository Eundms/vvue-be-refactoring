package com.exciting.vvue.picture.repository;

import com.exciting.vvue.picture.model.Picture;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface PictureRepository extends JpaRepository<Picture, Long> {

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select p from Picture p where p.id in :ids order by p.id")
  List<Picture> lockForMemory(@Param("ids") Collection<Long> ids);

  default java.util.Optional<Picture> lockOne(Long id) {
    return lockForMemory(java.util.List.of(id)).stream().findFirst();
  }

  @Modifying(flushAutomatically = true)
  @Query("""
      update Picture p set p.isDeleted = true where p.id in :ids
        and not exists (select u.id from UserMemory u where u.picture = p)
        and not exists (select i.id from PlaceMemoryImage i where i.picture = p)
        and not exists (select u.id from User u where u.picture = p)
        and not exists (select m.id from Married m where m.picture = p)
      """)
  void markUnusedDeleted(@Param("ids") Collection<Long> ids);
}
