package com.exciting.vvue.memory.service;

import com.exciting.vvue.common.exception.ErrorCode;
import com.exciting.vvue.common.exception.VvueException;
import com.exciting.vvue.married.model.Married;
import com.exciting.vvue.memory.MemoryService;
import com.exciting.vvue.memory.dto.MemoryAlbumDataDto;
import com.exciting.vvue.memory.dto.req.MemoryAddReqDto;
import com.exciting.vvue.memory.dto.req.PlaceMemoryReqDto;
import com.exciting.vvue.memory.dto.res.MemoryAlbumResDto;
import com.exciting.vvue.memory.dto.res.MemoryResDto;
import com.exciting.vvue.memory.model.PlaceMemory;
import com.exciting.vvue.memory.model.PlaceMemoryImage;
import com.exciting.vvue.memory.model.ScheduleMemory;
import com.exciting.vvue.memory.model.UserMemory;
import com.exciting.vvue.picture.model.Picture;
import com.exciting.vvue.picture.repository.PictureRepository;
import com.exciting.vvue.place.model.Place;
import com.exciting.vvue.place.repository.PlaceRepositoryImpl;
import com.exciting.vvue.schedule.repository.ScheduleRepositoryImpl;
import com.exciting.vvue.user.model.User;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class MemoryServiceImpl implements MemoryService {

  private final ScheduleRepositoryImpl scheduleRepository;

  private final ScheduleMemoryRepository scheduleMemoryRepository;
  private final UserMemoryRepository userMemoryRepository;

  private final PlaceMemoryRepository placeMemoryRepository;
  private final PlaceMemoryImageRepository placeMemoryImageRepository;

  private final PictureRepository pictureRepository;
  private final PlaceRepositoryImpl placeRepository;

  @Override
  @Transactional
  public Long add(MemoryAddReqDto memoryAddReqDto, User user, Married userMarried) {
    Long scheduleId = memoryAddReqDto.getScheduleId();

    var schedule = scheduleRepository.lockById(scheduleId)
        .filter(candidate -> candidate.getMarried().getId().equals(userMarried.getId()))
        .orElseThrow(
            () -> new VvueException(ErrorCode.SCHEDULE_NOT_FOUND));

    if (schedule.getPersonalOwnerId() != null) throw new VvueException(ErrorCode.FORBIDDEN_ACCESS);
    // ScheduleMemory 저장
    LocalDate day = LocalDate.parse(memoryAddReqDto.getScheduleDate(),
        DateTimeFormatter.ofPattern("yyyy-MM-dd"));
    if (!com.exciting.vvue.schedule.model.ScheduleOccurrences.occursOn(schedule, day)) {
      throw new VvueException(ErrorCode.BAD_REQUEST);
    }
    Long requestedVisit = memoryAddReqDto.getOccurrenceId();
    if (requestedVisit != null) {
      var visit = schedule.visitOn(day);
      if (visit == null || !requestedVisit.equals(visit.getId())) {
        throw new VvueException(ErrorCode.BAD_REQUEST);
      }
    }
    ScheduleMemory scheduleMemory = scheduleMemoryRepository.findByScheduleIdAndMarriedIdAndDate(
        scheduleId, userMarried.getId(), day);
    // A concurrent first writer may have already chosen immediate sharing.
    // Reject a stale private submission before persisting its text or pictures.
    if (scheduleMemory != null && memoryAddReqDto.isTogether()) {
      throw new VvueException(ErrorCode.BAD_REQUEST);
    }
    if (scheduleMemory == null) { // 부부 중 아무도 작성하지 않음
      scheduleMemory = scheduleMemoryRepository.save(
          ScheduleMemory.with(schedule.occurrenceFor(day), userMarried));
      if (memoryAddReqDto.isTogether()) {
        scheduleMemory.setLetterAuthorId(user.getId());
        scheduleMemory.setPreviewPalette(memoryAddReqDto.getPreviewPalette());
      }
    }
    if (scheduleMemory.getLetterAuthorId() != null && !org.springframework.util.StringUtils.hasText(memoryAddReqDto.getComment()))
      throw new VvueException(ErrorCode.BAD_REQUEST);

    // UserMemory 저장
    UserMemory userMemory = userMemoryRepository.findByUserIdAndScheduleMemoryId(user.getId(),
        scheduleMemory.getId(), scheduleMemory.getScheduleDate());
    if (userMemory != null) {
      throw new VvueException(ErrorCode.USER_MEMORY_ALREADY_EXISTS);
    }
    String comment = memoryAddReqDto.getComment();
    List<PlaceMemoryReqDto> places = memoryAddReqDto.getPlaceMemories();
    List<PlaceMemoryReqDto> placeMemoryReqDtos = places == null ? List.of() : places.stream()
        .filter(row -> MemoryContent.hasPlaceRecord(row.getComment(), row.getRating(), row.getPictureIds())).toList();
    MemoryContent.requireRecord(comment, memoryAddReqDto.getPictureId(), placeMemoryReqDtos, memoryAddReqDto.getMood());
    Set<Long> pictureIds = placeMemoryReqDtos.stream()
        .flatMap(req -> req.getPictureIds().stream()).collect(Collectors.toSet());
    if (memoryAddReqDto.getPictureId() != null) pictureIds.add(memoryAddReqDto.getPictureId());
    Map<Long, Picture> pictureMap = pictureIds.isEmpty() ? Map.of() : pictureRepository.lockForMemory(pictureIds).stream()
        .collect(Collectors.toMap(Picture::getId, Function.identity()));
    Picture userMemoryPicture = memoryAddReqDto.getPictureId() == null ? null : pictureMap.get(memoryAddReqDto.getPictureId());
    if (pictureMap.size() != pictureIds.size() || pictureMap.values().stream()
        .anyMatch(photo -> !photo.belongsTo(com.exciting.vvue.picture.model.PictureUsedFor.MARRIED_RELATED, userMarried.getId()))) {
      throw new VvueException(ErrorCode.PICTURE_NOT_FOUND);
    }

    var record = UserMemory.with(comment == null ? "" : comment, userMemoryPicture, scheduleMemory, user);
    record.changeMood(memoryAddReqDto.getMood());
    userMemoryRepository.save(record);

    // PlaceMemory 저장
    // 미리 Place 및 Picture 조회
    Set<Long> placeIds = placeMemoryReqDtos.stream()
        .map(req -> Place.memoryPlaceId(req.getPlace(), userMarried.getId()))
        .collect(Collectors.toSet());
    Map<Long, Place> placeMap = placeRepository.findAllById(new ArrayList<>(placeIds)).stream()
        .collect(Collectors.toMap(Place::getId, Function.identity()));
    List<PlaceMemory> placeMemories = new ArrayList<>();
    List<PlaceMemoryImage> placeMemoryImages = new ArrayList<>();
    for (PlaceMemoryReqDto placeMemoryReqDto : placeMemoryReqDtos) {
      Long placeId = Place.memoryPlaceId(placeMemoryReqDto.getPlace(), userMarried.getId());
      Place place = placeMap.computeIfAbsent(placeId, id -> placeRepository.save(id > 0
          ? Place.from(placeMemoryReqDto.getPlace())
          : Place.named(id, placeMemoryReqDto.getPlace())));

      PlaceMemory placeMemory = PlaceMemory.with(placeMemoryReqDto, scheduleMemory, place, user);
      placeMemories.add(placeMemory);
      for (Long pictureId : placeMemoryReqDto.getPictureIds()) {
        Picture picture = pictureMap.get(pictureId);
        if (picture != null) {
          placeMemoryImages.add(PlaceMemoryImage.builder()
              .picture(picture)
              .placeMemory(placeMemory)
              .build());
        }
      }
    }

    // Batch Save
    placeMemoryRepository.saveAll(placeMemories);
    placeMemoryImageRepository.saveAll(placeMemoryImages);

    return scheduleMemory.getId();
  }

  @Override
  public MemoryResDto getById(Long scheduleMemoryId, Long userId) {

    /*
     * {id:, scheduleId:, scheduleName:, scheduleDate:,
     *   userMemories:[
     *       { id: , user:{id:, nickname:, email:, profile:{id:, url:} } , picture: {id:, url:} , comment: },
     *       { id: , user:{id:, nickname:, email:, profile:{id:, url:} } , picture: {id:, url:} , comment: }
     *   ],
     *   placeMemories:[
     *       { placeId : 1,
     *          //TODO: place명 추가
     *         comments : [
     *              {
     *                  id : 1,
     *                  rating : 1.5,
     *                  comment : "",
     *                  userDto : {
     *                      id : 1,
     *                      nickname:,
     *                      picture: { id: , url: }
     *                  }
     *              }
     *          ]
     *       }
     *   ]
     * }
     * */
    // {id:, scheduleId:, scheduleName:, scheduleDate:,
    Optional<ScheduleMemory> scheduleMemory = scheduleMemoryRepository.findById(
        scheduleMemoryId);
    if (scheduleMemory.isEmpty()) {
      throw new VvueException(ErrorCode.MEMORY_NOT_FOUND);
    }
    if (!scheduleMemory.get().getMarried().isMarried(userId)) {
      throw new VvueException(ErrorCode.FORBIDDEN_ACCESS);
    }
    if (scheduleMemory.get().lockedFor(userId)) {
      var dto = MemoryResDto.from(scheduleMemory.get(), List.of(), List.of());
      dto.setLetterSender(scheduleMemory.get().letterSender());
      return dto;
    }
    List<UserMemory> userMemories = userMemoryRepository.findByScheduleMemory_Id(scheduleMemoryId);
    List<PlaceMemory> placeMemories = placeMemoryRepository.findByScheduleMemory_Id(
        scheduleMemoryId);
    return MemoryResDto.from(scheduleMemory.get(), userMemories, placeMemories);

  }

  @Override
  public void deleteById(Long memoryId, Long userId) {
    Optional<ScheduleMemory> scheduleMemory = scheduleMemoryRepository.findById(
        memoryId);
    if (scheduleMemory.isEmpty()) {
      throw new VvueException(ErrorCode.MEMORY_NOT_FOUND);
    }
    if (!scheduleMemory.get().getMarried().isMarried(userId)) {
      throw new VvueException(ErrorCode.FORBIDDEN_ACCESS);
    }
    if (scheduleMemory.get().lockedFor(userId)) throw new VvueException(ErrorCode.FORBIDDEN_ACCESS);
    deleteVisit(scheduleMemory.get());
  }

  @Override
  public void deleteForSchedule(Long scheduleId, Long marriedId) {
    scheduleMemoryRepository.findVisitsForSchedule(scheduleId, marriedId).forEach(this::deleteVisit);
  }

  private void deleteVisit(ScheduleMemory visit) {
    Set<Long> photos = new HashSet<>();
    visit.getUserMemories().stream().filter(entry -> entry.getPicture() != null).forEach(entry -> photos.add(entry.getPicture().getId()));
    visit.getPlaceMemories().forEach(place -> place.getPlaceMemoryImageList()
        .forEach(image -> photos.add(image.getPicture().getId())));

    if (!photos.isEmpty()) pictureRepository.lockForMemory(photos);
    scheduleMemoryRepository.deleteById(visit.getId());
    if (!photos.isEmpty()) pictureRepository.markUnusedDeleted(photos);
  }

  @Override
  public MemoryAlbumResDto getAllThumbnail(Married married, Long viewer, Long nextCursor, java.time.LocalDate cursorDate,
      int size) {
    List<ScheduleMemory> scheduleMemories = scheduleMemoryRepository.findByMarriedIdWithCursor(
        married.getId(), nextCursor, cursorDate, size + 1);

    List<MemoryAlbumDataDto> res = scheduleMemories.stream().limit(size)
        .map(x -> {
          if (x.lockedFor(viewer)) return new MemoryAlbumDataDto(x.getId(), "", x.getScheduleName(),
              x.getScheduleDate(), "", x.letterSender(), x.getPreviewPalette());
          String imgUrl = "";
          for (UserMemory userMemory : x.getUserMemories()) {
            if (userMemory.getPicture() != null) imgUrl = userMemory.getPicture().getUrl();
          }
          if (imgUrl.isEmpty()) imgUrl = x.getPlaceMemories().stream()
              .sorted(java.util.Comparator.comparing(PlaceMemory::getId))
              .flatMap(place -> place.getPlaceMemoryImageList().stream().sorted(java.util.Comparator.comparing(PlaceMemoryImage::getId)))
              .map(image -> image.getPicture().getUrl()).findFirst().orElse("");
          String note = x.getUserMemories().stream().map(UserMemory::getComment)
              .filter(org.springframework.util.StringUtils::hasText).findFirst()
              .orElseGet(() -> x.getPlaceMemories().stream().map(PlaceMemory::getComment)
                  .filter(org.springframework.util.StringUtils::hasText).findFirst().orElse(""));
          return new MemoryAlbumDataDto(x.getId(), imgUrl, x.getScheduleName(), x.getScheduleDate(), note, null, null);
        })
        .toList();

    if (res.isEmpty()) {
      return MemoryAlbumResDto.builder().hasNext(false).build();
    }

    Long lastCursorId = res.getLast().getScheduleMemoryId();
    boolean hasNext = scheduleMemories.size() > size;

    return MemoryAlbumResDto.builder()
        .allMemories(res)
        .lastCursorId(lastCursorId)
        .hasNext(hasNext)
        .build();
  }
}
