# Đặc tả kỹ thuật — PawCare Clinic (Hackathon 01)

## 1. Tổng quan & Mục tiêu
Bổ sung 3 nhóm chức năng nghiệp vụ hoàn chỉnh (Backend Java/Spring Boot + MySQL + Frontend React) cho ứng dụng quản lý lưu trú thú cưng `pawcare-clinic`, dựa trên ngày hệ thống cố định `TODAY = 2026-12-20`.

---

## 2. Đặc tả chi tiết từng chức năng

### 2.1. Mục 4.1 — Lọc theo tên thú cưng, sửa lỗi lọc trạng thái và huỷ đơn
- **API `GET /api/stays?status=&petName=`**
  - `status` (không bắt buộc): rỗng/bỏ qua thì không lọc; nếu có giá trị (sau `trim()`) phải thuộc `{ BOOKED, CANCELLED, COMPLETED }`. Giá trị khác (VD `UNKNOWN`) → trả `400` `{ "error": "Invalid status: ..." }` (khắc phục lỗi 500 hiện tại).
  - `petName` (không bắt buộc): bỏ khoảng trắng hai đầu (`trim()`), nếu khác rỗng thì tìm gần đúng (chứa chuỗi con) không phân biệt hoa/thường trên `petName` (VD `" milo "` khớp `"Milo"`).
  - Dùng kết hợp đồng thời cả `status` và `petName`, giữ thứ tự tăng dần theo `id`.
- **API `POST /api/stays/{id}/cancel`**
  - Không tìm thấy `id` → `404`.
  - Trạng thái khác `BOOKED` (`CANCELLED` hoặc `COMPLETED`) → `409`.
  - Hợp lệ: đổi `status = CANCELLED` (không xoá dòng trong MySQL), trả `200` `{ "stay": <Stay> }`.
- **Giao diện React:** Thêm ô nhập tìm theo tên thú cưng cạnh ô lọc trạng thái; thêm nút `Huỷ` cho các đơn có trạng thái `BOOKED`.

### 2.2. Mục 4.2 — Đổi ngày nhận chuồng có tính phí và lưu lịch sử MySQL
- **Bảng MySQL mới `reschedule_history` (tạo tự động qua JPA `@Entity`):**
  - `id BIGINT AUTO_INCREMENT PRIMARY KEY`
  - `stay_id BIGINT NOT NULL`
  - `old_date DATE NOT NULL`
  - `new_date DATE NOT NULL`
  - `days_before INT NOT NULL`
  - `fee INT NOT NULL`
  - `rescheduled_on DATE NOT NULL`
- **API `POST /api/stays/{id}/reschedule`** — Body: `{ "newDate": "YYYY-MM-DD" }`
  1. Kiểm tra `newDate` đúng định dạng `YYYY-MM-DD` và là ngày có thật trên lịch (VD `2026-02-31` → `400`), không trước `TODAY` → `400`.
  2. Tìm đơn theo `id`: không tồn tại → `404`.
  3. Kiểm tra `status == BOOKED`: nếu `CANCELLED` hoặc `COMPLETED` → `409`.
  4. Kiểm tra `newDate` khác `stay.checkInDate`: nếu trùng → `400`.
  5. Kiểm tra `stay.rescheduleCount < 2`: nếu `>= 2` → `409`.
  6. Tính `daysBefore = ChronoUnit.DAYS.between(TODAY, stay.checkInDate)`:
     - `daysBefore < 0` (đã qua ngày nhận chuồng) → `409`.
     - `daysBefore >= 3` → `fee = 0`.
     - `daysBefore == 1 || daysBefore == 2` → `fee = Math.round(totalPrice * 0.15)`.
     - `daysBefore == 0` → `fee = Math.round(totalPrice * 0.30)`.
  7. Kiểm tra sức chứa tại `newDate` cho đúng `stay.kennelType` (`BOOKED`): nếu `>= 4` → `409`.
  8. Trong `@Transactional`: cập nhật `checkInDate = newDate`, `rescheduleCount += 1`, `totalFee += fee`; lưu bản ghi vào `reschedule_history`; trả `200` `{ "stay": <Stay>, "fee": <int>, "history": [<RescheduleHistory>, ...] }`.
- **API `GET /api/stays/{id}/history`**: không thấy đơn → `404`; trả `200` `{ "history": [...] }` sắp xếp theo `id ASC` để xem lại lịch sử sau khi tải lại trang.
- **Giao diện React:** Nút `Đổi ngày` (cho đơn `BOOKED`) và nút `Lịch sử` (cho mọi đơn) hiển thị chi tiết từng lần đổi (ngày cũ, ngày mới, số ngày báo trước, phí, ngày thực hiện).

### 2.3. Mục 4.3 — Hoàn tất đơn (có mã ưu đãi) và báo cáo theo ngày
- **API `POST /api/stays/{id}/complete`** — Body (không bắt buộc): `{ "loyaltyCode": "PAW10" }`
  1. Tìm đơn theo `id`: không tồn tại → `404`.
  2. Kiểm tra `status == BOOKED`: nếu `CANCELLED` hoặc `COMPLETED` → `409`.
  3. Kiểm tra đã tới ngày nhận chuồng (`checkInDate <= TODAY`): nếu `checkInDate > TODAY` → `409`.
  4. Kiểm tra `loyaltyCode`:
     - Rỗng/`null`/không truyền → `discount = 0`.
     - Khác rỗng (sau `trim()`): chỉ chấp nhận đúng `"PAW10"`, mã khác → `400`.
     - Nếu `"PAW10"` nhưng `nights < 2` (đơn 1 đêm) → `400`.
     - Hợp lệ: `discount = Math.min(100_000, Math.round(totalPrice * 0.10))`.
  5. `finalAmount = totalPrice + totalFee - discount`.
  6. Lưu `discount`, `finalAmount`, `status = COMPLETED`, `completedDate = TODAY`; trả `200` `{ "stay": <Stay> }`.
  7. Sau khi `COMPLETED`, gọi `cancel` hoặc `reschedule` lên đơn này đều trả `409`.
- **API `GET /api/reports/daily?date=YYYY-MM-DD`**
  - Thiếu `date` hoặc `date` sai định dạng/không có thật → `400`.
  - **Công suất (ngày nhận chuồng = D, `BOOKED`):** `smallBooked`, `smallAvailable` (`4 - smallBooked`), `largeBooked`, `largeAvailable` (`4 - largeBooked`).
  - **Doanh thu (ngày hoàn tất = D, `COMPLETED`):** `completedCount`, `totalPrice`, `totalFee`, `totalDiscount`, `totalFinalAmount`.
  - Trả `200` JSON đầy đủ các trường trên.
- **Giao diện React:** Nút `Hoàn tất` cho đơn `BOOKED` (có ô nhập mã ưu đãi tuỳ chọn), hiển thị `discount`, `finalAmount`, `completedDate` trên bảng; thêm khu vực **Báo cáo theo ngày** chọn ngày D và hiển thị đủ công suất + 4 số tiền doanh thu.

---

## 3. Các trường hợp biên (Edge Cases)
1. **Lọc tên:** `" milo "` (có khoảng trắng và chữ thường) phải khớp `"Milo"`; `"   "` (toàn khoảng trắng) coi như không lọc tên; kết hợp `status=BOOKED&petName=bo` chỉ trả các đơn `BOOKED` chứa `"bo"` (`Bong`, không trả `Bo` đã `COMPLETED`).
2. **Trạng thái sai:** `GET /api/stays?status=UNKNOWN` → `400` (không phải `500`).
3. **Ngày không có thật:** `2026-02-31`, `2026-02-29`, `2026-13-01`, `20-12-2026` ở đổi lịch hoặc báo cáo → `400`.
4. **Ranh giới số ngày báo trước (`TODAY = 2026-12-20`):**
   - `2026-12-25` → 5 ngày (≥ 3) → phí `0`.
   - `2026-12-22` → 2 ngày → phí `15%`.
   - `2026-12-21` → 1 ngày → phí `15%`.
   - `2026-12-20` → 0 ngày → phí `30%`.
   - `2026-12-18` → -2 ngày (< 0) → `409`.
5. **Sức chứa tách loại chuồng:** Ngày `2026-12-26` có 4 đơn `SMALL` (`6–9`) và 0 đơn `LARGE`: đổi đơn `SMALL` sang `2026-12-26` → `409`; đổi đơn `LARGE` sang `2026-12-26` → `200` (vì `LARGE` vẫn còn 4 chỗ).
6. **Trần giảm giá `PAW10`:** Đơn 5 đêm `LARGE` (`totalPrice = 1.250.000`, VD ID 14 Rex): 10% là `125.000`, bị chặn tối đa còn `100.000`, `finalAmount = 1.150.000`.
7. **Hoàn tất đơn có phí đổi trước đó:** VD ID 16 Pi (`totalPrice = 400.000`, `totalFee = 60.000`, 2 đêm): không mã → `finalAmount = 460.000`; có `PAW10` → `discount = 40.000`, `finalAmount = 420.000`.
8. **Hoàn tất đơn 1 đêm có `PAW10`:** VD ID 13 Coco (`nights = 1`) → `400`, trạng thái vẫn giữ `BOOKED`.
9. **Chặn sửa sau khi `COMPLETED` / `CANCELLED`:** Đơn đã hoàn tất hoặc đã huỷ không thể huỷ lại, đổi ngày hay hoàn tất lại → `409`.

---

## 4. Phạm vi không làm (Out of Scope)
- Không xây dựng đăng nhập, phân quyền tài khoản hay quản lý nhân viên.
- Không sửa giá chuồng (`200.000`/`250.000`), không sửa giá trị `PAWCARE_TODAY=2026-12-20`, không sửa `database/init.sql` và không sửa `sample-agent.diff`.
- Không thêm cổng thanh toán, xuất file Excel/PDF, gửi email/SMS hay thay đổi lược đồ cột có sẵn của bảng `stays`.
- Không cho phép xoá vật lý (`DELETE`) bất kỳ đơn lưu trú hay bản ghi lịch sử nào.
