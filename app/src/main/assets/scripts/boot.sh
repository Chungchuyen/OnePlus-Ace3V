#!/system/bin/sh
# Chạy một lần sau khi khởi động để áp dụng lại quy tắc chặn mạng nếu được bật.
MODDIR=${0%/*}
CONF=/data/adb/quick_toolbox
[ -f "$CONF/fw_persist" ] || exit 0
n=0
while [ "$(getprop sys.boot_completed)" != "1" ]; do
  n=$((n+1)); [ $n -gt 180 ] && exit 0; sleep 2
done
if [ -f "$CONF/fw_persist" ] && [ -f "$CONF/fw_enabled" ] && [ -f "$MODDIR/fw.sh" ]; then
  sleep 8
  sh "$MODDIR/fw.sh" boot >/dev/null 2>&1
fi
exit 0
