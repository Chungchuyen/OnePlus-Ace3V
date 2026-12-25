#!/system/bin/sh
# Chạy MỘT lần sau khi khởi động rồi thoát (không daemon, không vòng lặp nền):
#  1) Áp dụng lại quy tắc chặn mạng theo app nếu người dùng bật "Giữ quy tắc sau khi khởi động lại" và trước đó đang chặn.
#  2) Tự backup module root nếu người dùng bật.
MODDIR=${0%/*}
CONF=/data/adb/quick_toolbox
[ -f "$CONF/fw_persist" ] || [ -f "$CONF/auto_backup" ] || exit 0

# chờ Android khởi động xong (tối đa ~6 phút)
n=0
while [ "$(getprop sys.boot_completed)" != "1" ]; do
  n=$((n+1)); [ $n -gt 180 ] && exit 0; sleep 2
done

# --- 1) Chặn mạng theo app ---
if [ -f "$CONF/fw_persist" ] && [ -f "$CONF/fw_enabled" ] && [ -f "$MODDIR/fw.sh" ]; then
  sleep 8   # để netd/connectivity sẵn sàng
  sh "$MODDIR/fw.sh" boot >/dev/null 2>&1
fi

# --- 2) Tự backup module root ---
[ -f "$CONF/auto_backup" ] || exit 0
[ -f "$MODDIR/backup/backup.sh" ] || exit 0
# chờ bộ nhớ trong được mở khoá/ghi được (máy mã hoá FBE chỉ mở sau lần nhập khoá đầu tiên; chờ tối đa ~20 phút)
n=0
while ! { [ -d /sdcard/Android ] && mkdir -p /sdcard/Backup/RootBackup 2>/dev/null && [ -w /sdcard/Backup/RootBackup ]; }; do
  n=$((n+1)); [ $n -gt 240 ] && exit 0; sleep 5
done
# để hệ thống ổn định rồi mới nén, chạy ưu tiên thấp
sleep 45
[ -f "$CONF/auto_backup" ] || exit 0          # người dùng có thể đã tắt trong lúc chờ
nice -n 19 sh "$MODDIR/backup/backup.sh" >/dev/null 2>&1
exit 0
