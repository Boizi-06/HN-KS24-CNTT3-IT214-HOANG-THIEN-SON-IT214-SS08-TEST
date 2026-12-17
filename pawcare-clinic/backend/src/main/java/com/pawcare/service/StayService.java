package com.pawcare.service;

import com.pawcare.dto.CompleteStayRequest;
import com.pawcare.dto.CreateStayRequest;
import com.pawcare.dto.RescheduleStayRequest;
import com.pawcare.exception.ApiException;
import com.pawcare.model.KennelType;
import com.pawcare.model.RescheduleHistory;
import com.pawcare.model.Stay;
import com.pawcare.model.StayStatus;
import com.pawcare.repository.RescheduleHistoryRepository;
import com.pawcare.repository.StayRepository;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StayService {
  public static final int MAX_CAPACITY_PER_TYPE = 4;
  public static final int MAX_RESCHEDULE_COUNT = 2;
  public static final int MAX_LOYALTY_DISCOUNT = 100_000;
  public static final String VALID_LOYALTY_CODE = "PAW10";

  private final StayRepository stayRepository;
  private final RescheduleHistoryRepository rescheduleHistoryRepository;
  private final String configuredToday;

  public StayService(
      StayRepository stayRepository,
      RescheduleHistoryRepository rescheduleHistoryRepository,
      @Value("${pawcare.today:2026-12-20}") String configuredToday) {
    this.stayRepository = stayRepository;
    this.rescheduleHistoryRepository = rescheduleHistoryRepository;
    this.configuredToday = configuredToday;
  }

  public LocalDate getToday() {
    return LocalDate.parse(configuredToday);
  }

  public LocalDate parseStrictDate(String rawDate, String fieldName) {
    if (rawDate == null || !rawDate.matches("^\\d{4}-\\d{2}-\\d{2}$")) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " must be a valid YYYY-MM-DD date");
    }
    try {
      return LocalDate.parse(rawDate);
    } catch (DateTimeParseException ex) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " is not a valid calendar date");
    }
  }

  public List<Stay> listStays(String statusFilter, String petNameFilter) {
    List<Stay> stays = stayRepository.findAllByOrderByIdAsc();
    if (statusFilter != null && !statusFilter.isBlank()) {
      StayStatus targetStatus;
      try {
        targetStatus = StayStatus.valueOf(statusFilter.trim());
      } catch (IllegalArgumentException ex) {
        throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid status: " + statusFilter.trim());
      }
      stays = stays.stream().filter(stay -> stay.getStatus() == targetStatus).toList();
    }
    if (petNameFilter != null && !petNameFilter.trim().isEmpty()) {
      String keyword = petNameFilter.trim().toLowerCase(Locale.ROOT);
      stays = stays.stream()
          .filter(stay -> stay.getPetName() != null
              && stay.getPetName().toLowerCase(Locale.ROOT).contains(keyword))
          .toList();
    }
    return stays;
  }

  public Stay cancelStay(Long stayId) {
    Stay stay = stayRepository.findById(stayId)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Stay not found"));
    if (stay.getStatus() != StayStatus.BOOKED) {
      throw new ApiException(HttpStatus.CONFLICT, "Only BOOKED stays can be cancelled");
    }
    stay.setStatus(StayStatus.CANCELLED);
    return stayRepository.save(stay);
  }

  public int calculateRescheduleFee(int totalPrice, long daysBefore) {
    if (daysBefore >= 3) {
      return 0;
    }
    if (daysBefore >= 1) {
      return (int) Math.round(totalPrice * 0.15);
    }
    return (int) Math.round(totalPrice * 0.30);
  }

  @Transactional
  public Map<String, Object> rescheduleStay(Long stayId, RescheduleStayRequest request) {
    String rawNewDate = request == null ? null : request.getNewDate();
    LocalDate newDate = parseStrictDate(rawNewDate, "newDate");
    LocalDate today = getToday();
    if (newDate.isBefore(today)) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "newDate cannot be before TODAY");
    }

    Stay stay = stayRepository.findById(stayId)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Stay not found"));
    if (stay.getStatus() != StayStatus.BOOKED) {
      throw new ApiException(HttpStatus.CONFLICT, "Only BOOKED stays can be rescheduled");
    }
    if (newDate.equals(stay.getCheckInDate())) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "newDate must differ from current checkInDate");
    }
    if (stay.getRescheduleCount() >= MAX_RESCHEDULE_COUNT) {
      throw new ApiException(HttpStatus.CONFLICT, "Maximum reschedule limit (2) reached");
    }

    long daysBefore = ChronoUnit.DAYS.between(today, stay.getCheckInDate());
    if (daysBefore < 0) {
      throw new ApiException(HttpStatus.CONFLICT, "Cannot reschedule a stay whose check-in date has passed");
    }

    long usedCapacity = stayRepository.countByCheckInDateAndKennelTypeAndStatus(
        newDate, stay.getKennelType(), StayStatus.BOOKED);
    if (usedCapacity >= MAX_CAPACITY_PER_TYPE) {
      throw new ApiException(HttpStatus.CONFLICT, "No available kennels of this type on the new date");
    }

    LocalDate oldDate = stay.getCheckInDate();
    int fee = calculateRescheduleFee(stay.getTotalPrice(), daysBefore);

    stay.setCheckInDate(newDate);
    stay.setRescheduleCount(stay.getRescheduleCount() + 1);
    stay.setTotalFee(stay.getTotalFee() + fee);
    Stay savedStay = stayRepository.save(stay);

    RescheduleHistory record = new RescheduleHistory();
    record.setStayId(stayId);
    record.setOldDate(oldDate);
    record.setNewDate(newDate);
    record.setDaysBefore((int) daysBefore);
    record.setFee(fee);
    record.setRescheduledOn(today);
    rescheduleHistoryRepository.save(record);

    List<RescheduleHistory> history = rescheduleHistoryRepository.findByStayIdOrderByIdAsc(stayId);
    return Map.of("stay", savedStay, "fee", fee, "history", history);
  }

  public List<RescheduleHistory> getStayHistory(Long stayId) {
    if (!stayRepository.existsById(stayId)) {
      throw new ApiException(HttpStatus.NOT_FOUND, "Stay not found");
    }
    return rescheduleHistoryRepository.findByStayIdOrderByIdAsc(stayId);
  }

  @Transactional
  public Stay completeStay(Long stayId, CompleteStayRequest request) {
    Stay stay = stayRepository.findById(stayId)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Stay not found"));
    if (stay.getStatus() != StayStatus.BOOKED) {
      throw new ApiException(HttpStatus.CONFLICT, "Only BOOKED stays can be completed");
    }
    LocalDate today = getToday();
    if (stay.getCheckInDate().isAfter(today)) {
      throw new ApiException(HttpStatus.CONFLICT, "Cannot complete a stay before its check-in date");
    }

    String rawCode = request == null ? null : request.getLoyaltyCode();
    int discount = 0;
    if (rawCode != null && !rawCode.trim().isEmpty()) {
      String code = rawCode.trim();
      if (!VALID_LOYALTY_CODE.equals(code)) {
        throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid loyaltyCode: " + code);
      }
      if (stay.getNights() < 2) {
        throw new ApiException(HttpStatus.BAD_REQUEST, "PAW10 requires a stay of at least 2 nights");
      }
      int tenPercent = (int) Math.round(stay.getTotalPrice() * 0.10);
      discount = Math.min(MAX_LOYALTY_DISCOUNT, tenPercent);
    }

    int finalAmount = stay.getTotalPrice() + stay.getTotalFee() - discount;
    stay.setDiscount(discount);
    stay.setFinalAmount(finalAmount);
    stay.setStatus(StayStatus.COMPLETED);
    stay.setCompletedDate(today);
    return stayRepository.save(stay);
  }

  public Map<String, Object> getDailyReport(String rawDate) {
    LocalDate reportDate = parseStrictDate(rawDate, "date");

    long smallBooked = stayRepository.countByCheckInDateAndKennelTypeAndStatus(
        reportDate, KennelType.SMALL, StayStatus.BOOKED);
    long largeBooked = stayRepository.countByCheckInDateAndKennelTypeAndStatus(
        reportDate, KennelType.LARGE, StayStatus.BOOKED);
    long smallAvailable = Math.max(0, MAX_CAPACITY_PER_TYPE - smallBooked);
    long largeAvailable = Math.max(0, MAX_CAPACITY_PER_TYPE - largeBooked);

    List<Stay> completedStays = stayRepository.findByCompletedDateAndStatus(reportDate, StayStatus.COMPLETED);
    long totalPrice = 0;
    long totalFee = 0;
    long totalDiscount = 0;
    long totalFinalAmount = 0;
    for (Stay stay : completedStays) {
      totalPrice += stay.getTotalPrice();
      totalFee += stay.getTotalFee();
      totalDiscount += stay.getDiscount();
      totalFinalAmount += stay.getFinalAmount();
    }

    Map<String, Object> capacity = Map.of(
        "maxPerType", MAX_CAPACITY_PER_TYPE,
        "small", Map.of("booked", smallBooked, "available", smallAvailable),
        "large", Map.of("booked", largeBooked, "available", largeAvailable));

    Map<String, Object> revenue = Map.of(
        "completedCount", completedStays.size(),
        "totalPrice", totalPrice,
        "totalFee", totalFee,
        "totalDiscount", totalDiscount,
        "totalFinalAmount", totalFinalAmount);

    return Map.of("date", reportDate.toString(), "capacity", capacity, "revenue", revenue);
  }

  public Stay createStay(CreateStayRequest request) {
    if (request == null || request.getPetName() == null || request.getPetName().isBlank()
        || request.getOwnerName() == null || request.getOwnerName().isBlank()) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "petName and ownerName are required");
    }
    KennelType kennelType;
    try {
      kennelType = KennelType.valueOf(request.getKennelType());
    } catch (Exception ex) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "kennelType must be SMALL or LARGE");
    }
    LocalDate checkInDate = parseStrictDate(request.getCheckInDate(), "checkInDate");
    if (checkInDate.isBefore(getToday())) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "Cannot book a date in the past");
    }
    if (request.getNights() == null || request.getNights() < 1 || request.getNights() > 30) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "nights must be between 1 and 30");
    }
    long usedCapacity = stayRepository.countByCheckInDateAndKennelTypeAndStatus(
        checkInDate, kennelType, StayStatus.BOOKED);
    if (usedCapacity >= MAX_CAPACITY_PER_TYPE) {
      throw new ApiException(HttpStatus.CONFLICT, "No available kennels for this date");
    }

    Stay stay = new Stay();
    stay.setPetName(request.getPetName().trim());
    stay.setOwnerName(request.getOwnerName().trim());
    stay.setKennelType(kennelType);
    stay.setCheckInDate(checkInDate);
    stay.setNights(request.getNights());
    stay.setTotalPrice(kennelType.getPricePerNight() * request.getNights());
    stay.setStatus(StayStatus.BOOKED);
    return stayRepository.save(stay);
  }
}
