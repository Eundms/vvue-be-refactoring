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

  @Query("""
      select count(m) from ScheduleMemory m where m.letterAuthorId <> :viewer
        and not exists (select u.id from UserMemory u where u.scheduleMemory=m and u.user.id=:viewer)
        and (exists (select u.id from UserMemory u where u.scheduleMemory=m and u.picture.id=:photo)
          or exists (select i.id from PlaceMemoryImage i where i.placeMemory.scheduleMemory=m and i.picture.id=:photo))
      """)
  long hiddenFrom(@Param("photo") Long photo, @Param("viewer") Long viewer);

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
        and not exists (select h.id from HomePhotoPeriod h where h.picture = p)
      """)
  void softDeleteUnused(@Param("ids") Collection<Long> ids);

  @Modifying
  @Query(value = """
      insert into photo_object_lease (object_key, picture_url, check_after)
      select p.url, p.url, unix_timestamp() + 86400 from picture p
      where p.id in (:ids) and p.is_deleted = true and p.url like 'image/%'
      on duplicate key update check_after = photo_object_lease.check_after
      """, nativeQuery = true)
  void trackDeletedObjects(@Param("ids") Collection<Long> ids);

  default void markUnusedDeleted(Collection<Long> ids) {
    softDeleteUnused(ids);
    trackDeletedObjects(ids);
  }
}
