# Smart Lens AI v1.2.0 — Giao diện sáng Quét (Light Bento UI)

Ứng dụng quét tài liệu, dịch tiếng Việt, nhận dạng vật thể, ghép ID A4, xuất Word (`.docx`) và lưu kho Tệp cục bộ trên Android.

## Nâng cấp chính ở v1.2.0
- **Giao diện sáng Bento ("Quét")**: nền sáng `#F4F5F7`, thanh trạng thái sáng (`windowLightStatusBar = true`), không chạy camera nền ở trang chủ giúp tiết kiệm pin và mở app nhanh hơn.
- **Đầy đủ công cụ theo bố cục mới**:
  - **Các tệp quét**: quét đa trang HD, bộ lọc Gốc/HD/Đen trắng/Tương phản, xoay 90°, OCR streaming, lưu PNG/Word/TXT và lưu vào kho Tệp.
  - **Tìm kiếm bài thi**: chụp bài tập/câu hỏi theo môn học để AI giải từng bước.
  - **Tẩy chữ viết tay (offline)**: lọc mực bút xanh/đỏ & làm trắng nền giấy bằng Canvas ngay trên máy (0 ms mạng), có nút xem gốc so sánh.
  - **Ảnh thành Tài liệu (Word)**: OCR streaming vào khung soạn thảo và xuất tệp **`.docx`** chuẩn OOXML thuần JS (không cần thư viện ngoài), lưu trực tiếp vào `Downloads/SmartLensAI` qua `AndroidBridge.saveBinaryFile`.
  - **Quét tài liệu ID**: chụp mặt trước + mặt sau theo khung tỷ lệ thẻ chuẩn `1.586:1` và ghép lên trang A4 (`1240×1754px`) sẵn sàng in.
  - **Quét mã & Wi-Fi**: quét QR/Barcode (`BarcodeDetector` → `jsQR` → Gemini dự phòng) kèm tab Kết nối & Tạo QR Wi-Fi.
  - **Dịch tiếng Việt** & **Phát hiện (Nhận dạng vật thể)** & **Trích xuất văn bản**: giữ nguyên toàn bộ tối ưu tốc độ `v1.1.0` (SSE streaming, tự tắt thinking, 208 thuật ngữ offline, cache 100 mục, 5 lĩnh vực bách khoa).
  - **Tab Tệp (IndexedDB)**: lưu trữ tài liệu cục bộ lâu dài, tìm kiếm, lọc theo loại, xem chi tiết và xuất PNG/DOCX/Copy/Chia sẻ.
- **Nút Camera vàng nổi** ở góc dưới phải (có thể chọn mở nhanh Tài liệu / Dịch / Phát hiện / QR / ID trong Cài đặt).

## Cách cập nhật & build APK
1. Ghi đè toàn bộ nội dung trong `SmartLensAI-Android/` lên nhánh `main` của repository GitHub (cần cập nhật cả `MainActivity.kt`, `res/values/*`, `res/drawable/*`, `app/build.gradle.kts`, `.github/workflows/build-apk.yml` và `app/src/main/assets/index.html` để áp dụng thanh trạng thái sáng, icon mới và lưu tệp `.docx`).
2. Vào tab **Actions** → tải artifact **SmartLensAI-APK** chứa `SmartLensAI-v1.2.0.apk`.
