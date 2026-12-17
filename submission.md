# PHIẾU NỘP BÀI – HACKATHON 01

- **Mã đề:** 01
- **Họ và tên:** Hoàng Thiên Sơn
- **Lớp:** HN-K24-CNTT3
- **Link repository GitHub:** https://github.com/Boizi-06/HN-KS24-CNTT3-IT214-HOANG-THIEN-SON-IT214-SS08-TEST
- **Hệ điều hành:** macOS (Apple Silicon)
- **Phiên bản Java, Node.js:** OpenJDK 21.0.12.1 (target Java 17), Node.js v26.11.1

---

## 1. Tài liệu chuẩn bị trước khi giao việc cho agent (mục 4.5)

Ghi đường dẫn các tệp quy ước dự án, đặc tả và kế hoạch trong repository (giảng viên chấm trực tiếp trên các tệp này):

```text
- Quy ước dự án cho agent: AGENTS.md
- Đặc tả kỹ thuật (đủ trường hợp biên và phạm vi không làm): docs/spec.md
- Kế hoạch triển khai theo từng bước có cách kiểm chứng: docs/plan.md
```

---

## 2. Bằng chứng chạy thật – mục 4.1 (Lọc theo tên, huỷ đơn)

Chạy sau khi nạp `database/init.sql` (22 đơn mẫu) và bật Backend bằng `./gradlew bootRun` (`GET /api/health` → `200 {"ok":true,"today":"2026-12-20"}`):

```shell
curl -i "http://localhost:8080/api/stays?petName=%20milo%20"
curl -i "http://localhost:8080/api/stays?status=BOOKED&petName=bo"
curl -i "http://localhost:8080/api/stays?status=UNKNOWN"
curl -i -X POST "http://localhost:8080/api/stays/17/cancel"
curl -i -X POST "http://localhost:8080/api/stays/4/cancel"
curl -i -X POST "http://localhost:8080/api/stays/5/cancel"
curl -i -X POST "http://localhost:8080/api/stays/999/cancel"
mysql -u root -p pawcare_db -e "SELECT id, pet_name, status FROM stays WHERE id = 17;"
```

```text
1) Lọc petName=" milo " -> 200:
{"stays":[{"id":1,"petName":"Milo","ownerName":"Nguyen Minh Anh","kennelType":"SMALL","checkInDate":"2026-12-25","nights":2,"totalPrice":400000,"status":"BOOKED","rescheduleCount":0,"totalFee":0,"discount":0,"finalAmount":0,"completedDate":null}]}

2) Lọc kết hợp status=BOOKED & petName=bo -> 200:
{"stays":[{"id":2,"petName":"Bong","ownerName":"Tran Quoc Bao","kennelType":"SMALL","checkInDate":"2026-12-22","nights":3,"totalPrice":600000,"status":"BOOKED","rescheduleCount":0,"totalFee":0,"discount":0,"finalAmount":0,"completedDate":null}]}

3) Lọc status=UNKNOWN -> 400:
{"error":"Invalid status: UNKNOWN"}

4) Huỷ đơn BOOKED (ID 17) -> 200:
{"stay":{"id":17,"petName":"Ben","ownerName":"Kieu Anh Tuan","kennelType":"SMALL","checkInDate":"2026-12-30","nights":1,"totalPrice":200000,"status":"CANCELLED","rescheduleCount":0,"totalFee":0,"discount":0,"finalAmount":0,"completedDate":null}}

5) Huỷ đơn CANCELLED (ID 4) -> 409:
{"error":"Only BOOKED stays can be cancelled"}

6) Huỷ đơn COMPLETED (ID 5) -> 409:
{"error":"Only BOOKED stays can be cancelled"}

7) Huỷ đơn không tồn tại (ID 999) -> 404:
{"error":"Stay not found"}

8) Kiểm tra MySQL (dòng không bị xoá, chỉ đổi status):
id  pet_name  status
17  Ben       CANCELLED
```

---

## 3. Bằng chứng chạy thật – mục 4.2 (Đổi lịch và lịch sử)

```shell
curl -i -X POST http://localhost:8080/api/stays/1/reschedule -H "Content-Type: application/json" -d '{"newDate":"2026-12-27"}'
curl -i -X POST http://localhost:8080/api/stays/2/reschedule -H "Content-Type: application/json" -d '{"newDate":"2026-12-27"}'
curl -i -X POST http://localhost:8080/api/stays/3/reschedule -H "Content-Type: application/json" -d '{"newDate":"2026-12-26"}'
curl -i -X POST http://localhost:8080/api/stays/11/reschedule -H "Content-Type: application/json" -d '{"newDate":"2026-12-26"}'
curl -i -X POST http://localhost:8080/api/stays/10/reschedule -H "Content-Type: application/json" -d '{"newDate":"2026-12-29"}'
curl -i -X POST http://localhost:8080/api/stays/12/reschedule -H "Content-Type: application/json" -d '{"newDate":"2026-12-29"}'
curl -i -X POST http://localhost:8080/api/stays/1/reschedule -H "Content-Type: application/json" -d '{"newDate":"2026-02-31"}'
curl -i -X POST http://localhost:8080/api/stays/1/reschedule -H "Content-Type: application/json" -d '{"newDate":"2026-12-27"}'
curl -i -X POST http://localhost:8080/api/stays/4/reschedule -H "Content-Type: application/json" -d '{"newDate":"2026-12-29"}'
curl -i -X POST http://localhost:8080/api/stays/999/reschedule -H "Content-Type: application/json" -d '{"newDate":"2026-12-29"}'
curl -i http://localhost:8080/api/stays/2/history
mysql -u root -p pawcare_db -e "SELECT * FROM reschedule_history ORDER BY id;"
```

```text
1) ID 1 (báo trước 5 ngày >= 3 -> phí 0) -> 200:
{"stay":{"id":1,"petName":"Milo","ownerName":"Nguyen Minh Anh","kennelType":"SMALL","checkInDate":"2026-12-27","nights":2,"totalPrice":400000,"status":"BOOKED","rescheduleCount":1,"totalFee":0,"discount":0,"finalAmount":0,"completedDate":null},"fee":0,"history":[{"id":1,"stayId":1,"oldDate":"2026-12-25","newDate":"2026-12-27","daysBefore":5,"fee":0,"rescheduledOn":"2026-12-20"}]}

2) ID 2 (báo trước 2 ngày -> phí 15% của 600.000 = 90.000) -> 200:
{"stay":{"id":2,"petName":"Bong","ownerName":"Tran Quoc Bao","kennelType":"SMALL","checkInDate":"2026-12-27","nights":3,"totalPrice":600000,"status":"BOOKED","rescheduleCount":1,"totalFee":90000,"discount":0,"finalAmount":0,"completedDate":null},"fee":90000,"history":[{"id":2,"stayId":2,"oldDate":"2026-12-22","newDate":"2026-12-27","daysBefore":2,"fee":90000,"rescheduledOn":"2026-12-20"}]}

3) ID 3 (LARGE, báo trước 0 ngày -> phí 30% của 500.000 = 150.000; đổi sang 2026-12-26 vẫn được vì SMALL và LARGE đếm riêng) -> 200:
{"stay":{"id":3,"petName":"Lucky","ownerName":"Le Thu Ha","kennelType":"LARGE","checkInDate":"2026-12-26","nights":2,"totalPrice":500000,"status":"BOOKED","rescheduleCount":1,"totalFee":150000,"discount":0,"finalAmount":0,"completedDate":null},"fee":150000,"history":[{"id":3,"stayId":3,"oldDate":"2026-12-20","newDate":"2026-12-26","daysBefore":0,"fee":150000,"rescheduledOn":"2026-12-20"}]}

4) ID 11 (SMALL đổi sang 2026-12-26 đã đủ 4/4 SMALL) -> 409:
{"error":"No available kennels of this type on the new date"}

5) ID 10 (đã đổi 2 lần) -> 409:
{"error":"Maximum reschedule limit (2) reached"}

6) ID 12 (đã qua ngày nhận chuồng 2026-12-18 < TODAY) -> 409:
{"error":"Cannot reschedule a stay whose check-in date has passed"}

7) Ngày mới không có thật 2026-02-31 -> 400:
{"error":"newDate is not a valid calendar date"}

8) Ngày mới trùng ngày hiện tại 2026-12-27 -> 400:
{"error":"newDate must differ from current checkInDate"}

9) Đơn CANCELLED (ID 4) -> 409:
{"error":"Only BOOKED stays can be rescheduled"}

10) Đơn không tồn tại (ID 999) -> 404:
{"error":"Stay not found"}

11) Xem lịch sử ID 2 qua API -> 200:
{"history":[{"id":2,"stayId":2,"oldDate":"2026-12-22","newDate":"2026-12-27","daysBefore":2,"fee":90000,"rescheduledOn":"2026-12-20"}]}

12) Bảng reschedule_history lưu trong MySQL:
id  days_before  fee     new_date    old_date    rescheduled_on  stay_id
1   5            0       2026-12-27  2026-12-25  2026-12-20      1
2   2            90000   2026-12-27  2026-12-22  2026-12-20      2
3   0            150000  2026-12-26  2026-12-20  2026-12-20      3
```

---

## 4. Bằng chứng chạy thật – mục 4.3 (Hoàn tất đơn và báo cáo)

```shell
curl -i -X POST http://localhost:8080/api/stays/12/complete -H "Content-Type: application/json" -d '{"loyaltyCode":"PAW10"}'
curl -i -X POST http://localhost:8080/api/stays/14/complete -H "Content-Type: application/json" -d '{"loyaltyCode":"PAW10"}'
curl -i -X POST http://localhost:8080/api/stays/16/complete -H "Content-Type: application/json" -d '{}'
curl -i -X POST http://localhost:8080/api/stays/13/complete -H "Content-Type: application/json" -d '{"loyaltyCode":"PAW10"}'
curl -i -X POST http://localhost:8080/api/stays/20/complete -H "Content-Type: application/json" -d '{"loyaltyCode":"SALE20"}'
curl -i -X POST http://localhost:8080/api/stays/15/complete -H "Content-Type: application/json" -d '{}'
curl -i -X POST http://localhost:8080/api/stays/12/cancel
curl -i -X POST http://localhost:8080/api/stays/12/reschedule -H "Content-Type: application/json" -d '{"newDate":"2026-12-29"}'
curl -i "http://localhost:8080/api/reports/daily?date=2026-12-19"
curl -i "http://localhost:8080/api/reports/daily?date=2026-12-20"
curl -i "http://localhost:8080/api/reports/daily?date=2026-12-26"
curl -i "http://localhost:8080/api/reports/daily"
curl -i "http://localhost:8080/api/reports/daily?date=2026-02-31"
```

```text
1) ID 12 (Gau, 3 đêm LARGE = 750.000) dùng PAW10 -> giảm 10% = 75.000, thực thu 675.000 -> 200:
{"stay":{"id":12,"petName":"Gau","ownerName":"Trinh Van Long","kennelType":"LARGE","checkInDate":"2026-12-18","nights":3,"totalPrice":750000,"status":"COMPLETED","rescheduleCount":0,"totalFee":0,"discount":75000,"finalAmount":675000,"completedDate":"2026-12-20"}}

2) ID 14 (Rex, 5 đêm LARGE = 1.250.000) dùng PAW10 -> giảm chạm trần 100.000, thực thu 1.150.000 -> 200:
{"stay":{"id":14,"petName":"Rex","ownerName":"Cao Minh Tri","kennelType":"LARGE","checkInDate":"2026-12-16","nights":5,"totalPrice":1250000,"status":"COMPLETED","rescheduleCount":0,"totalFee":0,"discount":100000,"finalAmount":1150000,"completedDate":"2026-12-20"}}

3) ID 16 (Pi, 2 đêm SMALL = 400.000, totalFee = 60.000) không mã -> finalAmount = 460.000 -> 200:
{"stay":{"id":16,"petName":"Pi","ownerName":"Duong Thu Trang","kennelType":"SMALL","checkInDate":"2026-12-17","nights":2,"totalPrice":400000,"status":"COMPLETED","rescheduleCount":1,"totalFee":60000,"discount":0,"finalAmount":460000,"completedDate":"2026-12-20"}}

4) ID 13 (Coco, 1 đêm) dùng PAW10 -> 400:
{"error":"PAW10 requires a stay of at least 2 nights"}

5) ID 20 dùng mã sai SALE20 -> 400:
{"error":"Invalid loyaltyCode: SALE20"}

6) ID 15 (Lu, nhận 2026-12-21 > TODAY) -> 409:
{"error":"Cannot complete a stay before its check-in date"}

7) Huỷ và đổi lịch sau khi COMPLETED (ID 12) -> đều 409:
POST /api/stays/12/cancel     -> 409: {"error":"Only BOOKED stays can be cancelled"}
POST /api/stays/12/reschedule -> 409: {"error":"Only BOOKED stays can be rescheduled"}

8) Báo cáo ngày 2026-12-19 (công suất + 2 đơn COMPLETED Mochi & Bo) -> 200:
{"revenue":{"completedCount":2,"totalFee":60000,"totalFinalAmount":670000,"totalDiscount":40000,"totalPrice":650000},"date":"2026-12-19","capacity":{"maxPerType":4,"small":{"booked":1,"available":3},"large":{"booked":1,"available":3}}}

9) Báo cáo ngày 2026-12-20 (TODAY, 3 đơn vừa hoàn tất 12, 14, 16) -> 200:
{"revenue":{"completedCount":3,"totalFee":60000,"totalFinalAmount":2285000,"totalDiscount":175000,"totalPrice":2400000},"date":"2026-12-20","capacity":{"maxPerType":4,"small":{"booked":0,"available":4},"large":{"booked":0,"available":4}}}

10) Báo cáo ngày 2026-12-26 (4 SMALL đã đặt = còn 0, 1 LARGE đã đặt = còn 3) -> 200:
{"revenue":{"completedCount":0,"totalFee":0,"totalFinalAmount":0,"totalDiscount":0,"totalPrice":0},"date":"2026-12-26","capacity":{"maxPerType":4,"small":{"booked":4,"available":0},"large":{"booked":1,"available":3}}}

11) Báo cáo thiếu ngày / ngày sai -> đều 400:
GET /api/reports/daily                 -> 400: {"error":"date must be a valid YYYY-MM-DD date"}
GET /api/reports/daily?date=2026-02-31 -> 400: {"error":"date is not a valid calendar date"}
```

---

## 5. Phản biện mã agent – mục 4.4 (`sample-agent.diff`)

| STT | Đoạn mã lỗi | Hậu quả khi chạy thật (ví dụ bằng dữ liệu mẫu) | Cách sửa đúng |
|---|---|---|---|
| 1 | `StayService.java` (trong `cancelStay`, xoá bỏ khối kiểm tra `- if (stay.getStatus() != StayStatus.BOOKED) { throw new ApiException(HttpStatus.CONFLICT, ...); }`) | Bỏ kiểm tra trạng thái trước khi huỷ, nên có thể huỷ cả đơn đã `CANCELLED` lẫn đơn đã `COMPLETED` và trả `200` thay vì `409`. Ví dụ dữ liệu mẫu: gọi huỷ đơn **ID 5 (Max, `COMPLETED`, hoàn tất ngày `2026-12-17`, thực thu `500.000`)** sẽ bị ghi đè thành `CANCELLED` làm sai lệch báo cáo doanh thu ngày `2026-12-17`; gọi huỷ đơn **ID 4 (Kiki, `CANCELLED`)** trả `200` thay vì `409`. | Khôi phục khối kiểm tra `if (stay.getStatus() != StayStatus.BOOKED) { throw new ApiException(HttpStatus.CONFLICT, "Only BOOKED stays can be cancelled"); }` trước khi đổi sang `CANCELLED`. |
| 2 | `StayService.java` (trong `rescheduleStay`, dòng `+ long daysBefore = ChronoUnit.DAYS.between(stay.getCheckInDate(), newDate);`) | Tính sai `daysBefore` bằng khoảng cách từ **ngày cũ đến ngày mới** thay vì **từ `TODAY` (`2026-12-20`) đến ngày nhận chuồng cũ**, dẫn tới 3 sai lệch trên dữ liệu mẫu: (1) tính sai phí đổi — **ID 3 (Lucky, nhận `2026-12-20`, báo trước 0 ngày)** đổi sang `2026-12-25` ra `daysBefore = 5` → phí `0` thay vì `30% = 150.000 VND`, hay **ID 2 (Bong, nhận `2026-12-22`, báo trước 2 ngày)** đổi sang `2026-12-27` ra phí `0` thay vì `15% = 90.000 VND`; (2) cho phép đổi đơn đã qua ngày nhận — **ID 12 (Gau, nhận `2026-12-18 < TODAY`)** đổi sang `2026-12-25` ra `daysBefore = 7 ≥ 0` không bị chặn `409`; (3) chặn nhầm khi dời ngày sớm hơn — **ID 1 (Milo, nhận `2026-12-25`)** dời lên `2026-12-23` ra `daysBefore = -2` bị trả `409`. | Sửa thành `long daysBefore = ChronoUnit.DAYS.between(today, stay.getCheckInDate());` để tính đúng số ngày báo trước từ `TODAY` đến ngày nhận chuồng cũ. |
| 3 | `StayRepository.java` (`+ long countByCheckInDateAndStatus(...)`) và `StayService.java` (trong `rescheduleStay`, dòng `+ long usedCapacity = stayRepository.countByCheckInDateAndStatus(newDate, StayStatus.BOOKED);`) | Đếm gộp tổng số đơn `BOOKED` của **mọi loại chuồng** thay vì đếm tách riêng `SMALL` và `LARGE` (tối đa 4 mỗi loại). Ví dụ dữ liệu mẫu: ngày `2026-12-26` có 4 đơn `SMALL` (**ID 6–9: Su, Bi, Na, Xoai**) và **0 đơn `LARGE`**; khi đổi **ID 3 (Lucky, chuồng `LARGE`)** sang `2026-12-26`, hàm đếm ra `usedCapacity = 4` và chặn sai với mã `409`, dù chuồng `LARGE` ngày đó vẫn còn trống `4/4` chỗ. | Xoá phương thức thừa `countByCheckInDateAndStatus` và dùng sẵn `stayRepository.countByCheckInDateAndKennelTypeAndStatus(newDate, stay.getKennelType(), StayStatus.BOOKED)`. |

---

## 6. Git, phạm vi sửa và build (mục 4.5)

```text
$ git log --oneline
(commit cuối) docs: complete submission.md with real test evidence and diff review
8ab1404 test: add StayService unit tests and ignore backend/bin
c5266ec feat(4.3): complete stay with PAW10 discount and daily report
b9e018e feat(4.2): reschedule stay with notice fee and MySQL history
df7566b feat(4.1): filter stays by pet name, validate status, and cancel stay
17e5976 docs: add AGENTS.md, technical spec, and implementation plan
fdef31f Initial commit: starter-kit unmodified

$ git diff --stat fdef31f HEAD (trước commit submission.md)
 .gitignore                                         |   9 +
 AGENTS.md                                          |  23 ++
 docs/plan.md                                       |  11 +
 docs/spec.md                                       |  90 +++++
 pawcare-clinic/backend/build.gradle                |   9 +-
 pawcare-clinic/backend/gradlew                     |   0
 .../main/java/com/pawcare/config/CorsConfig.java   |   2 +-
 .../com/pawcare/controller/ReportController.java   |  23 ++
 .../com/pawcare/controller/StayController.java     |  33 +-
 .../java/com/pawcare/dto/CompleteStayRequest.java  |   8 +
 .../java/com/pawcare/dto/RescheduleStayRequest.java|   8 +
 .../java/com/pawcare/model/RescheduleHistory.java  |  51 +++
 .../repository/RescheduleHistoryRepository.java    |   9 +
 .../com/pawcare/repository/StayRepository.java     |   1 +
 .../main/java/com/pawcare/service/StayService.java | 183 +++++++++-
 .../java/com/pawcare/service/StayServiceTest.java  | 174 ++++++++++
 pawcare-clinic/frontend/src/App.jsx                | 374 +++++++++++++++++++--
 pawcare-clinic/frontend/src/api/staysApi.js        |  45 ++-
 pawcare-clinic/frontend/src/styles.css             |  38 ++-
 19 files changed, 1041 insertions(+), 50 deletions(-)

$ git status --short
(sạch, không còn tệp chưa commit)

$ cd pawcare-clinic/frontend && npm run build
> pawcare-frontend@1.0.0 build
> vite build
✓ 32 modules transformed.
dist/index.html                   0.42 kB │ gzip:  0.29 kB
dist/assets/index-B8xZv5Vw.css    1.44 kB │ gzip:  0.63 kB
dist/assets/index-DXbw-JJE.js   152.87 kB │ gzip: 48.62 kB
✓ built in 238ms
```

**Nhận xét phạm vi sửa:** Toàn bộ thay đổi chỉ nằm trong phạm vi tài liệu chuẩn bị (`AGENTS.md`, `docs/`), Backend (`pawcare-clinic/backend/`), Frontend (`pawcare-clinic/frontend/src/`) và `submission.md`; không sửa `database/init.sql`, không sửa `sample-agent.diff`, và không commit `.env`, `backend/build/`, `backend/.gradle/` hay `frontend/node_modules/`.
