package com.exciting.vvue.memory.repository.jpa;

import com.exciting.vvue.memory.model.UserMemory;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

@Repository
public interface UserMemoryJpaRepository extends JpaRepository<UserMemory, Long> {

  @Modifying
  @Query("""
      update UserMemory m set m.comment = :comment
      where m.id = :entryId and m.user.id = :authorId and m.scheduleMemory.id = :memoryId
        and m.scheduleMemory.id in (
          select s.id from ScheduleMemory s where s.id = :memoryId
            and (s.married.first.id = :authorId or s.married.second.id = :authorId))
      """)
  int editOwnComment(Long memoryId, Long entryId, Long authorId, String comment);

  @Query("select um from UserMemory um where um.user.id=:userId and um.scheduleMemory.id=:scheduleMemoryId and um.scheduleMemory.occurrence.visitDate = :cur")
  UserMemory findByUserIdAndScheduleMemoryId(Long userId, Long scheduleMemoryId, LocalDate cur);

  @EntityGraph(value = "UserMemory.withDetails", type = EntityGraph.EntityGraphType.LOAD)
  List<UserMemory> findByScheduleMemory_Id(Long scheduleMemoryId);
}
