#!/system/bin/sh
# Quick Root Toolbox - lõi chặn mạng theo app (gộp từ App Net Blocker). Chạy một lần rồi thoát (không daemon, không loop nền).
export ASH_STANDALONE=1
export PATH="/system/bin:/system/xbin:/vendor/bin:$PATH:/data/adb/ksu/bin"

MODID="quick_toolbox"
CONF_DIR="${ANB_CONF_DIR:-/data/adb/$MODID}"
CONF="$CONF_DIR/blocked_uids.conf"
STATE="$CONF_DIR/applied_cmd.state"
PERSIST="$CONF_DIR/fw_persist"   # cờ: người dùng bật "giữ quy tắc sau khi khởi động lại"
ENABLED="$CONF_DIR/fw_enabled"   # cờ: chặn mạng đang BẬT (đặt khi áp dụng thành công, xoá khi gỡ rule) — được nhớ qua lần khởi động
LOG="$CONF_DIR/fw.log"
CHAIN="ANB_OUT"
MIN_UID=10000

mkdir -p "$CONF_DIR" 2>/dev/null
[ -f "$CONF" ] || printf '# OnePlus Ace3V: mỗi dòng một UID\n' > "$CONF"
if [ -f "$LOG" ] && [ "$(wc -c < "$LOG")" -gt 65536 ]; then
  tail -n 120 "$LOG" > "$LOG.tmp" && mv "$LOG.tmp" "$LOG"
fi

log()  { echo "$*"; echo "$(date '+%m-%d %H:%M:%S') $*" >> "$LOG"; }
have() { command -v "$1" >/dev/null 2>&1; }

uids_raw()  { sed 's/#.*//' "$CONF" 2>/dev/null | tr -d ' \t\r' | grep -E '^[0-9]+$' | sort -un; }
uids_safe() { uids_raw | awk -v m="$MIN_UID" '$1+0>=m'; }
valid_uid() { case "$1" in ''|*[!0-9]*) return 1;; esac; [ "$1" -ge "$MIN_UID" ]; }
write_conf() { { printf '# OnePlus Ace3V: mỗi dòng một UID\n'; cat; } > "$CONF.tmp" && mv "$CONF.tmp" "$CONF"; }

# ---------- Phát hiện backend ----------
ipt_state() {
  have "$1" || { echo missing; return; }
  "$1" -w -t filter -N ANB_TEST >/dev/null 2>&1
  "$1" -w -t filter -F ANB_TEST >/dev/null 2>&1 || { echo notable; return; }
  if "$1" -w -t filter -A ANB_TEST -m owner --uid-owner 0 -j REJECT >/dev/null 2>&1; then r=ok; else r=unsupported; fi
  "$1" -w -t filter -F ANB_TEST >/dev/null 2>&1
  "$1" -w -t filter -X ANB_TEST >/dev/null 2>&1
  echo "$r"
}
cmd_state() {
  have cmd || { echo missing; return; }
  if cmd connectivity help 2>&1 | grep -q 'set-package-networking-enabled'; then echo ok; else echo missing; fi
}
netd_state() {
  have service || { echo unknown; return; }
  if service check netd 2>/dev/null | grep -q ': found'; then echo ok; else echo missing; fi
}

# ---------- iptables backend ----------
apply_ipt() {
  b="$1"; fam="$2"
  "$b" -w -t filter -N "$CHAIN" >/dev/null 2>&1
  "$b" -w -t filter -F "$CHAIN" || { log "[LỖI] $fam: không flush được chain $CHAIN"; return 1; }
  "$b" -w -t filter -A "$CHAIN" -o lo -j RETURN
  cnt=0
  for u in $(uids_safe); do
    if "$b" -w -t filter -A "$CHAIN" -m owner --uid-owner "$u" -j REJECT; then
      cnt=$((cnt+1))
    else
      log "[LỖI] $fam: không thêm được rule cho UID $u"
    fi
  done
  if ! "$b" -w -t filter -S OUTPUT 2>/dev/null | grep -q -- "-j $CHAIN"; then
    "$b" -w -t filter -I OUTPUT 1 -j "$CHAIN" || { log "[LỖI] $fam: không gắn chain vào OUTPUT"; return 1; }
  fi
  log "[OK] $fam: đã chặn $cnt UID (chain $CHAIN, bảng filter/OUTPUT)"
}
clear_ipt() {
  b="$1"; have "$b" || return 0
  for i in 1 2 3 4 5; do "$b" -w -t filter -D OUTPUT -j "$CHAIN" >/dev/null 2>&1 || break; done
  "$b" -w -t filter -F "$CHAIN" >/dev/null 2>&1
  "$b" -w -t filter -X "$CHAIN" >/dev/null 2>&1
  return 0
}

# ---------- cmd connectivity backend (netd/eBPF của framework) ----------
apply_cmd() {
  clear_cmd
  cnt=0
  for u in $(uids_safe); do
    for p in $(awk -v u="$u" '$2==u{print $1}' /data/system/packages.list 2>/dev/null); do
      if cmd connectivity set-package-networking-enabled false "$p" >/dev/null 2>&1; then
        echo "$u $p" >> "$STATE"; cnt=$((cnt+1))
      else
        log "[LỖI] cmd: không chặn được $p"
      fi
    done
  done
  log "[OK] cmd connectivity: đã chặn $cnt package (cả IPv4/IPv6, Wi-Fi/Data)"
}
clear_cmd() {
  [ -s "$STATE" ] || { rm -f "$STATE"; return 0; }
  while read -r u p; do
    [ -n "$p" ] && cmd connectivity set-package-networking-enabled true "$p" >/dev/null 2>&1
  done < "$STATE"
  rm -f "$STATE"
}

clear_all() { clear_ipt iptables; clear_ipt ip6tables; clear_cmd; }

applied_uids() {
  { for b in iptables ip6tables; do
      have "$b" && "$b" -w -t filter -S "$CHAIN" 2>/dev/null | sed -n 's/.*--uid-owner \([0-9][0-9]*\).*/\1/p'
    done
    [ -s "$STATE" ] && cut -d' ' -f1 "$STATE"
  } | sort -un
}

# ---------- Lệnh ----------
do_apply() {
  n=$(uids_safe | wc -l); total=$(uids_raw | wc -l); skipped=$((total-n))
  [ "$skipped" -gt 0 ] && log "[CẢNH BÁO] Bỏ qua $skipped UID < $MIN_UID (UID hệ thống, chặn sẽ làm hỏng máy)"
  s4=$(ipt_state iptables); s6=$(ipt_state ip6tables); sc=$(cmd_state)
  log "[INFO] iptables=$s4 ip6tables=$s6 cmd_connectivity=$sc netd=$(netd_state)"
  clear_all; rm -f "$ENABLED"
  if [ "$n" -eq 0 ]; then log "[INFO] Danh sách chặn trống: không có rule nào được áp dụng"; return 0; fi

  ok=0; need_cmd=0
  if [ "$s4" = ok ]; then apply_ipt iptables IPv4 && ok=1
  else log "[CẢNH BÁO] iptables IPv4 không dùng được ($s4)"; need_cmd=1; fi
  if [ "$s6" = ok ]; then apply_ipt ip6tables IPv6 || need_cmd=1
  else log "[CẢNH BÁO] ip6tables IPv6 không dùng được ($s6)"; need_cmd=1; fi

  if [ "$need_cmd" -eq 1 ]; then
    if [ "$sc" = ok ]; then
      log "[INFO] Dùng thêm fallback cmd connectivity"
      apply_cmd && ok=1
    elif [ "$ok" -eq 0 ]; then
      log "[LỖI] Không có backend nào dùng được."
      log "      Kernel có thể thiếu CONFIG_NETFILTER_XT_MATCH_OWNER / CONFIG_IP_NF_FILTER /"
      log "      CONFIG_IP6_NF_FILTER / CONFIG_IP_NF_TARGET_REJECT, hoặc ROM không có iptables."
      log "      Kiểm tra: zcat /proc/config.gz | grep -E 'XT_MATCH_OWNER|NF_FILTER|NF_TARGET_REJECT'"
      return 1
    else
      log "[CẢNH BÁO] IPv6 KHÔNG được chặn (thiếu ip6tables và không có cmd connectivity)"
    fi
  fi
  : > "$ENABLED"   # nhớ trạng thái BẬT để áp dụng lại sau khi khởi động (nếu bật tuỳ chọn giữ quy tắc)
  return 0
}
do_clear() { clear_all; rm -f "$ENABLED"; log "[OK] Đã gỡ toàn bộ rule (cấu hình UID được giữ nguyên)"; }
do_toggle() {
  if [ -n "$(applied_uids)" ]; then log "[INFO] Đang chặn -> TẮT"; do_clear
  else log "[INFO] Đang tắt -> BẬT"; do_apply; fi
}
do_status() {
  if [ -f "$PERSIST" ]; then echo "persist=1"; else echo "persist=0"; fi
  echo "ipt4=$(ipt_state iptables)"
  echo "ipt6=$(ipt_state ip6tables)"
  echo "cmd=$(cmd_state)"
  echo "netd=$(netd_state)"
  echo "configured=$(uids_safe | wc -l)"
  a=$(applied_uids | tr '\n' ',' | sed 's/,$//')
  echo "applied=$a"
  if [ -n "$a" ]; then echo "active=yes"; else echo "active=no"; fi
}
do_list() {
  out=""
  if have pm; then
    out=$({ pm list packages -U -3 2>/dev/null | sed -n 's/^package:\([^ ]*\) uid:\([0-9]*\).*/\1|\2|0/p'
            pm list packages -U -s 2>/dev/null | sed -n 's/^package:\([^ ]*\) uid:\([0-9]*\).*/\1|\2|1/p'; })
  fi
  if [ -z "$out" ] && [ -r /data/system/packages.list ]; then
    out=$(awk '{print $1"|"$2"|"(($2+0<10000)?1:0)}' /data/system/packages.list)
  fi
  echo "$out"
}
do_add() {
  [ $# -gt 0 ] || { echo "Thiếu UID"; return 1; }
  for u in "$@"; do valid_uid "$u" || { echo "UID không hợp lệ hoặc bị cấm (<$MIN_UID): $u"; return 1; }; done
  { uids_raw; for u in "$@"; do echo "$u"; done; } | sort -un | write_conf
  echo "OK"
}
do_del() {
  [ $# -gt 0 ] || { echo "Thiếu UID"; return 1; }
  for u in "$@"; do uids_raw | grep -vx "$u" | write_conf; done
  echo "OK"
}
do_sync() {
  applied_uids | write_conf
  log "[OK] Đã cập nhật cấu hình từ trạng thái hệ thống: $(uids_raw | wc -l) UID"
}

# Giữ quy tắc sau khi khởi động lại: persist on|off|get ; boot = áp dụng lại nếu (tuỳ chọn bật) và (trước đó đang chặn). Chạy 1 lần rồi thoát.
do_persist() {
  case "$1" in
    on)  : > "$PERSIST"; echo "OK" ;;
    off) rm -f "$PERSIST"; echo "OK" ;;
    get|"") if [ -f "$PERSIST" ]; then echo 1; else echo 0; fi ;;
    *) echo "persist on|off|get"; return 1 ;;
  esac
}
do_boot() {
  [ -f "$PERSIST" ] || { log "[BOOT] Tuỳ chọn giữ quy tắc đang TẮT: không áp dụng lại"; return 0; }
  [ -f "$ENABLED" ] || { log "[BOOT] Trước khi tắt máy chặn mạng đang TẮT: không áp dụng lại"; return 0; }
  log "[BOOT] Áp dụng lại quy tắc chặn mạng sau khi khởi động"
  do_apply
  # netd/iptables đôi khi chưa sẵn sàng ngay sau boot: thử lại tối đa 3 lần nếu chưa có rule nào
  i=0; while [ -z "$(applied_uids)" ] && [ "$(uids_safe | wc -l)" -gt 0 ] && [ $i -lt 3 ]; do
    i=$((i+1)); sleep 10; log "[BOOT] Thử lại lần $i"; do_apply
  done
  return 0
}

case "$1" in
  persist)     shift; do_persist "$1" ;;
  boot)        do_boot ;;
  apply)       do_apply ;;
  clear)       do_clear ;;
  toggle)      do_toggle ;;
  unblock_all) do_clear; : | write_conf; log "[OK] Đã xoá toàn bộ danh sách chặn" ;;
  status)      do_status ;;
  list)        do_list ;;
  conf)        uids_raw ;;
  add)         shift; do_add "$@" ;;
  del)         shift; do_del "$@" ;;
  sync)        do_sync ;;
  log)         tail -n 80 "$LOG" 2>/dev/null ;;
  *) echo "Dùng: fw.sh {apply|clear|toggle|unblock_all|status|list|conf|add UID|del UID|sync|persist on|off|boot|log}"; exit 1 ;;
esac
exit $?
