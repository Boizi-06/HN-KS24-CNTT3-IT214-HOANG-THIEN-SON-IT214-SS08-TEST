# Project Conventions — PawCare Clinic (AGENTS.md)

Mọi thay đổi mã nguồn trên Backend (Spring Boot 3 / MySQL) và Frontend (React / Vite) phải tuân thủ các quy ước kiểm chứng được sau:

1. **System Date (`TODAY`):** Luôn đọc từ `StayService.getToday()` (cấu hình `pawcare.today` từ `PAWCARE_TODAY=2026-12-20` trong `.env`). Cấm dùng `LocalDate.now()` trực tiếp trong nghiệp vụ.
2. **Pricing & Capacity:**
   - Giá chuồng: `SMALL = 200_000` VND/đêm, `LARGE = 250_000` VND/đêm.
   - Sức chứa tối đa **4 đơn `BOOKED`** mỗi ngày nhận chuồng cho **từng loại chuồng riêng biệt** (`SMALL` và `LARGE` đếm tách riêng bằng `countByCheckInDateAndKennelTypeAndStatus`).
3. **Error Format & HTTP Status:**
   - Mọi lỗi trả JSON `{ "error": "<message>" }` qua `ApiException` + `GlobalExceptionHandler`.
   - `400 Bad Request`: dữ liệu đầu vào sai (ngày sai định dạng/không có thật, trạng thái lọc sai, `newDate` trước `TODAY` hoặc trùng ngày cũ, `loyaltyCode` sai hoặc dùng `PAW10` cho đơn 1 đêm, ngày báo cáo thiếu/sai).
   - `404 Not Found`: không tìm thấy đơn theo `id`.
   - `409 Conflict`: vi phạm trạng thái hoặc quy tắc nghiệp vụ (huỷ/đổi/hoàn tất đơn không phải `BOOKED`, đổi quá 2 lần, ngày mới đủ 4 chỗ cùng loại chuồng, đổi lịch khi đã qua ngày nhận chuồng, hoàn tất khi chưa tới ngày nhận chuồng).
4. **Database & Compatibility with Original `init.sql`:**
   - Không sửa tệp `pawcare-clinic/database/init.sql` và không sửa `sample-agent.diff`.
   - Huỷ đơn không được xoá dòng trong bảng `stays` (chỉ đổi `status = CANCELLED`).
   - Bảng lịch sử đổi lịch mới (`reschedule_history`) phải được khai báo bằng JPA `@Entity` để Hibernate (`spring.jpa.hibernate.ddl-auto=update`) tự động tạo bảng ngay khi Backend khởi động lại sau khi nạp `init.sql` gốc.
5. **Naming & Scope:**
   - Mọi tệp, lớp, biến, hàm, bảng, cột mới đặt bằng tiếng Anh có nghĩa; nhãn giao diện dùng tiếng Việt nhất quán.
   - Giữ nguyên chức năng sẵn có (`GET /api/health`, `GET /api/stays`, `POST /api/stays`, lọc theo `status`, biểu mẫu tạo đơn).
6. **Repository Safety:**
   - Tuyệt đối không commit `pawcare-clinic/.env`, `backend/build/`, `backend/.gradle/`, `frontend/node_modules/`, `frontend/dist/`.
   - Commit theo từng bước nhỏ đã kiểm chứng; không sửa lan sang tệp ngoài phạm vi bước đang làm.
