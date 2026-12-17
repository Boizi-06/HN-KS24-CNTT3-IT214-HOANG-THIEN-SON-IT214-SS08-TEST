package com.pawcare.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.pawcare.dto.CompleteStayRequest;
import com.pawcare.dto.RescheduleStayRequest;
import com.pawcare.exception.ApiException;
import com.pawcare.model.KennelType;
import com.pawcare.model.RescheduleHistory;
import com.pawcare.model.Stay;
import com.pawcare.model.StayStatus;
import com.pawcare.repository.RescheduleHistoryRepository;
import com.pawcare.repository.StayRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
class StayServiceTest {
  @Mock
  private StayRepository stayRepository;

  @Mock
  private RescheduleHistoryRepository rescheduleHistoryRepository;

  private StayService stayService;

  @BeforeEach
  void setUp() {
    stayService = new StayService(stayRepository, rescheduleHistoryRepository, "2026-12-20");
  }

  private Stay makeStay(long id, String pet, KennelType type, String date, int nights, StayStatus status) {
    Stay s = new Stay();
    s.setId(id);
    s.setPetName(pet);
    s.setOwnerName("Owner " + id);
    s.setKennelType(type);
    s.setCheckInDate(LocalDate.parse(date));
    s.setNights(nights);
    s.setTotalPrice(type.getPricePerNight() * nights);
    s.setStatus(status);
    return s;
  }

  @Test
  void filterByPetNameTrimCaseInsensitiveAndInvalidStatusReturns400() {
    Stay milo = makeStay(1, "Milo", KennelType.SMALL, "2026-12-25", 2, StayStatus.BOOKED);
    Stay kiki = makeStay(4, "Kiki", KennelType.SMALL, "2026-12-28", 1, StayStatus.CANCELLED);
    when(stayRepository.findAllByOrderByIdAsc()).thenReturn(List.of(milo, kiki));

    List<Stay> found = stayService.listStays("BOOKED", "  milo  ");
    assertEquals(1, found.size());
    assertEquals("Milo", found.get(0).getPetName());

    ApiException ex = assertThrows(ApiException.class, () -> stayService.listStays("UNKNOWN", null));
    assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
  }

  @Test
  void cancelStayRules() {
    Stay booked = makeStay(1, "Milo", KennelType.SMALL, "2026-12-25", 2, StayStatus.BOOKED);
    when(stayRepository.findById(1L)).thenReturn(Optional.of(booked));
    when(stayRepository.save(any(Stay.class))).thenAnswer(inv -> inv.getArgument(0));
    Stay cancelled = stayService.cancelStay(1L);
    assertEquals(StayStatus.CANCELLED, cancelled.getStatus());

    Stay alreadyCancelled = makeStay(4, "Kiki", KennelType.SMALL, "2026-12-28", 1, StayStatus.CANCELLED);
    when(stayRepository.findById(4L)).thenReturn(Optional.of(alreadyCancelled));
    assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class, () -> stayService.cancelStay(4L)).getStatus());

    Stay completed = makeStay(5, "Max", KennelType.LARGE, "2026-12-15", 2, StayStatus.COMPLETED);
    when(stayRepository.findById(5L)).thenReturn(Optional.of(completed));
    assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class, () -> stayService.cancelStay(5L)).getStatus());

    when(stayRepository.findById(999L)).thenReturn(Optional.empty());
    assertEquals(HttpStatus.NOT_FOUND, assertThrows(ApiException.class, () -> stayService.cancelStay(999L)).getStatus());
  }

  @Test
  void rescheduleFeeTiersAndCapacityPerKennelType() {
    // 5 days notice -> fee 0
    Stay milo = makeStay(1, "Milo", KennelType.SMALL, "2026-12-25", 2, StayStatus.BOOKED);
    when(stayRepository.findById(1L)).thenReturn(Optional.of(milo));
    when(stayRepository.countByCheckInDateAndKennelTypeAndStatus(LocalDate.parse("2026-12-27"), KennelType.SMALL, StayStatus.BOOKED))
        .thenReturn(0L);
    when(stayRepository.save(any(Stay.class))).thenAnswer(inv -> inv.getArgument(0));
    when(rescheduleHistoryRepository.findByStayIdOrderByIdAsc(1L)).thenReturn(List.of(new RescheduleHistory()));

    RescheduleStayRequest req1 = new RescheduleStayRequest();
    req1.setNewDate("2026-12-27");
    Map<String, Object> res1 = stayService.rescheduleStay(1L, req1);
    assertEquals(0, res1.get("fee"));
    assertEquals(1, ((Stay) res1.get("stay")).getRescheduleCount());

    // 2 days notice -> 15% of 600,000 = 90,000
    Stay bong = makeStay(2, "Bong", KennelType.SMALL, "2026-12-22", 3, StayStatus.BOOKED);
    when(stayRepository.findById(2L)).thenReturn(Optional.of(bong));
    when(stayRepository.countByCheckInDateAndKennelTypeAndStatus(LocalDate.parse("2026-12-27"), KennelType.SMALL, StayStatus.BOOKED))
        .thenReturn(1L);
    when(rescheduleHistoryRepository.findByStayIdOrderByIdAsc(2L)).thenReturn(List.of(new RescheduleHistory()));

    Map<String, Object> res2 = stayService.rescheduleStay(2L, req1);
    assertEquals(90_000, res2.get("fee"));

    // 0 days notice -> 30% of 500,000 = 150,000; LARGE allowed on 2026-12-26 even if SMALL is full
    Stay lucky = makeStay(3, "Lucky", KennelType.LARGE, "2026-12-20", 2, StayStatus.BOOKED);
    when(stayRepository.findById(3L)).thenReturn(Optional.of(lucky));
    when(stayRepository.countByCheckInDateAndKennelTypeAndStatus(LocalDate.parse("2026-12-26"), KennelType.LARGE, StayStatus.BOOKED))
        .thenReturn(0L);
    when(rescheduleHistoryRepository.findByStayIdOrderByIdAsc(3L)).thenReturn(List.of(new RescheduleHistory()));

    RescheduleStayRequest req26 = new RescheduleStayRequest();
    req26.setNewDate("2026-12-26");
    Map<String, Object> res3 = stayService.rescheduleStay(3L, req26);
    assertEquals(150_000, res3.get("fee"));

    // Past check-in date -> 409
    Stay gau = makeStay(12, "Gau", KennelType.LARGE, "2026-12-18", 3, StayStatus.BOOKED);
    when(stayRepository.findById(12L)).thenReturn(Optional.of(gau));
    assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class, () -> stayService.rescheduleStay(12L, req1)).getStatus());

    // Invalid calendar date -> 400
    RescheduleStayRequest badDate = new RescheduleStayRequest();
    badDate.setNewDate("2026-02-31");
    assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ApiException.class, () -> stayService.rescheduleStay(1L, badDate)).getStatus());
  }

  @Test
  void completeStayDiscountsAndDailyReport() {
    when(stayRepository.save(any(Stay.class))).thenAnswer(inv -> inv.getArgument(0));

    // Rex: 5 nights LARGE = 1,250,000 -> PAW10 capped at 100,000
    Stay rex = makeStay(14, "Rex", KennelType.LARGE, "2026-12-16", 5, StayStatus.BOOKED);
    when(stayRepository.findById(14L)).thenReturn(Optional.of(rex));
    CompleteStayRequest paw10 = new CompleteStayRequest();
    paw10.setLoyaltyCode("PAW10");
    Stay completedRex = stayService.completeStay(14L, paw10);
    assertEquals(100_000, completedRex.getDiscount());
    assertEquals(1_150_000, completedRex.getFinalAmount());
    assertEquals(LocalDate.parse("2026-12-20"), completedRex.getCompletedDate());

    // Pi: 2 nights SMALL = 400,000 + totalFee 60,000, no code -> 460,000
    Stay pi = makeStay(16, "Pi", KennelType.SMALL, "2026-12-17", 2, StayStatus.BOOKED);
    pi.setTotalFee(60_000);
    when(stayRepository.findById(16L)).thenReturn(Optional.of(pi));
    Stay completedPi = stayService.completeStay(16L, new CompleteStayRequest());
    assertEquals(0, completedPi.getDiscount());
    assertEquals(460_000, completedPi.getFinalAmount());

    // Coco: 1 night with PAW10 -> 400
    Stay coco = makeStay(13, "Coco", KennelType.SMALL, "2026-12-18", 1, StayStatus.BOOKED);
    when(stayRepository.findById(13L)).thenReturn(Optional.of(coco));
    assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ApiException.class, () -> stayService.completeStay(13L, paw10)).getStatus());

    // Lu: checkInDate 2026-12-21 > TODAY -> 409
    Stay lu = makeStay(15, "Lu", KennelType.SMALL, "2026-12-21", 2, StayStatus.BOOKED);
    when(stayRepository.findById(15L)).thenReturn(Optional.of(lu));
    assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class, () -> stayService.completeStay(15L, null)).getStatus());

    // Daily report missing/invalid date -> 400
    assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ApiException.class, () -> stayService.getDailyReport(null)).getStatus());
    assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ApiException.class, () -> stayService.getDailyReport("2026-02-31")).getStatus());
  }
}
