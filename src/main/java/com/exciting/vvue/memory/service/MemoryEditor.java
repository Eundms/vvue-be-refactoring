package com.exciting.vvue.memory.service;

import com.exciting.vvue.common.exception.ErrorCode;
import com.exciting.vvue.common.exception.VvueException;
import com.exciting.vvue.memory.model.*;
import com.exciting.vvue.picture.model.Picture;
import com.exciting.vvue.picture.repository.PictureRepository;
import com.exciting.vvue.place.dto.req.PlaceReqDto;
import com.exciting.vvue.place.model.Place;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class MemoryEditor {
  private final EntityManager em;
  private final PictureRepository pictures;

  @Transactional
  public void reply(long id, long viewer, String comment, DayMood mood) {
    var visit = em.find(ScheduleMemory.class, id, LockModeType.PESSIMISTIC_WRITE);
    if (visit == null || !visit.getMarried().isMarried(viewer) || visit.getLetterAuthorId() == null)
      throw missing();
    if (!visit.lockedFor(viewer)) return;
    var reply = UserMemory.with(comment.strip(), null, visit,
        em.getReference(com.exciting.vvue.user.model.User.class, viewer));
    reply.changeMood(mood);
    em.persist(reply);
  }

  public record Edit(@NotNull @Size(max=255) String comment, @Positive Long pictureId,
                     @NotNull List<@NotNull @Valid Stop> placeMemories, DayMood mood) {}
  public record Stop(Long entryId, @NotNull @Valid PlaceReqDto place, @NotNull @Min(-1) @Max(5) Float rating,
                     @NotNull @Size(max=255) String comment,
                     @NotNull @Size(max=5) List<@NotNull @Positive Long> pictureIds) {}

  @Transactional
  public void update(long memoryId, long author, Edit edit) {
    var visit = em.find(ScheduleMemory.class, memoryId, LockModeType.PESSIMISTIC_WRITE);
    if (visit == null || !visit.getMarried().isMarried(author)) throw missing();
    var day = visit.getUserMemories().stream().filter(m -> m.getUser().getId() == author)
        .findFirst().orElseThrow(MemoryEditor::missing);
    var stops = edit.placeMemories().stream()
        .filter(row -> MemoryContent.hasPlaceRecord(row.comment(), row.rating(), row.pictureIds())).toList();
    // Older clients omit mood. Only an explicit NONE removes the saved selection.
    var mood = edit.mood() == null ? day.getMood() : edit.mood();
    MemoryContent.requireRecord(edit.comment(), edit.pictureId(), stops, mood);
    Map<Long, PlaceMemory> own = new HashMap<>();
    Set<Long> previous = new HashSet<>();
    if (day.getPicture() != null) previous.add(day.getPicture().getId());
    for (var row : visit.getPlaceMemories()) {
      if (row.getUser().getId() != author) continue;
      own.put(row.getId(), row);
      row.getPlaceMemoryImageList().forEach(image -> previous.add(image.getPicture().getId()));
    }
    Set<Long> requested = new HashSet<>();
    if (edit.pictureId() != null) requested.add(edit.pictureId());
    stops.forEach(row -> requested.addAll(row.pictureIds()));
    Set<Long> locks = new HashSet<>(previous);
    locks.addAll(requested);
    Map<Long, Picture> allowed = new HashMap<>();
    if (!locks.isEmpty()) for (Picture picture : pictures.lockForMemory(locks)) {
      if (requested.contains(picture.getId()) && !picture.belongsTo(
          com.exciting.vvue.picture.model.PictureUsedFor.MARRIED_RELATED, visit.getMarried().getId()))
        throw new VvueException(ErrorCode.PICTURE_NOT_FOUND);
      allowed.put(picture.getId(), picture);
    }
    if (!allowed.keySet().containsAll(requested)) throw new VvueException(ErrorCode.PICTURE_NOT_FOUND);
    day.changeMood(mood);
    day.revise(edit.comment(), allowed.get(edit.pictureId()));
    for (Stop stop : stops) {
      PlaceMemory row;
      if (stop.entryId() == null) {
        row = PlaceMemory.builder().scheduleMemory(visit).user(day.getUser()).rating(stop.rating())
            .placeMemoryImageList(new ArrayList<>()).build();
        visit.getPlaceMemories().add(row);
      } else {
        row = own.remove(stop.entryId());
        if (row == null) throw missing();
      }
      row.revise(resolvePlace(stop.place(), visit.getMarried().getId()), stop.rating(), stop.comment());
      var images = row.getPlaceMemoryImageList();
      images.removeIf(image -> !stop.pictureIds().contains(image.getPicture().getId()));
      Set<Long> kept = new HashSet<>();
      images.forEach(image -> kept.add(image.getPicture().getId()));
      for (Long id : stop.pictureIds()) if (kept.add(id)) {
        images.add(PlaceMemoryImage.builder().placeMemory(row).picture(allowed.get(id)).build());
      }
    }
    visit.getPlaceMemories().removeIf(row -> own.containsKey(row.getId()));
    em.flush();
    previous.removeAll(requested);
    if (!previous.isEmpty()) pictures.markUnusedDeleted(previous);
  }

  private Place resolvePlace(PlaceReqDto request, long coupleId) {
    long id = Place.memoryPlaceId(request, coupleId);
    Place place = em.find(Place.class, id);
    if (place == null) {
      place = id > 0 ? Place.from(request) : Place.named(id, request);
      em.persist(place);
    }
    return place;
  }

  private static VvueException missing() {
    return new VvueException(ErrorCode.MEMORY_NOT_FOUND);
  }
}
