#!/usr/bin/env python3
"""Khôi phục file binary từ bản mã hoá base64 trong tools/binary/.

Kết nối GitHub của Muse chỉ đẩy được file text UTF-8 và không có quyền
workflows, nên các file binary (keystore, gradle-wrapper.jar,
coogle-companion.zip, icon .webp) được lưu kèm dạng .b64. Script này
giải mã lại đúng đường dẫn gốc khi file đích chưa có; file đã có thì
giữ nguyên. Chạy trong CI trước ./gradlew và tự động từ
settings.gradle.kts khi build local thiếu file.
"""
import base64
import pathlib
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
SRC = ROOT / "tools" / "binary"


def main() -> int:
    if not SRC.is_dir():
        print("Không thấy tools/binary, bỏ qua khôi phục binary.")
        return 0
    restored = 0
    for b64_file in sorted(SRC.glob("*.b64")):
        rel = b64_file.name[: -len(".b64")].replace("__", "/")
        dest = ROOT / rel
        if dest.exists() and dest.stat().st_size > 0:
            continue
        dest.parent.mkdir(parents=True, exist_ok=True)
        dest.write_bytes(base64.b64decode(b64_file.read_text()))
        restored += 1
        print(f"Đã khôi phục {rel}")
    print(f"Khôi phục binary xong: {restored} file.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
