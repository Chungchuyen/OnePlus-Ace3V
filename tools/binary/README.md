# File companion Coogle trong thư mục này

- File `app__src__main__assets__coogle-companion.zip.b64` trong thư mục này hiện là **Rev 11 cũ**, KHÔNG phải bản mới nhất. Đừng tưởng file này là bản mới rồi build theo nó.
- Lúc build, CI (file `.github/workflows/build.yml`, bước "Tải Coogle Companion Rev 15 chính thức", chạy ngay sau `restore-binaries.py`) sẽ tải file `Coogle-Companion-1.6.1.zip` chính thức từ Release của Coogle (https://github.com/zopulus/coogle/releases/tag/v1.6.1), kiểm tra SHA-256 rồi ghi đè lên `app/src/main/assets/coogle-companion.zip` trước khi build. Nhờ đó APK build ra chứa companion Rev 15 thật.
- Muốn đổi version companion (ví dụ Coogle ra bản mới hơn 1.6.1 / Rev 15): sửa URL + SHA-256 trong bước đó ở `.github/workflows/build.yml`, đồng thời cập nhật `COOGLE_VERSION` / `COMPANION_REVISION` trong `app/build.gradle.kts` và version app theo luật 1 chữ số sau mỗi dấu chấm. Lưu ý: file `.github/workflows/*` không đẩy được qua API, phải sửa bằng giao diện web GitHub.
- App trên điện thoại vẫn cài companion từ file zip đóng gói sẵn trong app (bung từ assets ra rồi cài), không tải gì từ mạng trên điện thoại.
