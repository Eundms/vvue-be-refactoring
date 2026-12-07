package com.exciting.vvue.memory;

import com.exciting.vvue.married.model.Married;
import com.exciting.vvue.memory.dto.req.MemoryAddReqDto;
import com.exciting.vvue.memory.dto.res.MemoryAlbumResDto;
import com.exciting.vvue.memory.dto.res.MemoryResDto;
import com.exciting.vvue.user.model.User;

public interface MemoryService {

  Long add(MemoryAddReqDto memoryAddReqDto, User user, Married userMarried);

  MemoryResDto getById(Long memoryId, Long userId);

  void deleteById(Long memoryId, Long userId);

  void deleteForSchedule(Long scheduleId, Long marriedId);

  MemoryAlbumResDto getAllThumbnail(Married married, Long viewer, Long nextCursor, java.time.LocalDate cursorDate, int size);
}
