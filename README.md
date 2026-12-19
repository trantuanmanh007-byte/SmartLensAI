# Smart Lens AI — Android APK Project (Kotlin WebView + GitHub Actions)

Dự án đóng gói ứng dụng **Smart Lens AI (Tiếng Việt)** thành file `.apk` cài trực tiếp trên Android mà không cần cài Android Studio trên máy tính.

## Tính năng tích hợp gốc Android
- `WebViewAssetLoader` chạy trên origin bảo mật `https://appassets.androidplatform.net` → cấp quyền camera trực tiếp (`getUserMedia`) không bị lỗi `file://`.
- **AndroidBridge (`@JavascriptInterface`)**:
  - Lưu ảnh PNG quét tài liệu & QR Wi-Fi vào `Pictures/SmartLensAI` qua `MediaStore`.
  - Lưu văn bản OCR `.txt` vào `Downloads/SmartLensAI`.
  - Đọc văn bản tiếng Việt bằng `TextToSpeech` gốc của Android.
  - Kết nối Wi-Fi bằng `ACTION_WIFI_ADD_NETWORKS` (Android 11+), tự sao chép mật khẩu & mở cài đặt Wi-Fi dự phòng trên các bản ROM không hỗ trợ hộp thoại thêm trực tiếp.
  - Sao chép clipboard, chia sẻ native, rung phản hồi nhẹ, mở liên kết ngoài và đóng ứng dụng khi bấm nút `X`.
- **Đầy đủ chức năng web app**: Quét tài liệu (hàng loạt, bộ lọc HD/Đen trắng/Tương phản, xoay 90°, OCR), Nhận dạng vật thể & hỏi đáp, Dịch tiếng Việt (ảnh + văn bản + nghe đọc), Quét mã QR (`BarcodeDetector` + `jsQR` + Gemini Vision dự phòng), Kết nối/Tạo QR Wi-Fi, Cài đặt & Lịch sử cục bộ.

## Build APK bằng GitHub Actions
1. Tạo repository mới trên GitHub (ví dụ: `SmartLensAI`).
2. Giải nén file zip và tải toàn bộ thư mục/file bên trong lên nhánh `main` (đảm bảo thư mục `.github/workflows/build-apk.yml` nằm đúng gốc repo).
3. Vào tab **Actions** trên GitHub → chờ workflow **Build SmartLens AI APK** chạy xong (hoặc bấm **Run workflow**).
4. Tải artifact **SmartLensAI-APK** về, giải nén lấy file `SmartLensAI-v1.0.0.apk` và cài đặt trên điện thoại.

## Cấu hình sau khi cài
1. Mở app → cấp quyền **Camera**.
2. Bấm biểu tượng **Cài đặt** (góc dưới trái) → dán **Gemini API Key** (từ Google AI Studio).
3. Mặc định dùng `gemini-3.8-flash`; có thể bấm **Tải danh sách model khả dụng** và **Kiểm tra API** để xác nhận model hoạt động với key của bạn.
