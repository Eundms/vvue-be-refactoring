package com.exciting.vvue.memory;

import com.exciting.vvue.auth.AuthContext;
import com.exciting.vvue.married.MarriedService;
import com.exciting.vvue.married.model.Married;
import com.exciting.vvue.memory.dto.req.MemoryAddReqDto;
import com.exciting.vvue.memory.dto.req.MemoryCreateResDto;
import com.exciting.vvue.memory.dto.res.MemoryAlbumResDto;
import com.exciting.vvue.memory.dto.res.MemoryResDto;
import com.exciting.vvue.user.model.User;
import com.exciting.vvue.memory.repository.jpa.UserMemoryJpaRepository;
import com.exciting.vvue.memory.repository.jpa.PlaceMemoryJpaRepository;
import com.exciting.vvue.common.exception.ErrorCode;
import com.exciting.vvue.common.exception.VvueException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PutMapping;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequestMapping("/memory")
@RequiredArgsConstructor
public class MemoryController implements MemoryApi {

  private final com.exciting.vvue.notification.NotificationService notifications;
  private final MemoryService memoryService;
  private final MarriedService marriedService;

  private final UserMemoryJpaRepository dayNotes;
  private final PlaceMemoryJpaRepository placeNotes;

  public enum NoteKind { day, place }
  public record EditNote(@NotBlank @Size(max = 255) String comment) {}

  @PutMapping("/{memoryId}/notes/{kind}/{entryId}")
  @Transactional
  public void editNote(@PathVariable Long memoryId, @PathVariable NoteKind kind,
      @PathVariable Long entryId, @Valid @RequestBody EditNote note) {
    Long authorId = AuthContext.getUserId();
    int updated = switch (kind) {
      case day -> dayNotes.editOwnComment(memoryId, entryId, authorId, note.comment().strip());
      case place -> placeNotes.editOwnComment(memoryId, entryId, authorId, note.comment().strip());
    };
    if (updated == 0) throw new VvueException(ErrorCode.MEMORY_NOT_FOUND);
  }

  private final com.exciting.vvue.memory.service.MemoryEditor editor;

  public record Reply(@NotBlank @Size(max = 255) String comment, com.exciting.vvue.memory.model.DayMood mood) {}

  @PostMapping("/{memoryId}/reply")
  public void reply(@PathVariable Long memoryId, @Valid @RequestBody Reply note) {
    editor.reply(memoryId, AuthContext.getUserId(), note.comment(), note.mood());
  }

  @PutMapping("/{memoryId}")
  public void updateMemory(@PathVariable Long memoryId,
      @Valid @RequestBody com.exciting.vvue.memory.service.MemoryEditor.Edit request) {
    editor.update(memoryId, AuthContext.getUserId(), request);
  }

  // A dedicated route ensures older API pods cannot silently publish a locked letter.
  @PostMapping("/letters")
  @Transactional(isolation = Isolation.READ_COMMITTED)
  public MemoryCreateResDto addLetter(@RequestBody @Validated MemoryAddReqDto request) {
    request.setTogether(true);
    return addMemory(request);
  }

  @PostMapping
  @Override
  @Transactional(isolation = Isolation.READ_COMMITTED)
  public MemoryCreateResDto addMemory(@RequestBody @Validated MemoryAddReqDto memoryAddReqDto) {
    Long userId = AuthContext.getUserId();

    Married userMarried = marriedService.getMarriedByUserIdWithDetails(userId);
    User user =
        userMarried.getFirst().getId().equals(userId) ? userMarried.getFirst() : userMarried.getSecond();

    Long memoryId = memoryService.add(memoryAddReqDto, user, userMarried);
    notifications.send(java.util.List.of(userMarried.getPeerId(userId)),
        com.exciting.vvue.notification.model.EventType.MEMORY_CREATED, null,
        new String[]{memoryAddReqDto.getScheduleName()}, "/memory/" + memoryId);
    return new MemoryCreateResDto(memoryId);
  }

  @GetMapping("/{scheduleMemoryId}")
  @Override
  public MemoryResDto getMemory(@PathVariable Long scheduleMemoryId) {
    Long userId = AuthContext.getUserId();
    return memoryService.getById(scheduleMemoryId, userId);
  }

  @DeleteMapping("/{memoryId}")
  @Override
  public void deleteMemory(@PathVariable Long memoryId) {
    Long userId = AuthContext.getUserId();
    memoryService.deleteById(memoryId, userId);
  }

  @GetMapping
  @Override
  public MemoryAlbumResDto getAllMemory(Long nextCursor, @org.springframework.web.bind.annotation.RequestParam(required = false) java.time.LocalDate cursorDate, @org.springframework.web.bind.annotation.RequestParam(defaultValue = "20") int size) {
    Long userId = AuthContext.getUserId();
    Married married = marriedService.getMarriedByUserIdWithDetails(userId);
    return memoryService.getAllThumbnail(married, userId, nextCursor, cursorDate, com.exciting.vvue.common.paging.PageSize.checked(size));
  }
}
