package com.exciting.vvue.cycle.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

import com.exciting.vvue.cycle.domain.CycleDisplay;
import com.exciting.vvue.cycle.dto.request.DisplayEdit;
import com.exciting.vvue.cycle.repository.CycleRepository;
import com.exciting.vvue.married.MarriedService;
import java.time.Clock;
import org.junit.jupiter.api.Test;

class CycleServiceTest {
  @Test
  void disconnectedViewerCannotReadOrWriteStoredDates() {
    var repository = mock(CycleRepository.class);
    var service = new CycleService(repository, mock(MarriedService.class), Clock.systemUTC());
    var display = new CycleDisplay(true, true, false, false, false);
    assertEquals(CycleService.Rejection.FORBIDDEN,
        service.updateDisplay(1L, new DisplayEdit(1L, 0, 3L, display)));
    service.get(1L);
    verifyNoInteractions(repository);
  }
}
