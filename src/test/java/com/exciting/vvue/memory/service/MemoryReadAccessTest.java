package com.exciting.vvue.memory.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.exciting.vvue.common.exception.ErrorCode;
import com.exciting.vvue.common.exception.VvueException;
import com.exciting.vvue.married.model.Married;
import com.exciting.vvue.memory.model.ScheduleMemory;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class MemoryReadAccessTest {
  @Mock ScheduleMemoryRepository memories;
  @Mock UserMemoryRepository notes;
  @Mock PlaceMemoryRepository places;
  @InjectMocks MemoryServiceImpl service;

  @Test void anotherCouplesMemoryIsRejectedBeforeReadingNotesAndPlaces() {
    var visit = mock(ScheduleMemory.class);
    var couple = mock(Married.class);
    when(memories.findById(10L)).thenReturn(Optional.of(visit));
    when(visit.getMarried()).thenReturn(couple);
    when(couple.isMarried(3L)).thenReturn(false);
    assertThatThrownBy(() -> service.getById(10L, 3L))
        .isInstanceOfSatisfying(VvueException.class,
            error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.FORBIDDEN_ACCESS));
    verifyNoInteractions(notes, places);
  }
}
