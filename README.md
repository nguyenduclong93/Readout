# Đọc

App Android nhỏ đọc to nội dung trên màn hình bằng giọng tiếng Việt, cho lúc mỏi mắt.

- **Giọng**: Google trong máy (mặc định), bộ giọng mã nguồn mở tải về máy (sherpa-onnx: Supertonic 3, Piper), hoặc Gemini (cần khoá).
- **Nút nổi**: chạm để đọc mọi bài trên màn hình, bỏ tên người, menu, số đếm, giờ đăng, quảng cáo; tự mở "Xem thêm". Giữ nút rồi chạm một bài để chỉ đọc bài đó. Chạm khi đang đọc để dừng.
- **Thanh chọn chữ**: giữ chữ để chọn, chọn mục "Đọc" (cạnh Sao chép).
- **Facebook, Instagram**: giữ bài › Sao chép, rồi chạm nút nổi.

Riêng tư: app không lưu chữ đã đọc. Mạng chỉ dùng để tải bản mới, tải bộ giọng, và gửi đoạn đang đọc lên Gemini khi chọn giọng Gemini.

Mã: `android/app/src/main/java/vn/docto/app/` — `ContentFilter.kt` (bộ lọc, có kiểm thử), `ReaderService.kt` (dịch vụ trợ năng + nút nổi), `Speaker.kt` (giọng đọc).

Build: GitHub Actions (`.github/workflows/android.yml`). Cần secret `ST_KEYSTORE_B64`, `ST_PASS`; thiếu thì chỉ kiểm biên dịch. APK đã ký nằm ở `apk/doc.apk`.
