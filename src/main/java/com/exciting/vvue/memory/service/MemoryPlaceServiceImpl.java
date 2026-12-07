package com.exciting.vvue.memory.service;

import com.exciting.vvue.memory.MemoryPlaceService;
import com.exciting.vvue.memory.dto.MemoryPlaceFindDto;
import com.exciting.vvue.memory.dto.res.MemoryAtPlaceDto;
import com.exciting.vvue.memory.dto.res.PlaceMemoryToMapDto;
import com.exciting.vvue.memory.model.PlaceMemory;
import com.exciting.vvue.memory.repository.jpa.PlaceMemoryJpaRepository;
import com.exciting.vvue.picture.dto.PictureDto;
import com.exciting.vvue.place.dto.res.PlaceResDto;
import com.exciting.vvue.common.exception.ErrorCode;
import com.exciting.vvue.common.exception.VvueException;
import com.exciting.vvue.memory.model.MapPlaceLink;
import com.exciting.vvue.memory.repository.jpa.MapPlaceLinkRepository;
import com.exciting.vvue.place.repository.jpa.PlaceJpaRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;

@AllArgsConstructor
@Service
public class MemoryPlaceServiceImpl implements MemoryPlaceService {

  private final PlaceMemoryJpaRepository placeMemoryJpaRepository;

  private final PlaceJpaRepository places;
  private final MapPlaceLinkRepository links;

  @Override
  @org.springframework.transaction.annotation.Transactional
  public void link(Long marriedId, Long sourceId, MapPlaceLink.Destination destination, Long previousKakaoId) {
    var existing = lockedLink(marriedId, sourceId);
    if (previousKakaoId != null) {
      var link = existing.filter(row -> row.getKakaoId().equals(previousKakaoId))
          .orElseThrow(() -> new VvueException(ErrorCode.PLACE_LINK_CHANGED));
      link.changeDestination(destination);
    } else if (existing.isEmpty()) {
      links.save(new MapPlaceLink(marriedId, sourceId, destination));
    } else if (!existing.get().getKakaoId().equals(destination.kakaoId())) {
      throw new VvueException(ErrorCode.PLACE_LINK_CHANGED);
    }
  }

  @Override
  @org.springframework.transaction.annotation.Transactional
  public void unlink(Long marriedId, Long sourceId, Long previousKakaoId) {
    lockedLink(marriedId, sourceId).ifPresent(link -> {
      if (!link.getKakaoId().equals(previousKakaoId)) throw new VvueException(ErrorCode.PLACE_LINK_CHANGED);
      links.delete(link);
    });
  }

  private java.util.Optional<MapPlaceLink> lockedLink(Long marriedId, Long sourceId) {
    if (sourceId >= 0) throw new VvueException(ErrorCode.BAD_REQUEST);
    places.lockRecordedPlace(sourceId, marriedId).orElseThrow(() -> new VvueException(ErrorCode.PLACE_NOT_FOUND));
    return links.findByMarriedIdAndSourceId(marriedId, sourceId);
  }

  @Override
  @org.springframework.transaction.annotation.Transactional(readOnly = true)
  public List<PlaceMemoryToMapDto> getMemoriablePlaceByMarriedId(Long marriedId, Long viewer,
      MemoryPlaceFindDto findCondition) {
    List<PlaceMemory> placeMemories = placeMemoryJpaRepository.findAllByMarriedId(marriedId);

    Map<Long, Long> destinations = new java.util.HashMap<>();
    Map<Long, PlaceResDto> displayPlaces = new java.util.HashMap<>();
    for (var link : links.findByMarriedIdOrderById(marriedId)) {
      destinations.put(link.getSourceId(),link.getKakaoId());
      displayPlaces.putIfAbsent(link.getKakaoId(),link.mapPlace());
    }
    for (var row : placeMemories) {
      var place = row.getPlace();
      if (!destinations.containsKey(place.getId()))
        displayPlaces.put(place.getId(),PlaceResDto.from(place));
    }
    Map<Long, List<PlaceMemory>> groupedByPlaceId = placeMemories.stream()
        .collect(Collectors.groupingBy(pm -> destinations.getOrDefault(pm.getPlace().getId(),pm.getPlace().getId())));
    List<PlaceMemoryToMapDto> placeMemoryToMapDtos = groupedByPlaceId.entrySet().stream()
        .map(entry -> {
          Long placeId = entry.getKey();
          List<PlaceMemory> placeMemoryList = entry.getValue();
          // 3. 각 장소에 대한 PlaceResDto 생성 (모든 PlaceMemory의 장소 정보를 바탕으로 하나의 DTO 생성)
          PlaceResDto placeResDto = displayPlaces.get(placeId);
          Map<Long, List<PlaceMemory>> groupedByScheduleId = placeMemoryList.stream()
              .collect(Collectors.groupingBy(pm -> pm.getScheduleMemory().getId()));
          List<MemoryAtPlaceDto> memoryAtPlaceDtos = groupedByScheduleId.entrySet().stream()
              .map(scheduleEntry -> {
                Long scheduleId = scheduleEntry.getKey();
                List<PlaceMemory> scheduleMemoryList = scheduleEntry.getValue();
                var visit = scheduleMemoryList.get(0).getScheduleMemory();
                if (visit.lockedFor(viewer)) return new MemoryAtPlaceDto(scheduleId, visit.getScheduleName(),
                    visit.getScheduleDate(), List.of(), List.of(), null, visit.letterSender());
                var photos = scheduleMemoryList.stream()
                    .flatMap(pm -> pm.getPlaceMemoryImageList().stream())
                    .sorted(Comparator.comparing(image -> image.getId()))
                    .map(image -> PictureDto.from(image.getPicture()))
                    .toList();
                var reviews = scheduleMemoryList.stream()
                    .filter(pm -> pm.getComment() != null && !pm.getComment().isBlank())
                    .sorted(Comparator.comparing(PlaceMemory::getId))
                    .map(pm -> new MemoryAtPlaceDto.Review(pm.getUser().getId(), pm.getUser().getNickname(), pm.getComment()))
                    .toList();
                var cover = photos.isEmpty() ? visit.getUserMemories().stream()
                    .filter(memory -> memory.getPicture() != null)
                    .min(Comparator.comparing(memory -> memory.getId()))
                    .map(memory -> PictureDto.from(memory.getPicture())).orElse(null) : null;
                return new MemoryAtPlaceDto(scheduleId, visit.getScheduleName(), visit.getScheduleDate(),
                    photos, reviews, cover, null);
              })
              .sorted(Comparator.comparing(MemoryAtPlaceDto::getScheduleDate)
                  .thenComparing(MemoryAtPlaceDto::getMemoryId).reversed())
              .toList();
          var sources = placeMemoryList.stream().filter(row -> !row.getScheduleMemory().lockedFor(viewer))
              .map(PlaceMemory::getPlace).filter(place -> destinations.containsKey(place.getId()))
              .map(place -> new PlaceMemoryToMapDto.Source(place.getId().toString(), place.getPlaceName()))
              .distinct().sorted(Comparator.comparing(PlaceMemoryToMapDto.Source::placeName)
                  .thenComparing(PlaceMemoryToMapDto.Source::id)).toList();
          return new PlaceMemoryToMapDto(sources, placeResDto, memoryAtPlaceDtos);
        }).collect(Collectors.toCollection(java.util.ArrayList::new));

    if (findCondition != null && findCondition.getX() != null && findCondition.getY() != null) {
      BigDecimal x = findCondition.getX();
      BigDecimal y = findCondition.getY();
      placeMemoryToMapDtos.sort(Comparator.comparing(dto
          -> dto.getPlace().getX() == null || dto.getPlace().getY() == null ? Double.POSITIVE_INFINITY
          : calculateHaversineDistance(x, y, new BigDecimal(dto.getPlace().getX()),
          new BigDecimal(dto.getPlace().getY()))
      ));
    }
    return placeMemoryToMapDtos;
  }

  public double calculateHaversineDistance(BigDecimal x, BigDecimal y, BigDecimal placeLat,
      BigDecimal placeLon) {
    final double EARTH_RADIUS = 6371.0; // 지구 반지름 (단위: km)

    // 위도, 경도를 라디안으로 변환
    double lat1 = x.doubleValue();  // 주어진 x (위도)
    double lon1 = y.doubleValue();  // 주어진 y (경도)
    double lat2 = placeLat.doubleValue();  // 장소의 위도
    double lon2 = placeLon.doubleValue();  // 장소의 경도

    // 라디안으로 변환
    lat1 = Math.toRadians(lat1);
    lon1 = Math.toRadians(lon1);
    lat2 = Math.toRadians(lat2);
    lon2 = Math.toRadians(lon2);

    // 위도와 경도의 차이
    double dLat = lat2 - lat1;
    double dLon = lon2 - lon1;

    // Haversine 공식 계산
    double a = Math.sin(dLat / 2) * Math.sin(dLat / 2) +
        Math.cos(lat1) * Math.cos(lat2) *
            Math.sin(dLon / 2) * Math.sin(dLon / 2);
    double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));

    // 거리 계산 (km 단위)
    return EARTH_RADIUS * c;
  }

}
