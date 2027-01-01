#!/system/bin/sh
# Quick Root Toolbox - lõi lệnh (pin/hệ thống + Private DNS + mạng + chặn mạng theo app + backup module root + backup/restore app).
# Tác giả: Nguyễn Chung. Mỗi lần gọi chạy xong là thoát.
export PATH="/system/bin:/system/xbin:/vendor/bin:$PATH:/data/adb/ksu/bin"

case "$0" in */*) MODDIR=${0%/*} ;; *) MODDIR=. ;; esac
MODDIR=${TB_MODDIR:-$MODDIR}
CONF=${TB_CONF:-/data/adb/quick_toolbox}
mkdir -p "$CONF" 2>/dev/null

B=${TB_BAT:-/sys/class/power_supply/battery}
O=${TB_OPLUS:-/sys/class/oplus_chg/battery}
M=/sys/class/power_supply/bms
STOR_PATH=${TB_STOR:-/data}

rd() { [ -r "$1" ] && head -n1 "$1" 2>/dev/null; }
num() { case "$1" in ''|*[!0-9-]*) return 1;; esac; return 0; }

stale() { num "$cycle" && [ "$cycle" -gt 100 ] && [ "$1" -ge "$2" ]; }

collect() {
  level=$(rd $B/capacity); status=$(rd $B/status)
  temp=$(rd $B/temp); volt=$(rd $B/voltage_now); cur=$(rd $B/current_now)
  if [ -z "$level" ] || [ -z "$status" ] || [ -z "$temp" ] || [ -z "$volt" ]; then
    d=$(dumpsys battery 2>/dev/null)
    [ -z "$level" ]  && level=$(echo "$d" | sed -n 's/^ *level: *//p' | head -n1)
    [ -z "$temp" ]   && temp=$(echo "$d" | sed -n 's/^ *temperature: *//p' | head -n1)
    [ -z "$volt" ]   && volt=$(echo "$d" | sed -n 's/^ *voltage: *//p' | head -n1)
    if [ -z "$status" ]; then
      case "$(echo "$d" | sed -n 's/^ *status: *//p' | head -n1)" in
        2) status=Charging;; 3) status=Discharging;; 4) status="Not charging";; 5) status=Full;; esac
    fi
  fi
  temp_c=""; num "$temp" && temp_c=$(awk -v t="$temp" 'BEGIN{printf "%.1f", t/10}')
  volt_mv=""; num "$volt" && volt_mv=$(awk -v v="$volt" 'BEGIN{if(v>=100000)v=v/1000; printf "%.0f", v}')
  cur_ma=""
  if num "$cur"; then
    cur_ma=$(awk -v c="$cur" -v s="$status" 'BEGIN{a=(c<0)?-c:c; if(a>=30000)a=a/1000;
      if(s ~ /Dis/)a=-a; else if(s ~ /Charging|Full/)a=a; else a=(c<0)?-a:a; printf "%.0f", a}')
  fi
  power_w=""
  [ -n "$cur_ma" ] && [ -n "$volt_mv" ] && power_w=$(awk -v m="$cur_ma" -v v="$volt_mv" 'BEGIN{p=m*v/1e6; if(p<0)p=-p; printf "%.1f", p}')

  cycle=$(rd $O/battery_cc); num "$cycle" || cycle=$(rd $B/cycle_count); num "$cycle" || cycle=""
  # Sức khỏe pin: ưu tiên số của hãng (Oplus SOH, FCC) rồi mới tới sysfs chuẩn / Qualcomm bms.
  # Đã sạc hơn 100 chu kỳ mà vẫn báo >=100% thì nút đó chỉ chép dung lượng thiết kế: bỏ qua.
  full=""; design=""; src=""; health=""; full_mah=""; design_mah=""; health_bad=""
  s=$(rd $O/battery_soh)
  if num "$s" && [ "$s" -gt 0 ] && [ "$s" -le 100 ]; then
    if stale "$s" 100; then health_bad=1; else health=$s; src="$O/battery_soh"; fi
  fi
  for fam in "$O/battery_fcc:$O/design_capacity" "$B/charge_full:$B/charge_full_design" \
             "$B/energy_full:$B/energy_full_design" "$M/charge_full:$M/charge_full_design"; do
    f=${fam%%:*}; dd=${fam##*:}
    fv=$(rd "$f"); dv=$(rd "$dd")
    num "$fv" && num "$dv" && [ "$fv" -gt 0 ] && [ "$dv" -gt 0 ] 2>/dev/null || continue
    if stale "$fv" "$dv"; then health_bad=1; continue; fi
    case "$f" in
      *energy*) : ;;
      *) full_mah=$(awk -v v="$fv" 'BEGIN{if(v>=100000)v=v/1000; printf "%.0f", v}')
         design_mah=$(awk -v v="$dv" 'BEGIN{if(v>=100000)v=v/1000; printf "%.0f", v}') ;;
    esac
    if [ -z "$health" ]; then health=$(awk -v f="$fv" -v d="$dv" 'BEGIN{printf "%.1f", f*100/d}'); src=$f; fi
    break
  done
  [ -n "$health" ] && health_bad=""
  # Bộ nhớ trong (phân vùng /data = dung lượng người dùng thấy)
  stor_total=""; stor_free=""
  st=$(stat -f -c '%S %b %a' "$STOR_PATH" 2>/dev/null)
  if [ -n "$st" ]; then
    set -- $st
    stor_total=$(awk -v s="$1" -v b="$2" 'BEGIN{printf "%.0f", s*b/1048576}')
    stor_free=$(awk -v s="$1" -v b="$3" 'BEGIN{printf "%.0f", s*b/1048576}')
  else
    st=$(df -k "$STOR_PATH" 2>/dev/null | awk 'NR>1{t=$2;a=$4} END{if(t)print t, a}')
    if [ -n "$st" ]; then
      set -- $st
      stor_total=$(awk -v t="$1" 'BEGIN{printf "%.0f", t/1024}'); stor_free=$(awk -v a="$2" 'BEGIN{printf "%.0f", a/1024}')
    fi
  fi
  # Trạng thái bootloader (locked/unlocked) + verified boot
  bl_dev=$(getprop ro.boot.vbmeta.device_state); bl_fl=$(getprop ro.boot.flash.locked); bl_vb=$(getprop ro.boot.verifiedbootstate)
  bl=unknown
  case "$bl_dev" in unlocked|locked) bl=$bl_dev ;; esac
  if [ "$bl" = unknown ]; then case "$bl_fl" in 0) bl=unlocked ;; 1) bl=locked ;; esac; fi
  if [ "$bl" = unknown ]; then case "$bl_vb" in orange) bl=unlocked ;; green) bl=locked ;; esac; fi
}

do_info() {
  collect
  echo "level=$level"; echo "status=$status"; echo "temp_c=$temp_c"
  echo "cur_ma=$cur_ma"; echo "cur_raw=$cur"; echo "volt_mv=$volt_mv"; echo "power_w=$power_w"
  echo "cycle=$cycle"; echo "health=$health"; echo "full_mah=$full_mah"; echo "design_mah=$design_mah"
  echo "health_src=$src"; echo "health_bad=$health_bad"; echo "stor_total=$stor_total"; echo "stor_free=$stor_free"; echo "bl=$bl"; echo "bl_vb=$bl_vb"
  echo "model=$(getprop ro.product.model)"; for _p in ro.vendor.oplus.market.name ro.oplus.market.name ro.product.marketname ro.vendor.oplus.market.enname ro.product.vendor.marketname ro.product.odm.marketname; do _v=$(getprop $_p); [ -n "$_v" ] && { echo "mname=$_v"; break; }; done; echo "android=$(getprop ro.build.version.release)"; echo "build=$(getprop ro.build.display.id)"
  # Thời gian chạy (tính cả lúc ngủ sâu) = /proc/uptime; thời gian thức = đồng hồ monotonic (dừng khi ngủ sâu) -> ngủ sâu = hiệu số
  _up=$(cut -d' ' -f1 /proc/uptime 2>/dev/null); _up=${_up%%.*}; _mono=$(sed -n 's/^now at \([0-9][0-9]*\) nsecs.*/\1/p' /proc/timer_list 2>/dev/null | head -n1)
  echo "up_s=$_up"; [ -n "$_mono" ] && echo "awake_s=$((_mono/1000000000))"
  echo "root=$(id -u)"
}

do_report() {
  collect
  na() { [ -n "$1" ] && echo "$1" || echo "N/A"; }
  echo "== Quick Root Toolbox: báo cáo pin =="
  echo "Pin: $(na "$level")% ($(na "$status"))"
  if [ -n "$health" ]; then
    echo "Sức khỏe pin: ${health}% ${full_mah:+($full_mah/$design_mah mAh)}"
    echo "  nguồn: $src (pin kép: giá trị theo node hệ thống báo)"
  else echo "Sức khỏe pin: N/A (không tìm thấy node sysfs)"; fi
  echo "Chu kỳ sạc: $(na "$cycle")"
  echo "Nhiệt độ: $(na "$temp_c") °C"
  echo "Dòng: $(na "$cur_ma") mA · Công suất ~$(na "$power_w") W"
  echo "Điện áp: $(na "$volt_mv") mV"
  echo "Bootloader: $(na "$bl") (verified boot: $(na "$bl_vb"))"
  echo "Bộ nhớ trống: $(na "$stor_free")/$(na "$stor_total") MB"
}

# Lần rút sạc gần nhất: đọc lịch sử pin do Android tự ghi (dumpsys batterystats --history, "Format: 2": dòng "MM-DD hh:mm:ss.mmm LLL ... +plugged/-plugged").
# Bỏ qua các lần cắm sạc nháy dưới 30 giây (bộ sạc báo chập chờn). Chạy một lần rồi thoát, không ghi gì, không nền.
# Cùng lượt đọc này cộng dồn "thời gian chạy" (máy bật) và "thời gian thức" (CPU chạy: cờ +running/-running) kể từ mốc rút sạc, bỏ qua lúc tắt máy (SHUTDOWN→START).
# Xuất: plugged=0|1, unplug_level=%, unplug_ts=epoch, elapsed=giây từ lúc rút, run_s=giây máy chạy, awake_s=giây CPU thức, fallback=1 nếu chưa có lần rút (tính từ đầu bản ghi), err=lý do nếu không đọc được.
do_unplug() {
  now=$(date +%s 2>/dev/null)
  plugged=0
  pw=$(dumpsys battery 2>/dev/null | grep -i 'powered: *true' | head -n1)
  [ -n "$pw" ] && plugged=1
  echo "plugged=$plugged"; echo "now=$now"
  nmd=$(date +%m-%d 2>/dev/null); nhms=$(date +%H:%M:%S 2>/dev/null)
  r=$(dumpsys batterystats --history 2>/dev/null | awk -v nowmd="$nmd" -v nowhms="$nhms" '
    function tms(md, hms,   m, h) {
      split(md, m, "-"); split(hms, h, ":")
      return ((cum[m[1] + 0] + m[2]) * 86400 + h[1] * 3600 + h[2] * 60) * 1000 + h[3] * 1000
    }
    BEGIN { split("0 31 59 90 120 151 181 212 243 273 304 334", cum, " "); tprev = -1
            tnow = (nowmd != "" && nowhms != "") ? tms(nowmd, nowhms) : -1 }
    $1 !~ /^[0-9][0-9]-[0-9][0-9]$/ || $2 !~ /^[0-9][0-9]:[0-9][0-9]:[0-9][0-9]/ { next }
    { hms = substr($2, 1, 8); t = tms($1, $2); st = ($3 == "START")
      if (tprev >= 0) {
        if (t < tprev - 200 * 86400000) t += 365 * 86400000          # sang năm mới
        if (!down && !st && t > tprev) { dt = t - tprev; run += dt; if (running) awake += dt; if (screen) scr += dt }
      }
      tprev = t
      if (st) { down = 0; running = 0; screen = 0 }
      if ($3 ~ /SHUTDOWN/) { down = 1; running = 0; screen = 0 }
      if ($0 ~ / \+running( |$)/) running = 1
      if ($0 ~ / -running( |$)/) running = 0
      if ($0 ~ / \+screen( |$)/) screen = 1
      if ($0 ~ / -screen( |$)/) screen = 0
      if ($3 !~ /^[0-9][0-9][0-9]$/) next
      lvl = $3 + 0
      if (!first) { first = 1; flvl = lvl; fmd = $1; fhms = hms }
      if ($0 ~ / \+plugged( |$)/ && !pl) { pl = 1; pstart = t }
      if ($0 ~ / -plugged( |$)/ && pl) {
        pl = 0
        if (t - pstart >= 30000) { have = 1; ulvl = lvl; umd = $1; uhms = hms; run = 0; awake = 0; scr = 0 }   # mốc mới: đếm lại từ lúc rút
      }
    }
    END {
      if (tnow >= 0 && tprev >= 0 && !down) {                         # đoạn từ sự kiện cuối đến bây giờ, giữ trạng thái cuối
        if (tnow < tprev - 200 * 86400000) tnow += 365 * 86400000
        if (tnow > tprev) { dt = tnow - tprev; run += dt; if (running) awake += dt; if (screen) scr += dt }
      }
      printf "run_s=%.0f\nawake_s=%.0f\nscreen_s=%.0f\n", run / 1000, awake / 1000, scr / 1000
      if (!have) { print "found=0"; if (first) { print "first_level=" flvl; print "first_md=" fmd; print "first_hms=" fhms }; exit }
      print "found=1"; print "unplug_level=" ulvl; print "unplug_md=" umd; print "unplug_hms=" uhms }')
  if [ -z "$r" ]; then echo "err=Không đọc được lịch sử pin (dumpsys batterystats không trả dữ liệu)"; return 0; fi
  gk() { echo "$r" | sed -n "s/^$1=//p" | head -n1; }
  if [ "$(gk found)" = 1 ]; then ul=$(gk unplug_level); umd=$(gk unplug_md); uh=$(gk unplug_hms)
  else # chưa có lần rút sạc nào trong bản ghi: dùng mốc đầu bản ghi (đánh dấu fallback=1)
    ul=$(gk first_level); umd=$(gk first_md); uh=$(gk first_hms)
    if [ -z "$ul" ]; then echo "err=Lịch sử pin trống hoặc không đọc được định dạng"; return 0; fi
    echo "fallback=1"
  fi
  echo "unplug_level=$ul"; echo "run_s=$(gk run_s)"; echo "awake_s=$(gk awake_s)"; echo "screen_s=$(gk screen_s)"
  ts=""
  if [ -n "$umd" ] && [ -n "$now" ]; then
    yr=$(date +%Y 2>/dev/null)
    for y in "$yr" $((yr - 1)); do
      ae=$(date -d "$y-$umd $uh" +%s 2>/dev/null); [ -z "$ae" ] && ae=$(busybox date -d "$y-$umd $uh" +%s 2>/dev/null)
      if num "$ae" && [ "$ae" -le "$now" ]; then ts=$ae; break; fi
    done
  fi
  if [ -n "$ts" ]; then echo "unplug_ts=$ts"; echo "elapsed=$(( now - ts ))"
  else echo "err=Không quy đổi được giờ rút sạc ($umd $uh)"; fi
}

g() { v=$(settings get "$1" "$2" 2>/dev/null); case "$v" in ''|null) v=0;; esac; echo "$v"; }

launcher_pkg() {
  p=$(cmd package resolve-activity --brief -c android.intent.category.HOME -a android.intent.action.MAIN 2>/dev/null | tail -n1 | cut -d/ -f1)
  case "$p" in ''|android) return 1;; esac
  echo "$p"
}

# IP Wi-Fi: IPv4 của giao diện wlanN đang có địa chỉ (không tính swlan/ap hotspot, rmnet dữ liệu di động, link-local)
wifi_ip() {
  v=$(ip -4 -o addr show 2>/dev/null | awk '$2 ~ /^wlan[0-9]+$/ && $3=="inet" { split($4,a,"/"); if (a[1] !~ /^169\.254\./) { print a[1]; exit } }')
  [ -n "$v" ] || v=$(ip -4 addr show wlan0 2>/dev/null | sed -n 's/.*inet \([0-9.]*\).*/\1/p' | grep -v '^169\.254\.' | head -n1)
  echo "$v"
}

# Cổng Gỡ lỗi không dây (TLS): 1) thuộc tính service.adb.tls.port; 2) cổng LISTEN thuộc tiến trình adbd (khớp inode socket);
# 3) dự phòng: cổng LISTEN bất kỳ của uid shell (2000), bỏ 5555/cổng tcpip cũ. Trống = chưa bật xong / chưa được cho phép.
wadb_port() {
  p=$(getprop service.adb.tls.port 2>/dev/null)
  case "$p" in ''|*[!0-9]*|0) ;; *) echo "$p"; return 0 ;; esac
  skip=" 5555 $(getprop service.adb.tcp.port 2>/dev/null) "
  lst=$(for f in /proc/net/tcp6 /proc/net/tcp; do awk 'NR>1&&$4=="0A"&&$8==2000{split($2,a,":");print a[2], $10}' "$f" 2>/dev/null; done)
  [ -n "$lst" ] || return 1
  inos=" "
  for pid in $(pidof adbd 2>/dev/null); do
    inos="$inos$(for fd in /proc/$pid/fd/*; do readlink "$fd" 2>/dev/null; done | sed -n 's/^socket:\[\([0-9]*\)\]$/\1/p' | tr '\n' ' ')"
  done
  c1=$(echo "$lst" | awk -v I="$inos" 'index(I, " " $2 " ") { print $1 }')
  c2=$(echo "$lst" | awk '{ print $1 }')
  for cand in "$c1" "$c2"; do
    for ph in $cand; do
      d=$((0x$ph))
      [ "$d" -ge 1024 ] 2>/dev/null || continue
      case "$skip" in *" $d "*) continue ;; esac
      echo "$d"; return 0
    done
  done
  return 1
}

do_state() {
  echo "dev=$(g global development_settings_enabled)"
  echo "adb=$(g global adb_enabled)"
  w=$(g global adb_wifi_enabled); echo "wadb=$w"
  # Chỉ dò IP/cổng khi Gỡ lỗi không dây đang bật. IP lấy từ giao diện Wi-Fi (wlanN), KHÔNG theo tuyến mặc định
  # (khi tắt Wi-Fi mà còn dữ liệu di động thì tuyến mặc định trả về IP mạng di động → báo sai là đã có Wi-Fi).
  ip=""; port=""
  if [ "$w" = 1 ]; then ip=$(wifi_ip); [ -n "$ip" ] && port=$(wadb_port); fi
  echo "wadb_ip=$ip"; echo "wadb_port=$port"
  if [ -n "$port" ] && [ -n "$ip" ]; then echo "wadb_addr=$ip:$port"; else echo "wadb_addr="; fi
  echo "touches=$(g system show_touches)"
  echo "pointer=$(g system pointer_location)"
  echo "launcher=$(launcher_pkg)"
  pdm=$(settings get global private_dns_mode 2>/dev/null); case "$pdm" in ''|null) pdm=opportunistic;; esac
  pdh=$(settings get global private_dns_specifier 2>/dev/null); case "$pdh" in null) pdh="";; esac
  echo "keepon=$(keepon_state)"
  echo "dns_mode=$pdm"; echo "dns_host=$pdh"; echo "dns_saved=$(dns_saved | tr '\n' ',' | sed 's/,$//')"
  bk_state
}

do_set() {
  k="$1"; v="$2"
  case "$v" in 0|1) ;; *) echo "Giá trị không hợp lệ"; return 1 ;; esac
  case "$k" in
    dev)     settings put global development_settings_enabled "$v" ;;
    adb)     settings put global adb_enabled "$v" ;;
    wadb)    settings put global adb_wifi_enabled "$v"
             # Bật: chờ tối đa ~6 giây cho adbd mở cổng (hệ thống có thể hỏi "Cho phép gỡ lỗi qua Wi-Fi trên mạng này?"). Chạy xong là thoát.
             if [ "$v" = 1 ] && [ -n "$(wifi_ip)" ]; then
               n=0; while [ "$n" -lt 6 ]; do [ -n "$(wadb_port)" ] && break; sleep 1; n=$((n+1)); done
             else sleep 1; fi ;;
    touches) settings put system show_touches "$v" ;;
    pointer) settings put system pointer_location "$v" ;;
    keepon)  do_keepon "$v" ;;
    bk_auto) bk_auto_set "$v" ;;
    fw_persist) sh "$MODDIR/fw.sh" persist "$([ "$v" = 1 ] && echo on || echo off)" ;;
    *) echo "Khoá không hợp lệ"; return 1 ;;
  esac
}

# ColorOS không đăng ký action chuẩn APPLICATION_DEVELOPMENT_SETTINGS:
# thử lần lượt component trực tiếp/SubSettings, cuối cùng mở Cài đặt chính.
open_devmenu() {
  for cmd in \
    "am start --user 0 -n com.android.settings/com.android.settings.Settings\\\$DevelopmentSettingsActivity" \
    "am start --user 0 -n com.android.settings/com.android.settings.DevelopmentSettings" \
    "am start --user 0 -n com.android.settings/com.android.settings.SubSettings --es :settings:show_fragment com.android.settings.development.DevelopmentSettingsDashboardFragment" \
    "am start --user 0 -a com.android.settings.APPLICATION_DEVELOPMENT_SETTINGS" \
    "am start --user 0 -a android.settings.APPLICATION_DEVELOPMENT_SETTINGS" \
    "am start --user 0 -a android.settings.SETTINGS"
  do
    out=$(eval "$cmd" 2>&1)
    case "$out" in
      *Error*|*error*|*Exception*|*"unable to resolve"*) continue ;;
      *) echo "Đã mở Tùy chọn nhà phát triển"; return 0 ;;
    esac
  done
  echo "Đã mở Cài đặt, tìm Tùy chọn nhà phát triển trong ô tìm kiếm"
  return 0
}

do_act() {
  case "$1" in
    devmenu)  open_devmenu ;;
    systemui) pkill -f 'com.android.systemu[i]' || killall com.android.systemui ;;
    launcher)
      for p in "$(launcher_pkg)" com.android.launcher com.oppo.launcher com.oplus.launcher; do
        [ -n "$p" ] && pm path "$p" >/dev/null 2>&1 && { am force-stop "$p"; echo "Đã force-stop $p"; return 0; }
      done
      echo "Không tìm thấy launcher"; return 1 ;;
    trim)     do_cache clean ;;
    dexopt)
      # Giữ exit code thật của cmd: pipe qua tail sẽ nuốt mã lỗi và báo thành công giả.
      out=$(cmd package compile -m speed-profile -a 2>&1); code=$?
      printf '%s\n' "$out" | tail -n 15
      if [ "$code" -eq 0 ]; then echo "Hoàn tất tối ưu ART"; else echo "Lỗi tối ưu ART (mã $code)"; fi
      return "$code" ;;
    bgdexopt)
      out=$(cmd package bg-dexopt-job 2>&1); code=$?
      printf '%s\n' "$out" | tail -n 10
      if [ "$code" -eq 0 ]; then echo "Hoàn tất bg-dexopt-job"; else echo "Lỗi bg-dexopt-job (mã $code)"; fi
      return "$code" ;;
    softreboot) setprop ctl.restart zygote 2>/dev/null || { stop; start; } ;;   # khởi động lại mềm: restart zygote (dự phòng stop/start)
    reboot)     /system/bin/reboot ;;
    recovery)   /system/bin/reboot recovery ;;
    bootloader) /system/bin/reboot bootloader ;;
    edl)        /system/bin/reboot edl ;;
    *) echo "Tác vụ không hợp lệ"; return 1 ;;
  esac
}

# ---------------- Giữ màn hình luôn sáng ----------------
# Không có tiến trình nền: chỉ đổi 2 setting hệ thống rồi thoát. Tắt đi sẽ khôi phục giá trị cũ.
KEEP_FILE="$CONF/keepon.saved"
KEEP_VAL=2147483647
keepon_state() {
  t=$(settings get system screen_off_timeout 2>/dev/null)
  num "$t" && [ "$t" -ge 2000000000 ] 2>/dev/null && { echo 1; return; }
  echo 0
}
do_keepon() {
  if [ "$1" = 1 ]; then
    if [ "$(keepon_state)" = 0 ]; then
      { echo "timeout=$(g system screen_off_timeout)"; echo "stay=$(g global stay_on_while_plugged_in)"; } > "$KEEP_FILE"
    fi
    settings put system screen_off_timeout "$KEEP_VAL" || return 1
    settings put global stay_on_while_plugged_in 7
    echo "OK"
  else
    ot=$(sed -n 's/^timeout=//p' "$KEEP_FILE" 2>/dev/null | head -n1)
    os=$(sed -n 's/^stay=//p' "$KEEP_FILE" 2>/dev/null | head -n1)
    num "$ot" && [ "$ot" -gt 0 ] && [ "$ot" -lt 2000000000 ] 2>/dev/null || ot=60000
    num "$os" || os=0
    settings put system screen_off_timeout "$ot" || return 1
    settings put global stay_on_while_plugged_in "$os"
    rm -f "$KEEP_FILE"; echo "OK"
  fi
}

# ---------------- Cache ứng dụng ----------------
C_CE=${TB_C_CE:-/data/data}
C_DE=${TB_C_DE:-/data/user_de/0}
C_EXT=${TB_C_EXT:-/data/media/0/Android/data}
fmt_kb() { awk -v k="$1" 'BEGIN{ if(k>=1048576)printf "%.2f GB",k/1048576; else if(k>=1024)printf "%.1f MB",k/1024; else printf "%d KB",k }'; }
# Thư mục cache thật: bỏ qua symlink (cả thư mục cache lẫn thư mục app cha)
# để root không xoá nội dung đích mà app cố tình trỏ ra ngoài.
is_cache_dir() { [ -d "$1" ] && [ ! -L "$1" ] && [ ! -L "${1%/cache}" ]; }
cache_dirs() { for d in "$C_CE"/*/cache "$C_DE"/*/cache "$C_EXT"/*/cache; do is_cache_dir "$d" && echo "$d"; done; }
cache_kb() { # tổng dung lượng nội dung các thư mục cache (trừ phần overhead 4KB của chính thư mục)
  set --
  for d in "$C_CE"/*/cache "$C_DE"/*/cache "$C_EXT"/*/cache; do is_cache_dir "$d" && set -- "$@" "$d"; done
  [ $# -gt 0 ] || { echo 0; return; }
  du -sk "$@" 2>/dev/null | awk '{ if ($1 > 4) s += $1 - 4 } END { printf "%d", s + 0 }'
}
do_cache() {
  case "$1" in
    size) echo "$(cache_kb)" ;;
    clean)
      before=$(cache_kb); manual=""
      pm trim-caches 999G >/dev/null 2>&1
      after=$(cache_kb)
      if [ "$before" -gt 1024 ] && [ $((before - after)) -lt $((before / 2)) ]; then
        # trim-caches bị ROM bỏ qua/không xoá đủ: xoá tay nội dung thư mục cache
        for d in $(cache_dirs); do
          case "$d" in */com.oneplus.ace3v/cache) continue ;; esac
          rm -rf "$d"/* "$d"/.[!.]* "$d"/..?* 2>/dev/null
        done
        after=$(cache_kb); manual=" (xoá thủ công)"
      fi
      freed=$((before - after)); [ "$freed" -lt 0 ] && freed=0
      echo "OK: đã dọn ~$(fmt_kb $freed)$manual · trước $(fmt_kb $before), còn $(fmt_kb $after)" ;;
    list) # cache list -> gói|KB (cache CE+DE+ngoài), lớn nhất trước, bỏ app không có cache
      set --
      for d in "$C_CE"/*/cache "$C_DE"/*/cache "$C_EXT"/*/cache; do is_cache_dir "$d" && set -- "$@" "$d"; done
      [ $# -gt 0 ] || return 0
      du -sk "$@" 2>/dev/null | awk '{ k=$1-4; if (k<0) k=0; p=$2; sub(/\/cache$/,"",p); sub(/.*\//,"",p); s[p]+=k } END { for (p in s) if (s[p]>0) print p "|" s[p] }' | sort -t'|' -k2,2nr ;;
    app) # cache app <gói>: dọn cache của MỘT ứng dụng (CE + DE + bộ nhớ ngoài)
      p="$2"; okpkg "$p" || { echo "ERR: tên gói không hợp lệ"; return 1; }
      [ "$p" = com.oneplus.ace3v ] && { echo "OK: bỏ qua cache của chính OnePlus Ace3V"; return 0; }
      before=0; for d in "$C_CE/$p/cache" "$C_DE/$p/cache" "$C_EXT/$p/cache"; do
        is_cache_dir "$d" && before=$((before + $(du -sk "$d" 2>/dev/null | awk '{k=$1-4; if(k<0)k=0; printf "%d",k}'))); done
      am force-stop "$p" >/dev/null 2>&1
      for d in "$C_CE/$p/cache" "$C_DE/$p/cache" "$C_EXT/$p/cache"; do
        # Bỏ qua cache là symlink: không xoá nội dung đích trỏ ra ngoài.
        is_cache_dir "$d" && rm -rf "$d"/* "$d"/.[!.]* "$d"/..?* 2>/dev/null
      done
      echo "OK: $p đã dọn ~$(fmt_kb $before)" ;;
    *) echo "Lệnh cache không hợp lệ"; return 1 ;;
  esac
}


# ---------------- Private DNS ----------------
valid_host() {
  h="$1"
  [ "${#h}" -ge 4 ] && [ "${#h}" -le 253 ] || return 1
  echo "$h" | grep -Eq '^([A-Za-z0-9]([A-Za-z0-9-]{0,61}[A-Za-z0-9])?\.)+[A-Za-z0-9]([A-Za-z0-9-]{0,61}[A-Za-z0-9])?$' || return 1
  echo "$h" | grep -Eq '^[0-9.]+$' && return 1
  return 0
}
dns_saved() { grep -v '^$' "$CONF/dns_saved.list" 2>/dev/null; }
flush_dns() { ndc resolver flushdefaultif >/dev/null 2>&1; return 0; }
do_dns() {
  case "$1" in
    off)  settings put global private_dns_mode off || return 1; flush_dns; echo "OK" ;;
    auto) settings put global private_dns_mode opportunistic || return 1; flush_dns; echo "OK" ;;
    host)
      h=$(echo "$2" | tr 'A-Z' 'a-z')
      valid_host "$h" || { echo "Hostname không hợp lệ: $2"; return 1; }
      settings put global private_dns_specifier "$h" || return 1
      settings put global private_dns_mode hostname || return 1
      flush_dns; echo "OK" ;;
    save)
      h=$(echo "$2" | tr 'A-Z' 'a-z')
      valid_host "$h" || { echo "Hostname không hợp lệ: $2"; return 1; }
      f="$CONF/dns_saved.list"; touch "$f"
      { grep -vxF "$h" "$f"; echo "$h"; } | tail -n 12 > "$f.tmp" && mv "$f.tmp" "$f"
      echo "OK" ;;
    drop)
      h=$(echo "$2" | tr 'A-Z' 'a-z'); f="$CONF/dns_saved.list"
      [ -f "$f" ] && { grep -vxF "$h" "$f" > "$f.tmp"; mv "$f.tmp" "$f"; }
      echo "OK" ;;
    *) echo "Lệnh DNS không hợp lệ"; return 1 ;;
  esac
}

# ---------------- Thông số mạng: tín hiệu + ping + tốc độ (chỉ chạy khi được gọi, không nền) ----------------
# Dùng ERE (-E): sed/grep của Android (bionic) không hiểu \? \+ trong BRE
sig_val() { # sig_val <khoá> <văn bản>: số đầu tiên hợp lệ của khoá (bỏ 2147483647 = không có)
  printf '%s\n' "$2" | grep -oE "$1=-?[0-9]+" | sed -E "s/^$1=//" | grep -v '^2147483647$' | head -n1
}
wf_val() { printf '%s' "$2" | grep -oE "(^|, )$1[^,]*" | head -n1 | sed "s/^.*$1//" | tr -cd '0-9a-zA-Z.-'; }
upt() { awk '{print $1}' /proc/uptime; }
do_net() {
  case "$1" in
    signal)
      ifc=$(ip route get 1.1.1.1 2>/dev/null | sed -nE 's/.* dev ([^ ]+).*/\1/p' | head -n1)
      case "$ifc" in wlan*) t=wifi;; '') t=none;; *) t=mobile;; esac
      echo "net_if=$ifc"; echo "net_type=$t"
      wi=$(dumpsys wifi 2>/dev/null | grep -m1 'mWifiInfo')
      [ -n "$wi" ] || wi=$(cmd wifi status 2>/dev/null | grep -m1 'RSSI')
      echo "wifi_ssid=$(printf '%s' "$wi" | sed -nE 's/.*SSID: "([^"]*)".*/\1/p' | head -n1)"
      echo "wifi_rssi=$(wf_val 'RSSI: ' "$wi")"
      echo "wifi_link=$(wf_val 'Link speed: ' "$wi" | tr -cd '0-9')"
      echo "wifi_freq=$(wf_val 'Frequency: ' "$wi" | tr -cd '0-9')"
      echo "wifi_std=$(wf_val 'Wi-Fi standard: ' "$wi")"
      tr=$(dumpsys telephony.registry 2>/dev/null | grep 'mSignalStrength')
      nr_rsrp=$(sig_val ssRsrp "$tr"); [ -n "$nr_rsrp" ] || nr_rsrp=$(sig_val csiRsrp "$tr")
      nr_rsrq=$(sig_val ssRsrq "$tr"); [ -n "$nr_rsrq" ] || nr_rsrq=$(sig_val csiRsrq "$tr")
      nr_sinr=$(sig_val ssSinr "$tr"); [ -n "$nr_sinr" ] || nr_sinr=$(sig_val csiSinr "$tr")
      if [ -n "$nr_rsrp" ]; then rsrp=$nr_rsrp; rsrq=$nr_rsrq; sinr=$nr_sinr
      else rsrp=$(sig_val rsrp "$tr"); rsrq=$(sig_val rsrq "$tr"); sinr=$(sig_val rssnr "$tr"); fi
      echo "mob_rsrp=$rsrp"; echo "mob_rsrq=$rsrq"; echo "mob_sinr=$sinr"
      echo "mob_op=$(getprop gsm.operator.alpha | cut -d, -f1)"
      echo "mob_tech=$(getprop gsm.network.type | cut -d, -f1)"
      ;;
    ping)
      out=""; host=""
      for h in 1.1.1.1 8.8.8.8; do
        out=$(ping -c 5 -W 2 "$h" 2>&1); echo "$out" | grep -q 'min/avg/max' && { host=$h; break; }
      done
      if [ -z "$host" ]; then echo "ping_err=$(echo "$out" | tail -n 2 | tr '\n' ' ' | cut -c1-120)"; return 0; fi
      echo "ping_host=$host"
      echo "ping_loss=$(echo "$out" | sed -nE 's/.* ([0-9.]+)% packet loss.*/\1/p' | head -n1)"
      ln=$(echo "$out" | grep 'min/avg/max' | head -n1); v=${ln#*= }; v=${v%% *}
      oldifs=$IFS; IFS=/; set -- $v; IFS=$oldifs
      jit=$(echo "$out" | grep -oE 'time=[0-9.]+' | sed 's/time=//' | awk 'NR>1{d=$1-p; if(d<0)d=-d; s+=d; c++} {p=$1} END{if(c) printf "%.1f", s/c}')
      [ -n "$jit" ] || jit=$4
      echo "ping_min=$1"; echo "ping_avg=$2"; echo "ping_max=$3"; echo "ping_jitter=$jit" ;;
    down|up)
      # Đo bằng 4 luồng song song trong ~8 giây (curl hoặc wget của busybox), trả về KB/s (1 KB = 1024 byte)
      T=${TB_TMP:-/data/local/tmp}; f="$T/qt_spd_$$"; mkdir -p "$T"; rm -f "$f".*
      BB=""; for b in /data/adb/ksu/bin/busybox /data/adb/magisk/busybox /data/adb/ap/bin/busybox; do [ -x "$b" ] && { BB=$b; break; }; done
      HC=no; command -v curl >/dev/null 2>&1 && HC=yes
      info="curl=$HC bb=$([ -n "$BB" ] && echo yes || echo no)"
      if [ "$1" = down ]; then
        last=""
        for u in "https://speed.cloudflare.com/__down?bytes=100000000" "https://speed.cloudflare.com/__down?bytes=25000000" "https://speed.hetzner.de/100MB.bin" "http://speedtest.tele2.net/100MB.zip" "http://ipv4.download.thinkbroadband.com/100MB.zip"; do
          t0=$(upt)
          for i in 1 2 3 4; do
            if [ $HC = yes ]; then ( curl -sL -m 8 -o /dev/null -w '%{size_download} %{http_code}' "$u" > "$f.$i" 2>"$f.$i.e" ) &
            elif [ -n "$BB" ]; then ( timeout 8 "$BB" wget -q -T 6 -O "$f.$i.d" "$u" 2>"$f.$i.e"; wc -c < "$f.$i.d" > "$f.$i" 2>/dev/null; rm -f "$f.$i.d" ) &
            fi
          done
          wait; t1=$(upt)
          n=$(for x in "$f".[1-4]; do cat "$x" 2>/dev/null; echo; done | awk '{s+=$1} END{printf "%.0f", s}')
          code=$(awk '{print $2}' "$f.1" 2>/dev/null); er=$(head -c 60 "$f.1.e" 2>/dev/null | tr '\n' ' ')
          rm -f "$f".*
          if [ "${n:-0}" -gt 100000 ]; then
            echo "down_kbs=$(awk -v n="$n" -v a="$t0" -v b="$t1" 'BEGIN{d=b-a; if(d<0.5)d=0.5; printf "%.0f", n/1024/d}')"; return 0
          fi
          last="$last [${u#*//}: http=${code:--} ${er}]"
        done
        echo "down_err=$info $last"
      else
        N=12582912; head -c $N /dev/zero > "$f.up" 2>/dev/null
        for u in "https://speed.cloudflare.com/__up" "http://speedtest.tele2.net/upload.php"; do
          t0=$(upt)
          for i in 1 2 3 4; do
            if [ $HC = yes ]; then ( curl -s -m 8 -o /dev/null --data-binary @"$f.up" -w '%{size_upload}' "$u" > "$f.$i" 2>/dev/null ) &
            elif [ -n "$BB" ]; then ( timeout 10 "$BB" wget -q -T 8 -O /dev/null --post-file="$f.up" "$u" 2>/dev/null && echo $N > "$f.$i" ) &
            fi
          done
          wait; t1=$(upt)
          n=$(for x in "$f".[1-4]; do cat "$x" 2>/dev/null; echo; done | awk '{s+=$1} END{printf "%.0f", s}'); rm -f "$f".[1-4]
          if [ "${n:-0}" -gt 100000 ]; then
            rm -f "$f".*; echo "up_kbs=$(awk -v n="$n" -v a="$t0" -v b="$t1" 'BEGIN{d=b-a; if(d<0.5)d=0.5; printf "%.0f", n/1024/d}')"; return 0
          fi
        done
        rm -f "$f".*; echo "up_err=$info"
      fi ;;
    *) echo "Tác vụ mạng không hợp lệ"; return 1 ;;
  esac
}

# ---------------- Backup module root (chạy trực tiếp, không nền, không tự chạy khi boot) ----------------
bk_dest()    { ( . "$MODDIR/backup/config.sh" 2>/dev/null; echo "$DEST" ); }
# Tự backup khi khởi động: chỉ là một cờ; service.sh chạy backup.sh MỘT lần sau boot rồi thoát (không daemon)
AUTO_FLAG="$CONF/auto_backup"
# Số bản backup giữ lại: lưu ở $CONF/backup_keep (không bị ghi đè khi cập nhật module); 0 = không giới hạn
KEEP_CONF="$CONF/backup_keep"
bk_keep_get() { k=$(cat "$KEEP_CONF" 2>/dev/null); case "$k" in ''|*[!0-9]*) k=$( . "$MODDIR/backup/config.sh" 2>/dev/null; echo "${KEEP:-2}" ) ;; esac; echo "$k"; }
bk_keep_set() { case "$1" in ''|*[!0-9]*) echo "ERR: số không hợp lệ"; return 1;; esac; [ "$1" -le 999 ] || { echo "ERR: tối đa 999"; return 1; }
  mkdir -p "$CONF"; echo "$1" > "$KEEP_CONF" && echo "OK" || echo "ERR: không ghi được"; }
bk_auto_set() {
  if [ "$1" = 1 ]; then : > "$AUTO_FLAG" && chmod 600 "$AUTO_FLAG"; echo "OK"
  else rm -f "$AUTO_FLAG"; echo "OK"; fi
}
# Bản backup: file <thời-gian>.tar.gz, bản mã hoá mật khẩu
# <thời-gian>.tar.gz.enc, hoặc thư mục <thời-gian>/ (bản cũ), cũ → mới.
# Bản .enc chỉ khôi phục được trong app bằng mật khẩu (app giải mã ra
# bản trần tạm rồi mới gọi restore.sh); backup tự động sau khởi động
# không có mật khẩu nên vẫn là .tar.gz chưa mã hoá.
bk_list() { d=$(bk_dest); ls -1d "$d"/20*.tar.gz "$d"/20*.tar.gz.enc "$d"/20*/ 2>/dev/null | sed 's#/$##' | sort; }
# Đường dẫn staging mã hoá: chỉ trong filesDir riêng của app, tên file
# đơn giản, không .. — app mã hoá/giải mã ở đó, script root chỉ chép.
ok_stage_path() {
  case "$1" in
    /data/data/com.oneplus.ace3v/files/backup-enc/*|/data/user/0/com.oneplus.ace3v/files/backup-enc/*) ;;
    *) return 1 ;;
  esac
  case "$1" in *..*|*[!A-Za-z0-9._/-]*) return 1 ;; esac
  case "${1##*/}" in ''|.*) return 1 ;; esac
  return 0
}
app_uid_of() {
  u=$(stat -c %u /data/data/com.oneplus.ace3v 2>/dev/null)
  case "$u" in ''|*[!0-9]*|0) u=$(stat -c %u /data/user/0/com.oneplus.ace3v 2>/dev/null) ;; esac
  echo "$u"
}
# SHA-256 cho mọi file backup RootBackup. Thiếu/mismatch sidecar thì fail-closed.
bk_sha256() {
  if command -v sha256sum >/dev/null 2>&1; then sha256sum "$1" 2>/dev/null | awk '{print $1}'
  elif command -v toybox >/dev/null 2>&1; then toybox sha256sum "$1" 2>/dev/null | awk '{print $1}'
  else return 1; fi
}
bk_write_hash() {
  _f=$1
  { [ -f "$_f" ] && [ ! -L "$_f" ]; } || return 1
  _h=$(bk_sha256 "$_f")
  case "$_h" in *[!0-9a-fA-F]*|'') return 1 ;; esac
  [ "${#_h}" = 64 ] || return 1
  rm -f "$_f.sha256.tmp"
  printf '%s  %s\n' "$_h" "${_f##*/}" > "$_f.sha256.tmp" || return 1
  chmod 600 "$_f.sha256.tmp" 2>/dev/null
  mv "$_f.sha256.tmp" "$_f.sha256" || { rm -f "$_f.sha256.tmp"; return 1; }
}
bk_verify_hash() {
  _f=$1; _side="$_f.sha256"
  { [ -f "$_f" ] && [ ! -L "$_f" ] && [ -f "$_side" ] && [ ! -L "$_side" ]; } || {
    echo "ERR: thiếu file backup hoặc SHA-256 sidecar"; return 1; }
  IFS=' ' read -r _expected _filename _extra < "$_side"
  case "$_expected" in *[!0-9a-fA-F]*|'') echo "ERR: file SHA-256 không hợp lệ"; return 1 ;; esac
  [ "${#_expected}" = 64 ] && [ "$_filename" = "${_f##*/}" ] && [ -z "$_extra" ] || {
    echo "ERR: nội dung file SHA-256 không hợp lệ"; return 1; }
  _actual=$(bk_sha256 "$_f") || { echo "ERR: thiết bị không hỗ trợ SHA-256"; return 1; }
  [ "$_actual" = "$_expected" ] || { echo "ERR: SHA-256 không khớp — file backup đã bị thay đổi/hỏng"; return 1; }
  echo "OK: SHA-256 khớp ($_actual)"
}
# bk enc-stage-in <tên-bản.tar.gz[.enc]> <staging>: chép bản backup vào
# staging của app (chown về uid app, 600) để app mã hoá/giải mã.
bk_enc_stage_in() {
  case "$1" in 20[0-9][0-9]-[0-9][0-9]-[0-9][0-9]_[0-9][0-9][0-9][0-9][0-9][0-9].tar.gz|20[0-9][0-9]-[0-9][0-9]-[0-9][0-9]_[0-9][0-9][0-9][0-9][0-9][0-9].tar.gz.enc) ;; *) echo "ERR: tên bản backup không hợp lệ"; return 1 ;; esac
  ok_stage_path "$2" || { echo "ERR: đường dẫn staging không hợp lệ"; return 1; }
  d=$(bk_dest); src="$d/$1"
  { [ -f "$src" ] && [ ! -L "$src" ]; } || { echo "ERR: không thấy bản backup $1"; return 1; }
  bk_verify_hash "$src" >/dev/null || { echo "ERR: không xác minh được SHA-256 của $1"; return 1; }
  mkdir -p "${2%/*}" || { echo "ERR: không tạo được thư mục staging"; return 1; }
  cp "$src" "$2" || { echo "ERR: không chép được bản backup vào staging"; return 1; }
  u=$(app_uid_of); case "$u" in ''|*[!0-9]*) ;; *) chown "$u:$u" "$2" 2>/dev/null ;; esac
  chmod 600 "$2" 2>/dev/null
  restorecon "$2" 2>/dev/null
  echo "OK: $1 -> staging"
}
# bk enc-stage-out <staging> <tên-bản.tar.gz[.enc]>: đặt file từ staging
# vào thư mục backup, KHÔNG ghi đè bản đã có; chép qua file tạm + mv.
bk_enc_stage_out() {
  ok_stage_path "$1" || { echo "ERR: đường dẫn staging không hợp lệ"; return 1; }
  case "$2" in 20[0-9][0-9]-[0-9][0-9]-[0-9][0-9]_[0-9][0-9][0-9][0-9][0-9][0-9].tar.gz|20[0-9][0-9]-[0-9][0-9]-[0-9][0-9]_[0-9][0-9][0-9][0-9][0-9][0-9].tar.gz.enc) ;; *) echo "ERR: tên bản backup không hợp lệ"; return 1 ;; esac
  [ -s "$1" ] || { echo "ERR: file staging rỗng/không có"; return 1; }
  case "$2" in *.enc)
    [ "$(head -c 8 "$1" 2>/dev/null)" = "OPA3VENC" ] || { echo "ERR: file staging không phải backup mã hoá"; return 1; } ;;
  esac
  d=$(bk_dest); mkdir -p "$d" || { echo "ERR: không tạo được thư mục backup"; return 1; }
  [ ! -e "$d/$2" ] || { echo "ERR: bản backup $2 đã tồn tại, không ghi đè"; return 1; }
  cp "$1" "$d/.$2.tmp" || { rm -f "$d/.$2.tmp"; echo "ERR: không chép được vào thư mục backup"; return 1; }
  [ "$(stat -c %s "$d/.$2.tmp" 2>/dev/null)" = "$(stat -c %s "$1" 2>/dev/null)" ] || { rm -f "$d/.$2.tmp"; echo "ERR: chép vào thư mục backup bị thiếu dữ liệu"; return 1; }
  _tmp="$d/.$2.tmp"
  mv "$_tmp" "$d/$2" || { rm -f "$_tmp"; echo "ERR: không đổi tên được bản backup"; return 1; }
  if ! bk_write_hash "$d/$2"; then
    rm -f "$d/$2" "$d/$2.sha256"
    echo "ERR: không tạo được SHA-256 cho bản backup"; return 1
  fi
  echo "OK: staging -> $2 (đã tạo SHA-256)"
}
# bk enc-rm-plain <tên-bản.tar.gz>: xoá bản trần CHỈ khi bản .enc cùng
# tên còn tồn tại (bản trần tạm sau giải mã, hoặc bản trần vừa mã hoá
# xong) — không bao giờ xoá bản duy nhất qua lệnh này.
bk_enc_rm_plain() {
  case "$1" in 20[0-9][0-9]-[0-9][0-9]-[0-9][0-9]_[0-9][0-9][0-9][0-9][0-9][0-9].tar.gz) ;; *) echo "ERR: tên bản backup không hợp lệ"; return 1 ;; esac
  d=$(bk_dest)
  [ -f "$d/$1.enc" ] || { echo "ERR: không có bản mã hoá $1.enc, giữ nguyên bản trần"; return 1; }
  rm -f "$d/$1" "$d/$1.sha256" && echo "OK: đã xoá bản trần $1" || { echo "ERR: không xoá được $1"; return 1; }
}
# bk rm-plain <tên-bản.tar.gz>: xoá CHỈ bản trần (mã hoá lỗi, không để
# bản trần); không đụng bản .enc cùng tên nếu có.
bk_rm_plain() {
  case "$1" in 20[0-9][0-9]-[0-9][0-9]-[0-9][0-9]_[0-9][0-9][0-9][0-9][0-9][0-9].tar.gz) ;; *) echo "ERR: tên bản backup không hợp lệ"; return 1 ;; esac
  d=$(bk_dest)
  [ -f "$d/$1" ] && [ ! -L "$d/$1" ] || { echo "ERR: không thấy bản trần $1"; return 1; }
  rm -f "$d/$1" "$d/$1.sha256" || { echo "ERR: không xoá được bản trần $1"; return 1; }
  echo "OK: đã xoá bản trần $1"
}
# Mở thư mục chứa backup bằng trình quản lý tệp (DocumentsUI/ColorOS Files)
bk_open() {
  d=$(bk_dest); mkdir -p "$d" 2>/dev/null
  case "$d" in /sdcard/*) rel=${d#/sdcard/} ;; /storage/emulated/0/*) rel=${d#/storage/emulated/0/} ;; *) echo "ERR: $d không nằm trong bộ nhớ trong"; return 1 ;; esac
  case "$rel" in *[!A-Za-z0-9._/\ -]*|*..*) echo "ERR: đường dẫn có ký tự lạ: $d"; return 1 ;; esac
  enc=$(echo "$rel" | sed 's#/#%2F#g; s# #%20#g')
  uri="content://com.android.externalstorage.documents/document/primary%3A$enc"
  for tryc in \
    "-a android.intent.action.VIEW -d $uri -t vnd.android.document/directory" \
    "-a android.intent.action.VIEW -d $uri -t resource/folder" \
    "-n com.android.documentsui/.files.FilesActivity -a android.intent.action.VIEW -d $uri" \
    "-n com.google.android.documentsui/com.android.documentsui.files.FilesActivity -a android.intent.action.VIEW -d $uri"; do
    o=$(am start --user 0 $tryc 2>&1)
    case "$o" in *Error*|*Exception*|*"unable to resolve"*|*"does not exist"*) ;; *) echo "OK: đã mở $d"; return 0 ;; esac
  done
  echo "ERR: không mở được trình quản lý tệp. Thư mục backup: $d"; return 1
}
bk_state() {
  [ -f "$AUTO_FLAG" ] && echo "bk_auto=1" || echo "bk_auto=0"
  [ -f "$CONF/fw_persist" ] && echo "fw_persist=1" || echo "fw_persist=0"
  d=$(bk_dest); echo "bk_dest=$d"; echo "bk_keep=$(bk_keep_get)"
  list=$(bk_list)
  last=$(echo "$list" | tail -n1 | sed 's#.*/##')
  cnt=0; [ -n "$list" ] && cnt=$(echo "$list" | wc -l)
  echo "bk_last=$last"; echo "bk_count=$cnt"
  [ -n "$last" ] && echo "bk_size=$(du -sh "$d/$last" 2>/dev/null | cut -f1)" || echo "bk_size="
}
do_bk() {
  case "$1" in
    run)
      [ -f "$MODDIR/backup/backup.sh" ] || { echo "ERR: thiếu backup/backup.sh"; return 1; }
      d=$(bk_dest); before=$(bk_list | tail -n1)
      # chạy ngay trong tiến trình này (foreground); xong là thoát, không để lại gì
      nice -n 19 sh "$MODDIR/backup/backup.sh" >/dev/null 2>&1
      after=$(bk_list | tail -n1)
      if [ -z "$after" ] || [ "$after" = "$before" ]; then echo "ERR: không tạo được bản backup mới (xem log)"; return 1; fi
      if awk '/=== Bat dau backup/{buf=""} {buf=buf $0 "\n"} END{printf "%s",buf}' "$d/backup.log" 2>/dev/null | grep -q 'LOI'; then
        echo "ERR: backup có lỗi, xem log"; return 1
      fi
      echo "OK: backup xong, đã nén -> ${after%/} ($(du -sh "$after" 2>/dev/null | cut -f1))" ;;
    open) bk_open ;;
    keep) if [ -n "$2" ]; then bk_keep_set "$2"; else bk_keep_get; fi ;;
    snaps) bk_list | while read -r f; do echo "${f##*/}|$(du -sh "$f" 2>/dev/null | cut -f1)"; done | sort -r ;;
    verify) # bk verify <tên-bản>
      case "$2" in
        20[0-9][0-9]-[0-9][0-9]-[0-9][0-9]_[0-9][0-9][0-9][0-9][0-9][0-9].tar.gz|20[0-9][0-9]-[0-9][0-9]-[0-9][0-9]_[0-9][0-9][0-9][0-9][0-9][0-9].tar.gz.enc) ;;
        *) echo "ERR: tên bản backup không hợp lệ"; return 1 ;;
      esac
      d=$(bk_dest); bk_verify_hash "$d/$2" ;;

    enc-stage-in) bk_enc_stage_in "$2" "$3" ;;
    enc-stage-out) bk_enc_stage_out "$2" "$3" ;;
    enc-rm-plain) bk_enc_rm_plain "$2" ;;
    rm-plain) bk_rm_plain "$2" ;;
    restore) # bk restore <tên-bản> <thành-phần: s|k|l|d>   (không còn khôi phục module KernelSU)
      case "$2" in *.enc) echo "ERR: bản backup mã hoá bằng mật khẩu — hãy khôi phục trong app và nhập mật khẩu"; return 1 ;; esac
      case "$2" in 20[0-9][0-9]-[0-9][0-9]-[0-9][0-9]_[0-9][0-9][0-9][0-9][0-9][0-9]|20[0-9][0-9]-[0-9][0-9]-[0-9][0-9]_[0-9][0-9][0-9][0-9][0-9][0-9].tar.gz) ;; *) echo "ERR: tên bản backup không hợp lệ"; return 1 ;; esac
      case "$3" in ''|*[!skld]*) echo "ERR: thành phần không hợp lệ"; return 1 ;; esac
      [ -f "$MODDIR/backup/restore.sh" ] || { echo "ERR: thiếu backup/restore.sh"; return 1; }
      d=$(bk_dest)
      case "$2" in *.tar.gz) bk_verify_hash "$d/$2" >/dev/null || { echo "ERR: từ chối khôi phục vì SHA-256 không hợp lệ"; return 1; } ;; esac
      out=$(sh "$MODDIR/backup/restore.sh" -b "$2" -c "$3" -y 2>&1); rc=$?
      echo "$out"
      if [ $rc -eq 0 ]; then echo "OK: khôi phục module root xong — hãy khởi động lại máy"; else echo "ERR: khôi phục lỗi (mã $rc)"; fi
      return $rc ;;
    log) d=$(bk_dest); tail -n 30 "$d/backup.log" 2>/dev/null || echo "(chưa có log)" ;;
    auto) case "$2" in on) bk_auto_set 1 ;; off) bk_auto_set 0 ;; *) [ -f "$AUTO_FLAG" ] && echo on || echo off ;; esac ;;
    *) echo "Lệnh backup không hợp lệ"; return 1 ;;
  esac
}

# ===================== Backup / Restore ỨNG DỤNG (APK / data / toàn bộ) =====================
# Làm đúng theo Android-DataBackup 2.0.12 (XayahSuSuSu):
#  - mỗi thành phần là một archive riêng: apk, data (CE), data_de (DE), ext_data, ext_obb, ext_media
#  - archive chứa thư mục "<gói>/..." (giải nén vào thư mục cha), bỏ .ota cache lib code_cache no_backup (và Backup_* ở bộ nhớ ngoài)
#  - lưu quyền runtime + appops
#  - khôi phục: cài APK (kể cả split) bằng session với -i com.android.vending, tar -xp vào thư mục cha,
#    chown -hR uid:gid, chcon -hR theo SELinux context GỐC của thư mục app (kèm category c123,c256…), cấp lại quyền
#  - MỌI lỗi của tar/chown/chcon/pm được ghi vào $AB_ROOT/ab.log (trước đây bị nuốt bằng 2>/dev/null)
# Không có tiến trình nền: mỗi lệnh chạy xong là thoát. WebUI gọi lần lượt từng app.
AB_ROOT=${TB_AB_ROOT:-/sdcard/Backup/AppBackup}
D_CE=${TB_D_CE:-/data/data}
D_DE=${TB_D_DE:-/data/user_de/0}
# Truy cập thẳng /data/media/0 (không qua FUSE /sdcard: Android 11+ chặn root đọc Android/data qua /sdcard)
MEDIA0=${TB_MEDIA0:-/data/media/0}
[ -d "$MEDIA0/Android" ] || MEDIA0=/sdcard
D_EXT=${TB_D_EXT:-$MEDIA0/Android/data}
D_OBB=${TB_D_OBB:-$MEDIA0/Android/obb}
D_MED=${TB_D_MED:-$MEDIA0/Android/media}
SELF_PKG=com.oneplus.ace3v
SYS=${TB_SYS:-/system/bin}
ABLOG="$AB_ROOT/ab.log"

# Công cụ hệ thống (toybox, hiểu SELinux). Gọi bằng đường dẫn đầy đủ để KHÔNG bị busybox (ASH_STANDALONE) thay thế.
sx() { _n="$1"; shift; if [ -x "$SYS/$_n" ]; then "$SYS/$_n" "$@"; else "$_n" "$@"; fi; }
ablog() {
  mkdir -p "$AB_ROOT" 2>/dev/null
  [ "$(stat -c %s "$ABLOG" 2>/dev/null || echo 0)" -gt 262144 ] 2>/dev/null && tail -n 300 "$ABLOG" > "$ABLOG.tmp" 2>/dev/null && mv "$ABLOG.tmp" "$ABLOG"
  echo "[$(date '+%F %T')] $*" >> "$ABLOG" 2>/dev/null
  return 0
}

BB=/data/adb/ksu/bin/busybox; [ -x "$BB" ] || BB=/data/adb/magisk/busybox; [ -x "$BB" ] || BB=""
tool() { # ưu tiên applet busybox của KernelSU (tar/gzip ổn định), sau đó lệnh hệ thống
  n="$1"
  if [ -n "$BB" ] && $BB --list 2>/dev/null | grep -qx "$n"; then echo "$BB $n"; return 0; fi
  if [ -x "$SYS/$n" ]; then echo "$SYS/$n"; return 0; fi
  command -v "$n" 2>/dev/null
}
TAR=$(tool tar); GZ=$(tool gzip)
if [ -n "$GZ" ]; then ZEXT=".tar.gz"; else ZEXT=".tar"; fi

okpkg() { case "$1" in ''|*[!A-Za-z0-9._]*) return 1;; esac; case "$1" in *..*|.*) return 1;; esac; return 0; }
okts()  { case "$1" in ''|*[!0-9_]*) return 1;; esac; return 0; }
size_h() { du -sk "$1" 2>/dev/null | awk '{k=$1; if(k>=1048576)printf "%.1f GB",k/1048576; else if(k>=1024)printf "%.1f MB",k/1024; else printf "%d KB",k}'; }
app_uid() {
  u=$(sx stat -c %u "$D_CE/$1" 2>/dev/null)
  case "$u" in ''|*[!0-9]*|0) u=$(dumpsys package "$1" 2>/dev/null | sed -n 's/^ *userId=\([0-9]*\).*/\1/p' | head -n1) ;; esac
  echo "$u"
}
ctx_of() { # SELinux context (kèm category) của một đường dẫn; rỗng + return 1 nếu không đọc được
  c=$(sx ls -dZ "$1" 2>/dev/null | awk 'NF>1{print $1; exit}')
  case "$c" in *:*:*:*) echo "$c"; return 0;; esac
  c=$(sx stat -c %C "$1" 2>/dev/null)
  case "$c" in *:*:*:*) echo "$c"; return 0;; esac
  return 1
}

# pack <thư-mục-cha> <tên-gói> <file-đích> [mục-cấp-1-bỏ-qua...]   (PACK_NOBK=1: bỏ Backup_*)
# -> 0 ok, 3 rỗng, 2 không có thư mục, khác = lỗi.  Archive chứa "<gói>/<mục>".
pack() {
  par="$1"; nm="$2"; out="$3"; shift 3; ex=" $* "
  [ -d "$par/$nm" ] || return 2
  rcf="$out.rc"; rm -f "$rcf"
  ( cd "$par/$nm" || exit 2
    set --
    for f in .[!.]* ..?* *; do
      [ -e "$f" ] || [ -L "$f" ] || continue
      case "$ex" in *" $f "*) continue;; esac
      [ -n "$PACK_NOBK" ] && case "$f" in Backup_*) continue;; esac
      set -- "$@" "$nm/$f"
    done
    [ $# -gt 0 ] || exit 3
    cd "$par" || exit 2
    if [ -n "$GZ" ]; then { $TAR -cpf - "$@" 2>>"$ABLOG"; echo $? > "$rcf"; } | $GZ -1 > "$out"
    else $TAR -cpf "$out" "$@" 2>>"$ABLOG"; echo $? > "$rcf"; fi
  ); r=$?
  rc=$(cat "$rcf" 2>/dev/null); rm -f "$rcf"
  [ $r -eq 3 ] && { rm -f "$out"; return 3; }
  if [ $r -eq 0 ] && [ -s "$out" ] && [ "${rc:-9}" -le 1 ] 2>/dev/null; then
    [ "$rc" = 1 ] && ablog "CẢNH BÁO: tar báo file thay đổi/không đọc được khi nén $par/$nm (xem dòng tar phía trên)"
    # Kiểm tra ngay bằng đúng luật khôi phục (check_arch): bản sao lưu
    # không khôi phục được (vd symlink tuyệt đối trong data) phải báo
    # lỗi ngay lúc sao lưu, không để tới lúc khôi phục mới phát hiện.
    if ! check_arch "$out" "$nm"; then
      ablog "LỖI pack $par/$nm: archive không qua kiểm tra khôi phục (check_arch), huỷ thành phần này"
      rm -f "$out"; return 1
    fi
    return 0
  fi
  ablog "LỖI pack $par/$nm: r=$r tar_rc=${rc:-?}"
  rm -f "$out"; return 1
}
verify_arch() { # archive còn nguyên vẹn?
  case "$1" in
    *.tar.gz) [ -n "$GZ" ] && $GZ -t "$1" >/dev/null 2>&1 && $GZ -dc "$1" 2>/dev/null | $TAR -tf - >/dev/null 2>&1 ;;
    *)        $TAR -tf "$1" >/dev/null 2>&1 ;;
  esac
}
arch_list() { # liệt kê entry archive ra stdout
  case "$1" in
    *.tar.gz) [ -n "$GZ" ] || return 4; $GZ -dc "$1" 2>>"$ABLOG" | $TAR -tf - 2>>"$ABLOG" ;;
    *)        $TAR -tf "$1" 2>>"$ABLOG" ;;
  esac
}
arch_list_v() { # liệt kê entry kèm loại file (ký tự đầu) và đích liên kết
  case "$1" in
    *.tar.gz) [ -n "$GZ" ] || return 4; $GZ -dc "$1" 2>>"$ABLOG" | $TAR -tvf - 2>>"$ABLOG" ;;
    *)        $TAR -tvf "$1" 2>>"$ABLOG" ;;
  esac
}
arch_unpacked_kb() { # tổng dung lượng file thường trong archive, KB (làm tròn lên)
  arch_list_v "$1" 2>/dev/null | awk '/^-/ { s += $3 } END { printf "%d", (s + 1023) / 1024 }'
}
# Kiểm tra archive TRƯỚC khi giải nén bằng root (như backup/restore.sh):
# mọi entry phải nằm trong "<gói>/", chặn đường dẫn tuyệt đối, thành phần
# "..", device/fifo/socket, symlink/hardlink trỏ ra ngoài thư mục gói.
# check_arch <file> <gói> -> 0 an toàn, khác = từ chối (chưa đụng dữ liệu).
check_arch() {
  _f="$1"; _pkg="$2"
  _list=$(arch_list "$_f") || { ablog "check_arch: không đọc được $_f"; return 1; }
  [ -n "$_list" ] || { ablog "check_arch: archive rỗng $_f"; return 1; }
  printf '%s\n' "$_list" | while IFS= read -r _e; do
    case "$_e" in
      "$_pkg"|"$_pkg/"|"$_pkg/"*) ;;
      *) echo "entry ngoài thư mục gói: $_e" >>"$ABLOG"; exit 1 ;;
    esac
    case "/$_e/" in
      */../*) echo "entry chứa ..: $_e" >>"$ABLOG"; exit 1 ;;
    esac
    # Tên entry chứa " -> "/" link to " làm dòng tar -tv không phân biệt
    # được tên với đích liên kết: từ chối để không bị lừa qua mặt kiểm tra.
    case "$_e" in
      *" -> "*|*" link to "*)
        echo "entry chứa dấu liên kết trong tên: $_e" >>"$ABLOG"; exit 1 ;;
    esac
    # cache/code_cache/lib/no_backup/.ota ở cấp 1 không bao giờ nằm trong
    # bản sao lưu hợp lệ (pack loại trừ, wipe_data giữ lại bản trên máy):
    # archive chứa chúng là archive độc/sai cấu trúc, khôi phục sẽ ghi
    # đè đúng phần phải giữ nguyên.
    case "$_e" in
      "$_pkg/cache"|"$_pkg/cache/"*|"$_pkg/code_cache"|"$_pkg/code_cache/"*|\
"$_pkg/lib"|"$_pkg/lib/"*|"$_pkg/no_backup"|"$_pkg/no_backup/"*|\
"$_pkg/.ota"|"$_pkg/.ota/"*)
        echo "entry cache/lib/no_backup/.ota không được phép: $_e" >>"$ABLOG"; exit 1 ;;
    esac
  done || { ablog "check_arch: archive không an toàn: $_f"; return 1; }
  _listv=$(arch_list_v "$_f") || { ablog "check_arch: không đọc được chi tiết $_f"; return 1; }
  printf '%s\n' "$_listv" | while IFS= read -r _line; do
    # Entry gốc "<gói>"/"<gói>/" phải là thư mục thật: symlink/file ở gốc
    # sẽ lái toàn bộ giải nén ra ngoài thư mục đích.
    case "$_line" in
      *" $_pkg"|*" $_pkg/")
        case "$_line" in
          d*) ;;
          *) echo "entry gốc không phải thư mục: $_line" >>"$ABLOG"; exit 1 ;;
        esac ;;
    esac
    case "$_line" in
      -*) ;;
      d*) ;;
      l*)
        case "$_line" in
          *" -> "*)
            _t=${_line#* -> }
            case "$_t" in
              ''|*" -> "*|/*|..|../*|*/..|*/../*)
                echo "symlink trỏ ra ngoài/không rõ đích: $_line" >>"$ABLOG"; exit 1 ;;
            esac ;;
          *) echo "symlink không rõ đích: $_line" >>"$ABLOG"; exit 1 ;;
        esac ;;
      h*)
        case "$_line" in
          *" link to "*) _t=${_line#* link to } ;;
          *" -> "*) _t=${_line#* -> } ;;
          *) echo "hardlink không rõ đích: $_line" >>"$ABLOG"; exit 1 ;;
        esac
        case "$_t" in
          ''|*" -> "*|*" link to "*)
            echo "hardlink không rõ đích: $_line" >>"$ABLOG"; exit 1 ;;
          "$_pkg"|"$_pkg/"*) ;;
          *) echo "hardlink trỏ ra ngoài: $_line" >>"$ABLOG"; exit 1 ;;
        esac
        case "/$_t/" in
          */../*) echo "hardlink chứa ..: $_line" >>"$ABLOG"; exit 1 ;;
        esac ;;
      *)
        # c/b/p/s (device/fifo/socket) và mọi loại lạ khác đều từ chối.
        echo "entry device/fifo/socket/loại lạ: $_line" >>"$ABLOG"; exit 1 ;;
    esac
  done || { ablog "check_arch: archive chứa liên kết/loại file không an toàn: $_f"; return 1; }
  return 0
}
unpack() { # unpack <file nguồn> <thư mục cha đích>   (root: tar giữ owner/mode/symlink)
  f="$1"; d="$2"; [ -s "$f" ] || return 2; mkdir -p "$d" || return 2
  case "$f" in
    *.tar.gz) [ -n "$GZ" ] || return 4; $GZ -dc "$f" 2>>"$ABLOG" | $TAR -xpf - -C "$d" 2>>"$ABLOG" ;;
    *)        $TAR -xpf "$f" -C "$d" 2>>"$ABLOG" ;;
  esac
}
KEEP_TOP=" cache code_cache lib no_backup .ota "
wipe_data() { # xoá nội dung cũ (trừ cache/lib/no_backup/.ota) TRƯỚC khi giải nén, tránh trộn db/-wal cũ với db mới
  d="$1"; [ -d "$d" ] || return 0
  ( cd "$d" || exit 1; bad=0
    for f in .[!.]* ..?* *; do
      [ -e "$f" ] || [ -L "$f" ] || continue
      case "$KEEP_TOP" in *" $f "*) continue;; esac
      rm -rf -- "$f" || bad=1
    done
    exit $bad )
}
wipe_piece() { # wipe_piece <ce|de|ext|obb|media> <thư mục gói>: xoá nội dung sẽ bị khôi phục thay thế
  # ext/obb/media giữ thêm Backup_* (pack loại trừ nên khôi phục/rollback
  # không được xoá bản sao lưu người dùng để trong Android/data/<gói>).
  case "$1" in ce|de) wipe_data "$2"; return $?;; esac
  d="$2"; [ -d "$d" ] || return 0
  ( cd "$d" || exit 1; bad=0
    for f in .[!.]* ..?* *; do
      [ -e "$f" ] || [ -L "$f" ] || continue
      case "$KEEP_TOP" in *" $f "*) continue;; esac
      case "$f" in Backup_*) continue;; esac
      rm -rf -- "$f" || bad=1
    done
    exit $bad )
}
find_arch() { for c in "$1/$2.tar.gz" "$1/$2.tar"; do [ -s "$c" ] && { echo "$c"; return 0; }; done; return 1; }
fix_owner() { # fix_owner <thư mục app> <uid> <gid> <ctx|""> <bỏ-qua-cache 1|0>  -> 0 nếu chown+chcon đều thành công
  t="$1"; u="$2"; g="$3"; x="$4"; sk="$5"
  [ -d "$t" ] && [ ! -L "$t" ] || { ablog "fix_owner: $t không phải thư mục thật"; return 1; }
  # Sửa cả chính thư mục gốc (không chỉ nội dung): archive có thể mang
  # owner/context gốc sai, app không vào được thư mục của chính nó.
  sx chown "$u:$g" "$t" 2>>"$ABLOG" || return 1
  if [ -n "$x" ]; then sx chcon "$x" "$t" 2>>"$ABLOG" || return 1
  else sx restorecon "$t" 2>>"$ABLOG" || return 1; fi
  ( cd "$t" || exit 1; bad=0
    for f in .[!.]* ..?* *; do
      [ -e "$f" ] || [ -L "$f" ] || continue
      [ "$sk" = 1 ] && case "$KEEP_TOP" in *" $f "*) continue;; esac
      sx chown -hR "$u:$g" "$f" 2>>"$ABLOG" || bad=1
      if [ -n "$x" ]; then sx chcon -hR "$x" "$f" 2>>"$ABLOG" || bad=1
      else sx restorecon -RF "$f" 2>>"$ABLOG" || bad=1; fi
    done
    exit $bad )
}
perms_of() { # quyền runtime đang được cấp cho user 0
  dumpsys package "$1" 2>/dev/null | awk '
    /runtime permissions:/ { f=1; next }
    f && /^ +[A-Za-z0-9_.]+: granted=/ { if ($0 ~ /granted=true/) { sub(/:.*/, "", $1); print $1 } ; next }
    f { exit }'
}
perms_denied_of() { # quyền runtime người dùng đã chủ động từ chối (USER_SET/USER_FIXED)
  dumpsys package "$1" 2>/dev/null | awk '
    /runtime permissions:/ { f=1; next }
    f && /^ +[A-Za-z0-9_.]+: granted=/ { if ($0 ~ /granted=false/ && $0 ~ /USER_SET|USER_FIXED/) { sub(/:.*/, "", $1); print $1 } ; next }
    f { exit }'
}
ops_of() { # appops (quyền đặc biệt: hiển thị trên app khác, quản lý mọi tệp, pin nền…): "TÊN_OP chế_độ"
  cmd appops get --user 0 "$1" 2>/dev/null | awk -F': ' '/^[A-Z][A-Z0-9_]+: / { m=$2; sub(/[; ].*/, "", m); if (m=="allow"||m=="ignore"||m=="deny"||m=="foreground") print $1, m }'
}
special_of() { # quyền đặc biệt khác: "idle" (bỏ tối ưu pin), "a11y <thành-phần>" (trợ năng), "nl <thành-phần>" (đọc thông báo)
  p="$1"
  dumpsys deviceidle whitelist 2>/dev/null | awk -F, -v p="$p" '$1=="user" && $2==p {print "idle"; exit}'
  settings get secure enabled_accessibility_services 2>/dev/null | tr ':' '\n' | awk -v q="$p/" 'index($0,q)==1 {print "a11y " $0}'
  settings get secure enabled_notification_listeners 2>/dev/null | tr ':' '\n' | awk -v q="$p/" 'index($0,q)==1 {print "nl " $0}'
}
save_perms() { # save_perms <gói> <thư-mục-bản-sao-lưu>: ghi perms.txt, perms_denied.txt, ops.txt, special.txt (file rỗng thì xoá)
  p="$1"; d="$2"
  perms_of "$p"        > "$d/perms.txt"        2>/dev/null; [ -s "$d/perms.txt" ]        || rm -f "$d/perms.txt"
  perms_denied_of "$p" > "$d/perms_denied.txt" 2>/dev/null; [ -s "$d/perms_denied.txt" ] || rm -f "$d/perms_denied.txt"
  ops_of "$p"          > "$d/ops.txt"          2>/dev/null; [ -s "$d/ops.txt" ]          || rm -f "$d/ops.txt"
  special_of "$p"      > "$d/special.txt"      2>/dev/null; [ -s "$d/special.txt" ]      || rm -f "$d/special.txt"
  _np=0; [ -f "$d/perms.txt" ] && _np=$(wc -l < "$d/perms.txt")
  _nd=0; [ -f "$d/perms_denied.txt" ] && _nd=$(wc -l < "$d/perms_denied.txt")
  _no=0; [ -f "$d/ops.txt" ] && _no=$(wc -l < "$d/ops.txt")
  _ns=0; [ -f "$d/special.txt" ] && _ns=$(wc -l < "$d/special.txt")
  ablog "quyền $p: cấp=$_np từ-chối=$_nd appops=$_no đặc-biệt=$_ns"
}
has_perm_files() { for _f in perms.txt perms_denied.txt ops.txt special.txt; do [ -s "$1/$_f" ] && return 0; done; return 1; }
restore_perms() { # restore_perms <gói> <thư-mục-bản-sao-lưu>  -> đặt RP_MSG (vd "quyền:12/12 appops:5")
  p="$1"; d="$2"; np=0; nt=0; nd=0; no=0; nn=0; RP_MSG=""
  if [ -s "$d/perms.txt" ]; then
    while read -r perm; do
      [ -n "$perm" ] || continue; nt=$((nt+1))
      if pm grant --user 0 "$p" "$perm" </dev/null >/dev/null 2>&1; then np=$((np+1)); else ablog "không cấp được $perm cho $p (app không khai báo/quyền không còn)"; fi
    done < "$d/perms.txt"
    RP_MSG="$RP_MSG quyền:$np/$nt"
  fi
  if [ -s "$d/perms_denied.txt" ]; then
    while read -r perm; do
      [ -n "$perm" ] || continue
      pm revoke --user 0 "$p" "$perm" </dev/null >/dev/null 2>&1 && nd=$((nd+1))
    done < "$d/perms_denied.txt"
    RP_MSG="$RP_MSG từ-chối:$nd"
  fi
  if [ -s "$d/ops.txt" ]; then
    while read -r op md; do
      [ -n "$op" ] && [ -n "$md" ] || continue
      cmd appops set --user 0 "$p" "$op" "$md" </dev/null >/dev/null 2>&1 && no=$((no+1))
    done < "$d/ops.txt"
    RP_MSG="$RP_MSG appops:$no"
  fi
  if [ -s "$d/special.txt" ]; then
    while read -r kind comp; do
      case "$kind" in
        idle) cmd deviceidle whitelist "+$p" </dev/null >/dev/null 2>&1 && nn=$((nn+1)) ;;
        a11y) [ -n "$comp" ] || continue
          cur=$(settings get secure enabled_accessibility_services 2>/dev/null); case "$cur" in null|"") cur="";; esac
          case ":$cur:" in *":$comp:"*) ;; *) settings put secure enabled_accessibility_services "${cur:+$cur:}$comp" </dev/null >/dev/null 2>&1;; esac
          settings put secure accessibility_enabled 1 </dev/null >/dev/null 2>&1; nn=$((nn+1)) ;;
        nl)   [ -n "$comp" ] || continue
          cmd notification allow_listener "$comp" </dev/null >/dev/null 2>&1 && nn=$((nn+1)) ;;
      esac
    done < "$d/special.txt"
    RP_MSG="$RP_MSG đặc-biệt:$nn"
  fi
  ablog "khôi phục quyền $p:$RP_MSG"
}
vinfo() { # vinfo <pkg> -> "versionName|versionCode"
  dp=$(dumpsys package "$1" 2>/dev/null)
  vn=$(echo "$dp" | sed -n 's/^ *versionName=//p' | head -n1)
  vc=$(echo "$dp" | sed -n 's/^ *versionCode=\([0-9]*\).*/\1/p' | head -n1)
  echo "$vn|$vc"
}

ab_list() { # ab list [all]
  flag="-3"; [ "$1" = all ] && flag=""
  pm list packages $flag 2>/dev/null | sed 's/^package://' | sort | while read -r p; do
    [ -n "$p" ] && okpkg "$p" && echo "$p"
  done
}

ab_do() { # ab do <pkg> <apk|data|full> <ext:0|1>
  p="$1"; mode="$2"; ext="$3"
  okpkg "$p" || { echo "ERR: tên gói không hợp lệ"; return 1; }
  parse_parts "$mode" || { echo "ERR: chế độ không hợp lệ"; return 1; }
  mode=$PARTS
  case "$ext" in 0|1) ;; *) ext=1;; esac
  [ -n "$TAR" ] || { echo "ERR: không có lệnh tar"; return 1; }
  pm path "$p" >/dev/null 2>&1 || { echo "ERR: $p chưa được cài"; return 1; }
  ts=$(date +%Y%m%d_%H%M%S); dir="$AB_ROOT/$p/$ts"
  mkdir -p "$dir" || { echo "ERR: không tạo được $dir (kiểm tra bộ nhớ trong đã mở khoá/còn chỗ)"; return 1; }
  ablog "=== BACKUP $p mode=$mode ext=$ext -> $dir"
  want_apk=0; want_data=0
  want_apk=$W_APK; want_data=$W_DATA; want_perm=$W_PERM
  has_perm=0; has_apk=0; has_ce=0; has_de=0; has_ext=0; has_obb=0; has_med=0; fail=""; skipped=""

  if [ $want_apk = 1 ]; then
    mkdir -p "$dir/apk"; n=0
    for a in $(pm path "$p" 2>/dev/null | sed 's/^package://'); do
      if [ -f "$a" ] && cp "$a" "$dir/apk/" 2>>"$ABLOG"; then n=$((n+1)); else ablog "LỖI chép APK $a"; fail="$fail apk-thiếu:${a##*/}"; fi
    done
    if [ $n -gt 0 ]; then has_apk=1; else fail="$fail apk"; fi
  fi

  if [ $want_data = 1 ]; then
    [ "$p" = "$SELF_PKG" ] || am force-stop "$p" 2>/dev/null
    PACK_NOBK=""
    pack "$D_CE" "$p" "$dir/data$ZEXT" cache code_cache lib no_backup .ota; r=$?
    case $r in 0) has_ce=1;; 3) skipped="$skipped data";; 2) skipped="$skipped data(không-có-thư-mục)";; *) fail="$fail data";; esac
    pack "$D_DE" "$p" "$dir/data_de$ZEXT" cache code_cache lib no_backup .ota; r=$?
    case $r in 0) has_de=1;; 3) skipped="$skipped data_de";; 2) ;; *) fail="$fail data_de";; esac
    if [ "$ext" = 1 ]; then
      PACK_NOBK=1
      pack "$D_EXT" "$p" "$dir/ext_data$ZEXT" cache code_cache lib no_backup .ota; r=$?
      case $r in 0) has_ext=1;; 3|2) ;; *) fail="$fail ext_data";; esac
      pack "$D_MED" "$p" "$dir/ext_media$ZEXT" cache code_cache lib no_backup .ota; r=$?
      case $r in 0) has_med=1;; 3|2) ;; *) fail="$fail ext_media";; esac
      if [ $want_apk = 1 ]; then  # APK + Data thì gồm cả obb
        pack "$D_OBB" "$p" "$dir/ext_obb$ZEXT" cache code_cache lib no_backup .ota; r=$?
        case $r in 0) has_obb=1;; 3|2) ;; *) fail="$fail ext_obb";; esac
      fi
      PACK_NOBK=""
    fi
    # pack() đã chạy check_arch ngay sau khi nén từng archive; kiểm tra
    # lại lần cuối trước khi ghi meta để bản không khôi phục được không
    # bao giờ được báo sao lưu thành công.
    for f in "$dir"/*$ZEXT; do
      [ -f "$f" ] || continue
      check_arch "$f" "$p" || { ablog "LỖI archive không khôi phục được: $f"; fail="$fail không-khôi-phục-được:${f##*/}"; rm -f "$f"; }
    done
    [ -s "$dir/data$ZEXT" ] || has_ce=0; [ -s "$dir/data_de$ZEXT" ] || has_de=0
    [ -s "$dir/ext_data$ZEXT" ] || has_ext=0; [ -s "$dir/ext_media$ZEXT" ] || has_med=0; [ -s "$dir/ext_obb$ZEXT" ] || has_obb=0
  fi
  # quyền (runtime + từ chối + appops + đặc biệt): chỉ lưu khi người dùng chọn mục Quyền
  if [ $want_perm = 1 ]; then save_perms "$p" "$dir"; has_perm_files "$dir" && has_perm=1; fi

  [ "$mode" = perm ] && [ $has_perm = 0 ] && fail="$fail không-có-quyền-nào"
  if [ $has_perm = 0 ] && [ $has_apk = 0 ] && [ $has_ce = 0 ] && [ $has_de = 0 ] && [ $has_ext = 0 ] && [ $has_obb = 0 ] && [ $has_med = 0 ]; then
    rm -rf "$dir"; rmdir "$AB_ROOT/$p" 2>/dev/null
    echo "ERR: không sao lưu được${fail:+ ($fail)}${skipped:+ — không có dữ liệu:$skipped} · chi tiết: $ABLOG"; return 1
  fi
  parts=""; for x in apk:$has_apk perm:$has_perm data:$has_ce data_de:$has_de ext_data:$has_ext ext_media:$has_med ext_obb:$has_obb; do [ "${x#*:}" = 1 ] && parts="$parts ${x%%:*}"; done
  ablog "ns=$(readlink /proc/self/ns/mnt 2>/dev/null) media0=$MEDIA0 phần:$parts"
  for f in "$dir"/*$ZEXT; do [ -f "$f" ] && ablog "  ${f##*/} = $(size_h "$f")"; done
  vi=$(vinfo "$p")
  # Snapshot một phần KHÔNG ghi meta.txt như bản thường: ghi
  # meta.partial.txt để không hiện trong danh sách khôi phục và không
  # khôi phục nhầm tưởng là bản đủ; thư mục giữ lại để xem log/xoá tay.
  if [ -n "$fail" ]; then _meta="$dir/meta.partial.txt"; else _meta="$dir/meta.txt"; fi
  { echo "pkg=$p"; echo "mode=$mode"; echo "ts=$ts"
    echo "version_name=${vi%%|*}"; echo "version_code=${vi##*|}"; echo "uid=$(app_uid "$p")"
    echo "apk=$has_apk"; echo "ce=$has_ce"; echo "de=$has_de"; echo "ext=$has_ext"; echo "obb=$has_obb"; echo "media=$has_med"; echo "perm=$has_perm"
    echo "ctx_ce=$(ctx_of "$D_CE/$p")"; echo "ctx_de=$(ctx_of "$D_DE/$p")"
    [ -n "$fail" ] && echo "partial_fail=$fail"
  } > "$_meta"   # meta ghi CUỐI CÙNG: bản chưa xong sẽ không hiện trong danh sách khôi phục
  if [ -n "$fail" ]; then ablog "backup một phần $p:$fail"; echo "ERR: $p -> $ts chỉ sao lưu một phần ($(size_h "$dir")), lỗi:$fail — bản một phần không hiện trong danh sách khôi phục · chi tiết: $ABLOG"; return 1; fi
  ablog "OK backup $p -> $ts"
  echo "OK: $p -> $ts ($(size_h "$dir")) [${parts# }]"
}

parse_parts() { # "full" hoặc data+apk+perm -> W_APK W_DATA W_PERM, PARTS (tên chuẩn)
  W_APK=0; W_DATA=0; W_PERM=0
  for _x in $(echo "$1" | tr '+' ' '); do
    case "$_x" in apk) W_APK=1;; data) W_DATA=1;; perm) W_PERM=1;; full) W_APK=1; W_DATA=1; W_PERM=1;; *) return 1;; esac
  done
  PARTS=""
  [ $W_DATA = 1 ] && PARTS=data
  [ $W_APK = 1 ] && PARTS="${PARTS:+$PARTS+}apk"
  [ $W_PERM = 1 ] && PARTS="${PARTS:+$PARTS+}perm"
  [ $((W_APK + W_DATA + W_PERM)) = 3 ] && PARTS=full
  [ -n "$PARTS" ]
}
sum_kb() { # tổng KB của các đường dẫn tồn tại
  [ $# -gt 0 ] || { echo 0; return; }
  du -sk "$@" 2>/dev/null | awk '{s+=$1} END{print s+0}'
}
dir_kb() { # dir_kb <thư mục> <tên bỏ qua...> : KB nội dung cấp 1, trừ các mục bỏ qua
  _d=$1; shift; _ex=" $* "
  [ -d "$_d" ] || { echo 0; return; }
  ( cd "$_d" || exit 0; set --
    for f in .[!.]* ..?* *; do
      [ -e "$f" ] || continue
      case "$_ex" in *" $f "*) continue;; esac
      case "$f" in Backup_*) [ -n "$PACK_NOBK" ] && continue;; esac
      set -- "$@" "./$f"
    done
    sum_kb "$@" )
}
ab_size() { # ab size <pkg...> -> pkg|apk|data|ext|obb (KB, chưa nén; chỉ đọc)
  for p in "$@"; do
    okpkg "$p" || continue
    set_apk=$(pm path "$p" </dev/null 2>/dev/null | sed 's/^package://' | { s=0; while read -r a; do k=$(sum_kb "$a"); s=$((s+k)); done; echo $s; })
    ce=$(dir_kb "$D_CE/$p" cache code_cache lib no_backup .ota)
    de=$(dir_kb "$D_DE/$p" cache code_cache lib no_backup .ota)
    ex=$(PACK_NOBK=1; dir_kb "$D_EXT/$p" cache); me=$(PACK_NOBK=1; dir_kb "$D_MED/$p"); ob=$(PACK_NOBK=1; dir_kb "$D_OBB/$p")
    echo "$p|$set_apk|$((ce+de))|$((ex+me))|$ob"
  done
}
snap_sizes() { # snap_sizes <thư mục bản sao lưu> -> "apk|data|perm" (KB; 0 = không có)
  a=0; ls "$1"/apk/*.apk >/dev/null 2>&1 && a=$(sum_kb "$1"/apk/*.apk)
  d=0; for base in data data_de ext_data ext_media ext_obb; do f=$(find_arch "$1" "$base") && d=$((d + $(sum_kb "$f"))); done
  q=0; if has_perm_files "$1"; then q=$(cat "$1/perms.txt" "$1/perms_denied.txt" "$1/ops.txt" "$1/special.txt" 2>/dev/null | wc -c); q=$(( (q + 1023) / 1024 )); fi
  echo "$a|$d|$q"
}
ab_snaps() { # ab snaps [pkg] -> pkg|ts|mode|size|version_name|apk_kb|data_kb|perm_kb|enc(0|1) ; mới nhất trước
  if [ -n "$1" ]; then okpkg "$1" || return 1; set -- "$AB_ROOT/$1"; else set -- "$AB_ROOT"/*; fi
  for pd in "$@"; do
    [ -d "$pd" ] || continue
    for sd in "$pd"/*; do
      [ -f "$sd/meta.txt" ] || continue
      p=${pd##*/}; ts=${sd##*/}
      md=$(sed -n 's/^mode=//p' "$sd/meta.txt" | head -n1)
      vn=$(sed -n 's/^version_name=//p' "$sd/meta.txt" | head -n1)
      echo "$p|$ts|$md|$(size_h "$sd")|$vn|$(snap_sizes "$sd")|0"
    done
    # Bản mã hoá mật khẩu: <ts>.enc + <ts>.meta (mode/phiên bản/dung
    # lượng từng phần để liệt kê, không chứa dữ liệu app). Thư mục trần
    # cùng ts đang tồn tại (đang khôi phục dở) thì bỏ qua dòng enc để
    # không hiện trùng.
    for ef in "$pd"/*.enc; do
      [ -f "$ef" ] || continue
      p=${pd##*/}; ts=${ef##*/}; ts=${ts%.enc}
      okts "$ts" || continue
      [ -d "$pd/$ts" ] && continue
      mf="$pd/$ts.meta"; md=""; vn=""; sz="1|1|1"
      if [ -f "$mf" ]; then
        md=$(sed -n 's/^mode=//p' "$mf" | head -n1)
        vn=$(sed -n 's/^version_name=//p' "$mf" | head -n1)
        a=$(sed -n 's/^apk_kb=//p' "$mf" | head -n1); case "$a" in ''|*[!0-9]*) a=0;; esac
        d2=$(sed -n 's/^data_kb=//p' "$mf" | head -n1); case "$d2" in ''|*[!0-9]*) d2=0;; esac
        q=$(sed -n 's/^perm_kb=//p' "$mf" | head -n1); case "$q" in ''|*[!0-9]*) q=0;; esac
        sz="$a|$d2|$q"
      fi
      echo "$p|$ts|$md|$(size_h "$ef")|$vn|$sz|1"
    done
  done | sort -t'|' -k2,2r
}

# --- cài APK (kể cả split) bằng session, giống DataBackup: pm install-create -i com.android.vending --user 0 -t ---
install_apks() { # install_apks <thư mục chứa *.apk>  -> 0 ok; in lý do khi lỗi
  src="$1"; tmp=/data/local/tmp/qt_rs_$$; rm -rf "$tmp"; mkdir -p "$tmp" || return 1
  cp "$src"/*.apk "$tmp"/ 2>/dev/null || { rm -rf "$tmp"; echo "không chép được APK"; return 1; }
  chmod 644 "$tmp"/*.apk
  sdk=$(getprop ro.build.version.sdk); case "$sdk" in ''|*[!0-9]*) sdk=0;; esac
  extra=""; [ "$sdk" -ge 34 ] && extra="--bypass-low-target-sdk-block"
  last=""
  # thử lần lượt: đầy đủ cờ như DataBackup (+ cho hạ phiên bản) -> bỏ -d -> bỏ -i
  for flags in "-r -t -d -i com.android.vending $extra" "-r -t -i com.android.vending $extra" "-r -t $extra" "-r -t"; do
    sess=$(pm install-create $flags --user 0 2>&1)
    sid=$(echo "$sess" | sed -n 's/.*\[\([0-9][0-9]*\)\].*/\1/p' | head -n1)
    if [ -z "$sid" ]; then last="$sess"; ablog "install-create ($flags): $sess"; continue; fi
    okw=1
    for f in "$tmp"/*.apk; do
      sz=$(stat -c %s "$f" 2>/dev/null || sx stat -c %s "$f")
      o=$(pm install-write -S "$sz" "$sid" "${f##*/}" "$f" 2>&1)
      case "$o" in *Success*) ;; *) okw=0; last="$o"; ablog "install-write ${f##*/}: $o"; break;; esac
    done
    if [ $okw = 0 ]; then pm install-abandon "$sid" >/dev/null 2>&1; continue; fi
    o=$(pm install-commit "$sid" 2>&1)
    case "$o" in *Success*) rm -rf "$tmp"; ablog "cài APK OK ($flags)"; return 0;; esac
    last="$o"; ablog "install-commit ($flags): $o"
    # lỗi do chính APK (chữ ký/phiên bản/ABI…) thì thử cờ khác cũng vô ích
    case "$o" in *INSTALL_FAILED_UPDATE_INCOMPATIBLE*|*INSTALL_FAILED_NO_MATCHING_ABIS*|*INSTALL_FAILED_MISSING_SPLIT*|*INSTALL_PARSE_FAILED*) break;; esac
  done
  rm -rf "$tmp"; echo "$last" | tr '\n' ' '; return 1
}

# restore_piece <archive> <đích: <thư-mục-cha>/<gói>> <ce|de|ext|obb|media> <uid>
restore_piece() {
  f="$1"; tgt="$2"; kind="$3"; uid="$4"; par=${tgt%/*}; skc=0; ctx=""; sel=""
  # Kiểm entry trước mọi wipe/giải nén: archive độc hại bị từ chối khi
  # dữ liệu hiện tại còn nguyên.
  check_arch "$f" "${tgt##*/}" || { ablog "LỖI $kind: archive không an toàn, từ chối khôi phục: $f"; return 7; }
  case "$kind" in
    ce|de)
      [ -d "$tgt" ] || { ablog "LỖI $kind: không có $tgt (app chưa cài?)"; return 5; }
      # Không wipe trước khi chắc chắn giải nén được: kiểm tra lại archive
      # và đủ dung lượng trống (không tính khoảng trống sẽ giải phóng khi
      # wipe — nếu giải nén lỗi giữa chừng thì không còn gì để quay lại).
      verify_arch "$f" || { ablog "LỖI $kind: archive hỏng, từ chối wipe: $f"; return 7; }
      need_kb=$(arch_unpacked_kb "$f"); case "$need_kb" in ''|*[!0-9]*) need_kb=0;; esac
      free_kb=$(df -k "$par" 2>/dev/null | awk 'NR==2 {print $4}'); case "$free_kb" in ''|*[!0-9]*) free_kb=0;; esac
      [ "$free_kb" -ge $((need_kb + 1024)) ] || { ablog "LỖI $kind: thiếu dung lượng trống (cần ${need_kb}KB + dự phòng 1024KB, còn ${free_kb}KB), giữ nguyên dữ liệu: $f"; return 8; }
      grp="$uid"; skc=1
      ctx=$(ctx_of "$tgt") || { ctx=""; sel=" (không đọc được SELinux context, dùng restorecon)"; ablog "CẢNH BÁO: không đọc được SELinux context của $tgt"; }
      wipe_piece "$kind" "$tgt" || { ablog "LỖI $kind: không xoá được dữ liệu cũ ở $tgt"; return 1; } ;;
    ext|obb|media)
      case "$kind" in ext) gdef=1078;; obb) gdef=1079;; media) gdef=1023;; esac
      if [ -e "$tgt" ] || [ -L "$tgt" ]; then
        [ -d "$tgt" ] && [ ! -L "$tgt" ] || { ablog "LỖI $kind: $tgt không phải thư mục thật"; return 5; }
        ctx=$(ctx_of "$tgt"); grp=$(sx stat -c %g "$tgt" 2>/dev/null)
      else mkdir -p "$par" 2>/dev/null; ctx=$(ctx_of "$par"); grp=$(sx stat -c %g "$par" 2>/dev/null); fi
      case "$grp" in ''|*[!0-9]*|0) grp=$gdef;; esac
      # Thay thế toàn bộ như ce/de (trước đây giải nén chồng lên dữ liệu
      # cũ, file đã xoá trong bản sao lưu vẫn sống lại); giữ Backup_*.
      wipe_piece "$kind" "$tgt" || { ablog "LỖI $kind: không xoá được dữ liệu cũ ở $tgt"; return 1; } ;;
  esac
  unpack "$f" "$par" || { ablog "LỖI giải nén $f -> $par"; return 1; }
  [ -d "$tgt" ] || { ablog "LỖI: sau khi giải nén không thấy $tgt (archive sai cấu trúc?)"; return 1; }
  case "$kind" in ext|obb|media)
    sx chown "$uid:$grp" "$tgt" 2>>"$ABLOG" || { ablog "LỖI chown thư mục gốc $tgt"; return 6; }
    chmod 2770 "$tgt" 2>>"$ABLOG" || { ablog "LỖI chmod thư mục gốc $tgt"; return 6; }
    if [ -n "$ctx" ]; then sx chcon "$ctx" "$tgt" 2>>"$ABLOG" || { ablog "LỖI chcon thư mục gốc $tgt"; return 6; }; fi ;;
  esac
  fix_owner "$tgt" "$uid" "$grp" "$ctx" "$skc" || { ablog "LỖI chown/chcon $tgt"; return 6; }
  [ -n "$sel" ] && echo "$sel" > "$AB_ROOT/.sel_note" 2>/dev/null
  return 0
}

# --- Rollback giao dịch cho khôi phục dữ liệu app (v1.8.7 bổ sung) ---
# Trước khi đụng vào dữ liệu/APK, chụp trạng thái hiện tại của đúng các
# thành phần sắp khôi phục (archive nén trong $AB_ROOT/.rollback-<gói>-<pid>,
# không hiện trong danh sách sao lưu) + APK đang cài + quyền. Bất kỳ bước
# nào lỗi giữa chừng (cài APK, giải nén, chown/chcon từng thành phần) đều
# quay lại trạng thái cũ: thành phần đã thay được trả lại, thành phần
# trước đây không có bị xoá, APK cũ được cài lại (app trước đây chưa cài
# thì gỡ bản vừa cài). Chụp trạng thái lỗi thì huỷ khôi phục trước khi
# đụng dữ liệu. Rollback cũng lỗi thì GIỮ thư mục chụp và báo đường dẫn.
RB_DIR=""; RB_SPECS=""; RB_APK="none"; RB_APK_INSTALLED=0; RB_PERMS=0
rb_snapshot() { # rb_snapshot <gói> <sẽ-cài-apk 0|1> <spec base:cha:kind...>
  _p="$1"; _will="$2"; shift 2
  RB_DIR="$AB_ROOT/.rollback-$_p-$$"; RB_SPECS=""; RB_APK="none"; RB_APK_INSTALLED=0; RB_PERMS=0
  rm -rf "$RB_DIR"; mkdir -p "$RB_DIR/data" || return 1
  if [ "$_will" = 1 ]; then
    if pm path "$_p" >/dev/null 2>&1; then
      mkdir -p "$RB_DIR/apk" || return 1; _n=0
      for _a in $(pm path "$_p" 2>/dev/null | sed 's/^package://'); do
        cp "$_a" "$RB_DIR/apk/" 2>>"$ABLOG" || { ablog "rollback: không chép được APK cũ $_a"; return 1; }
        _n=$((_n+1))
      done
      [ $_n -gt 0 ] || { ablog "rollback: không thấy APK cũ của $_p"; return 1; }
      RB_APK="present"
    else
      RB_APK="absent"
    fi
  fi
  for _spec in "$@"; do
    _base=${_spec%%:*}; _rest=${_spec#*:}; _pdir=${_rest%:*}; _kind=${_rest##*:}; _tgt="$_pdir/$_p"
    if [ ! -e "$_tgt" ] && [ ! -L "$_tgt" ]; then
      _state="absent"
    elif [ ! -d "$_tgt" ] || [ -L "$_tgt" ]; then
      ablog "rollback: $_tgt không phải thư mục thật, huỷ khôi phục"
      return 1
    else
      case "$_kind" in ext|obb|media) PACK_NOBK=1 ;; *) PACK_NOBK="" ;; esac
      pack "$_pdir" "$_p" "$RB_DIR/data/$_base$ZEXT" cache code_cache lib no_backup .ota; _r=$?
      PACK_NOBK=""
      case $_r in
        0) _state="arch" ;;
        3) _state="empty" ;;
        *) ablog "rollback: không chụp được trạng thái cũ $_kind của $_p (mã $_r)"; return 1 ;;
      esac
    fi
    echo "$_state" > "$RB_DIR/data/$_base.state" || return 1
    RB_SPECS="$RB_SPECS $_spec"
  done
  if pm path "$_p" >/dev/null 2>&1; then
    save_perms "$_p" "$RB_DIR"; RB_PERMS=1
  fi
  ablog "rollback: đã chụp trạng thái cũ của $_p (apk=$RB_APK phần:$RB_SPECS) -> $RB_DIR"
  return 0
}
rb_rollback() { # rb_rollback <gói> -> 0 đã quay lại trạng thái cũ, thư mục chụp đã xoá
  _p="$1"; _bad=""
  ablog "rollback: quay lại trạng thái cũ của $_p từ $RB_DIR"
  am force-stop "$_p" 2>/dev/null
  _uid=$(app_uid "$_p"); case "$_uid" in ''|*[!0-9]*) _uid=0 ;; esac
  _rev=""; for _spec in $RB_SPECS; do _rev="$_spec $_rev"; done
  for _spec in $_rev; do
    _base=${_spec%%:*}; _rest=${_spec#*:}; _pdir=${_rest%:*}; _kind=${_rest##*:}; _tgt="$_pdir/$_p"
    _state=$(cat "$RB_DIR/data/$_base.state" 2>/dev/null)
    case "$_state" in
      absent)
        rm -rf "$_tgt" 2>>"$ABLOG"
        [ ! -e "$_tgt" ] || _bad="$_bad $_kind" ;;
      empty)
        if [ -d "$_tgt" ]; then
          wipe_piece "$_kind" "$_tgt" || _bad="$_bad $_kind"
          case "$_kind" in
            ce|de) _grp="$_uid"; _skc=1 ;;
            ext) _grp=1078; _skc=0 ;; obb) _grp=1079; _skc=0 ;; media) _grp=1023; _skc=0 ;;
          esac
          _ctx=$(ctx_of "$_tgt") || _ctx=""
          fix_owner "$_tgt" "$_uid" "$_grp" "$_ctx" "$_skc" || _bad="$_bad $_kind-owner"
        fi ;;
      arch)
        _f=$(find_arch "$RB_DIR/data" "$_base") || _f=""
        if [ -n "$_f" ] && restore_piece "$_f" "$_tgt" "$_kind" "$_uid"; then
          :
        else
          _bad="$_bad $_kind"
        fi ;;
      *) _bad="$_bad $_kind-không-rõ-trạng-thái" ;;
    esac
  done
  # Quyền cũ áp lại (cài APK/khôi phục dở có thể đã đổi quyền).
  if [ "$RB_PERMS" = 1 ] && pm path "$_p" >/dev/null 2>&1; then
    restore_perms "$_p" "$RB_DIR"
  fi
  if [ "$RB_APK_INSTALLED" = 1 ]; then
    case "$RB_APK" in
      present)
        install_apks "$RB_DIR/apk" >/dev/null 2>>"$ABLOG" || _bad="$_bad apk" ;;
      absent)
        pm uninstall --user 0 "$_p" >/dev/null 2>&1 || _bad="$_bad apk-gỡ" ;;
    esac
  fi
  if [ -z "$_bad" ]; then
    rm -rf "$RB_DIR"; RB_DIR=""
    ablog "rollback: đã quay lại trạng thái cũ của $_p"
    return 0
  fi
  ablog "rollback LỖI:$_bad — giữ thư mục chụp $RB_DIR để cứu tay"
  return 1
}
rb_discard() { [ -n "$RB_DIR" ] && rm -rf "$RB_DIR"; RB_DIR=""; }

ab_restore() { # ab restore <pkg> <ts> <full | các mục data,apk,perm nối bằng +>
  p="$1"; ts="$2"; part="$3"
  okpkg "$p" && okts "$ts" || { echo "ERR: tham số không hợp lệ"; return 1; }
  parse_parts "$part" || { echo "ERR: chế độ không hợp lệ"; return 1; }
  part=$PARTS
  dir="$AB_ROOT/$p/$ts"; [ -f "$dir/meta.txt" ] || { echo "ERR: không thấy bản sao lưu"; return 1; }
  [ -n "$TAR" ] || { echo "ERR: không có lệnh tar"; return 1; }
  ablog "=== RESTORE $p $ts part=$part"
  msg=""; bk_vc=$(sed -n 's/^version_code=//p' "$dir/meta.txt" | head -n1)

  # 0) Kiểm tra archive TRƯỚC khi đụng vào dữ liệu hiện tại
  # Mục được chọn mà bản sao lưu không có thì bỏ qua; không có mục nào thì báo lỗi
  have_apk=0; ls "$dir"/apk/*.apk >/dev/null 2>&1 && have_apk=1
  have_data=0; for base in data data_de ext_data ext_media ext_obb; do find_arch "$dir" "$base" >/dev/null && have_data=1; done
  have_perm=0; has_perm_files "$dir" && have_perm=1
  do_apk=$((W_APK & have_apk)); do_data=$((W_DATA & have_data)); do_perm=$((W_PERM & have_perm))
  [ $((do_apk + do_data + do_perm)) -gt 0 ] || { echo "ERR: bản sao lưu này không có mục nào đã chọn"; return 1; }
  [ $W_APK = 1 ] && [ $have_apk = 0 ] && msg="$msg apk:không-có"
  [ $W_DATA = 1 ] && [ $have_data = 0 ] && msg="$msg data:không-có"
  [ $W_PERM = 1 ] && [ $have_perm = 0 ] && msg="$msg quyền:không-có"
  specs=""
  if [ $do_data = 1 ]; then
    for spec in "data:$D_CE:ce" "data_de:$D_DE:de" "ext_data:$D_EXT:ext" "ext_media:$D_MED:media" "ext_obb:$D_OBB:obb"; do
      base=${spec%%:*}; rest=${spec#*:}; pdir=${rest%:*}; kind=${rest##*:}
      a=$(find_arch "$dir" "$base") || continue
      verify_arch "$a" || { ablog "archive hỏng: $a"; echo "ERR: archive hỏng (${a##*/}), huỷ khôi phục, dữ liệu hiện tại giữ nguyên"; return 1; }
      check_arch "$a" "$p" || { ablog "archive không an toàn: $a"; echo "ERR: archive không an toàn (${a##*/}), huỷ khôi phục, dữ liệu hiện tại giữ nguyên"; return 1; }
      # Đích ce/de chưa có mà cũng không cài APK thì không có chỗ trả
      # dữ liệu: báo trước khi đụng gì. Đích ext tồn tại mà không phải
      # thư mục thật cũng vậy.
      case "$kind" in
        ce|de)
          if [ ! -d "$pdir/$p" ] && [ $do_apk = 0 ]; then
            echo "ERR: $p chưa cài, hãy khôi phục APK trước"; return 1
          fi ;;
        *)
          if { [ -e "$pdir/$p" ] || [ -L "$pdir/$p" ]; } && { [ ! -d "$pdir/$p" ] || [ -L "$pdir/$p" ]; }; then
            echo "ERR: $pdir/$p không phải thư mục thật, huỷ khôi phục, dữ liệu hiện tại giữ nguyên"; return 1
          fi ;;
      esac
      specs="$specs $spec"
    done
    [ -n "$specs" ] || { echo "ERR: bản sao lưu này không có dữ liệu"; return 1; }
  fi

  # Quyết định cài APK trước để chụp rollback đúng trạng thái cũ.
  will_install=0; keep_apk=0
  if [ $do_apk = 1 ]; then
    cur_vc=""; pm path "$p" >/dev/null 2>&1 && cur_vc=$(vinfo "$p"); cur_vc=${cur_vc##*|}
    if [ $do_data = 1 ] && [ -n "$cur_vc" ] && [ "$cur_vc" = "$bk_vc" ]; then
      keep_apk=1
    else
      will_install=1
    fi
  fi

  # 0b) Chụp trạng thái cũ để rollback đầy đủ khi lỗi giữa chừng.
  # Chụp lỗi = huỷ khôi phục, chưa đụng dữ liệu/APK nào.
  if [ $do_data = 1 ]; then
    if ! rb_snapshot "$p" "$will_install" $specs; then
      rb_discard
      echo "ERR: không chụp được trạng thái hiện tại để rollback, huỷ khôi phục, dữ liệu giữ nguyên · chi tiết: $ABLOG"
      return 1
    fi
  fi
  rb_fail() { # rb_fail <thông điệp lỗi>: rollback (nếu có chụp) rồi in ERR
    if [ $do_data = 1 ] && [ -n "$RB_DIR" ]; then
      if rb_rollback "$p"; then
        echo "ERR: $1 — đã quay lại trạng thái cũ · chi tiết: $ABLOG"
      else
        echo "ERR: $1 — rollback chưa trọn, bản chụp trạng thái cũ giữ ở $RB_DIR · chi tiết: $ABLOG"
      fi
      if [ "$p" = "$SELF_PKG" ] && pm path "$p" >/dev/null 2>&1; then
        am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n "$SELF_PKG/.ComposeMainActivity" >>"$ABLOG" 2>&1
      fi
    else
      echo "ERR: $1 · chi tiết: $ABLOG"
    fi
    return 1
  }

  # 1) APK
  if [ $do_apk = 1 ]; then
    if [ $keep_apk = 1 ]; then
      msg="$msg apk:giữ-bản-đang-cài"
    else
      out=$(install_apks "$dir/apk"); irc=$?
      if [ $irc -ne 0 ]; then
        rb_fail "cài APK thất bại: $out"; return 1
      fi
      RB_APK_INSTALLED=1
      pm path "$p" >/dev/null 2>&1 || { rb_fail "cài xong nhưng không thấy $p"; return 1; }
      msg="$msg apk:ok"
    fi
  fi

  # 2) Dữ liệu: lỗi thành phần nào dừng ngay và rollback toàn bộ.
  bad=""
  if [ $do_data = 1 ]; then
    pm path "$p" >/dev/null 2>&1 || { rb_fail "$p chưa cài, hãy khôi phục APK trước"; return 1; }
    uid=$(app_uid "$p"); case "$uid" in ''|*[!0-9]*) rb_fail "không xác định được UID của $p"; return 1;; esac
    # Force-stop cả khi khôi phục chính app: tb.sh chạy bằng quyền root nên
    # chỉ dừng tiến trình của app, không tự dừng script; không force-stop thì
    # prefs trong bộ nhớ sẽ ghi đè lại file vừa khôi phục.
    am force-stop "$p" 2>/dev/null
    done_any=0
    for spec in $specs; do
      base=${spec%%:*}; rest=${spec#*:}; pdir=${rest%:*}; kind=${rest##*:}
      f=$(find_arch "$dir" "$base") || continue
      restore_piece "$f" "$pdir/$p" "$kind" "$uid"; rr=$?
      if [ $rr = 0 ]; then done_any=1; msg="$msg $kind:ok"
      else bad="$bad $kind"; msg="$msg $kind:LỖI($rr)"; break; fi
    done
    if [ -n "$bad" ]; then
      rb_fail "$p ($ts) khôi phục lỗi:$bad —$msg"; return 1
    fi
    if [ $done_any = 0 ]; then
      rb_fail "bản sao lưu này không có dữ liệu"; return 1
    fi
  fi
  # 3) Quyền: chỉ khi người dùng chọn (sau khi cài APK / trả dữ liệu)
  if [ $do_perm = 1 ]; then
    pm path "$p" >/dev/null 2>&1 || { rb_fail "$p chưa cài, hãy khôi phục APK trước"; return 1; }
    restore_perms "$p" "$dir"; msg="$msg$RP_MSG"
  fi
  # Thành công trọn vẹn mới xoá bản chụp rollback.
  rb_discard
  # Khôi phục chính app xong: khởi động lại để app đọc lại dữ liệu vừa trả
  # (đã force-stop trước đó nên không còn prefs trong bộ nhớ ghi đè lại).
  if [ "$p" = "$SELF_PKG" ] && [ $do_data = 1 ]; then
    am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n "$SELF_PKG/.ComposeMainActivity" >>"$ABLOG" 2>&1 || ablog "CẢNH BÁO: không khởi động lại được $SELF_PKG sau khôi phục"
  fi
  ablog "OK restore $p $ts:$msg"
  echo "OK: $p ($ts)$msg"
}

ab_delete() { # ab delete <pkg> <ts> (xoá cả bản trần lẫn bản mã hoá cùng ts)
  okpkg "$1" && okts "$2" || { echo "ERR: tham số không hợp lệ"; return 1; }
  found=0
  [ -d "$AB_ROOT/$1/$2" ] && { rm -rf "$AB_ROOT/$1/$2"; found=1; }
  [ -f "$AB_ROOT/$1/$2.enc" ] && { rm -f "$AB_ROOT/$1/$2.enc" "$AB_ROOT/$1/$2.meta"; found=1; }
  [ $found = 1 ] || { echo "ERR: không thấy bản sao lưu"; return 1; }
  rmdir "$AB_ROOT/$1" 2>/dev/null; echo "OK: đã xoá $1 ($2)"
}
# --- Mã hoá mật khẩu AppBackup: app mã hoá/giải mã ở staging riêng,
# script root chỉ gói/chép/giải nén với kiểm tra chặt. Bản trần chỉ bị
# xoá sau khi .enc + .meta đã nằm đúng chỗ (enc-commit); thư mục trần
# tạm sau giải mã chỉ xoá khi .enc còn tồn tại (enc-clean).
ab_enc_pack() { # ab enc-pack <pkg> <ts> <staging>: gói snapshot thành tar.gz ở staging
  okpkg "$1" && okts "$2" || { echo "ERR: tham số không hợp lệ"; return 1; }
  ok_stage_path "$3" || { echo "ERR: đường dẫn staging không hợp lệ"; return 1; }
  dir="$AB_ROOT/$1/$2"
  [ -f "$dir/meta.txt" ] || { echo "ERR: không thấy bản sao lưu"; return 1; }
  [ -n "$TAR" ] && [ -n "$GZ" ] || { echo "ERR: thiếu tar/gzip để gói bản sao lưu"; return 1; }
  mkdir -p "${3%/*}" || { echo "ERR: không tạo được thư mục staging"; return 1; }
  rm -f "$3"
  if $TAR -czf "$3" -C "$AB_ROOT/$1" "$2" 2>>"$ABLOG" && $GZ -t "$3" >/dev/null 2>&1; then
    u=$(app_uid_of); case "$u" in ''|*[!0-9]*) ;; *) chown "$u:$u" "$3" 2>/dev/null ;; esac
    chmod 600 "$3" 2>/dev/null
    restorecon "$3" 2>/dev/null
    ablog "enc-pack $1 $2 -> staging ($(size_h "$3"))"
    echo "OK: đã gói $1 ($2) để mã hoá"
  else
    rm -f "$3"; ablog "LỖI enc-pack $1 $2"; echo "ERR: không gói được bản sao lưu"; return 1
  fi
}
ab_enc_commit() { # ab enc-commit <pkg> <ts> <staging .enc>: đặt .enc+.meta rồi mới xoá snapshot trần
  okpkg "$1" && okts "$2" || { echo "ERR: tham số không hợp lệ"; return 1; }
  ok_stage_path "$3" || { echo "ERR: đường dẫn staging không hợp lệ"; return 1; }
  dir="$AB_ROOT/$1/$2"; enc="$AB_ROOT/$1/$2.enc"; meta="$AB_ROOT/$1/$2.meta"
  [ -f "$dir/meta.txt" ] || { echo "ERR: không thấy bản sao lưu"; return 1; }
  [ -s "$3" ] || { echo "ERR: file mã hoá staging rỗng/không có"; return 1; }
  [ "$(head -c 8 "$3" 2>/dev/null)" = "OPA3VENC" ] || { echo "ERR: file staging không phải backup mã hoá"; return 1; }
  [ ! -e "$enc" ] && [ ! -e "$meta" ] || { echo "ERR: bản mã hoá $2 đã tồn tại, không ghi đè"; return 1; }
  sz=$(snap_sizes "$dir")
  cp "$3" "$enc.tmp" || { rm -f "$enc.tmp"; echo "ERR: không chép được bản mã hoá"; return 1; }
  [ "$(stat -c %s "$enc.tmp" 2>/dev/null)" = "$(stat -c %s "$3" 2>/dev/null)" ] || { rm -f "$enc.tmp"; echo "ERR: chép bản mã hoá bị thiếu dữ liệu"; return 1; }
  { cat "$dir/meta.txt"
    echo "apk_kb=$(echo "$sz" | cut -d'|' -f1)"
    echo "data_kb=$(echo "$sz" | cut -d'|' -f2)"
    echo "perm_kb=$(echo "$sz" | cut -d'|' -f3)"
    echo "encrypted=1"
  } > "$meta.tmp" || { rm -f "$enc.tmp" "$meta.tmp"; echo "ERR: không ghi được thông tin bản mã hoá"; return 1; }
  mv "$enc.tmp" "$enc" && mv "$meta.tmp" "$meta" || { rm -f "$enc.tmp" "$meta.tmp"; echo "ERR: không đặt được bản mã hoá"; return 1; }
  rm -rf "$dir"
  ablog "enc-commit $1 $2: đã mã hoá, xoá snapshot trần"
  echo "OK: đã mã hoá $1 ($2)"
}
ab_enc_stage_in() { # ab enc-stage-in <pkg> <ts> <staging>: chép .enc vào staging để app giải mã
  okpkg "$1" && okts "$2" || { echo "ERR: tham số không hợp lệ"; return 1; }
  ok_stage_path "$3" || { echo "ERR: đường dẫn staging không hợp lệ"; return 1; }
  src="$AB_ROOT/$1/$2.enc"
  { [ -f "$src" ] && [ ! -L "$src" ]; } || { echo "ERR: không thấy bản sao lưu mã hoá"; return 1; }
  mkdir -p "${3%/*}" || { echo "ERR: không tạo được thư mục staging"; return 1; }
  cp "$src" "$3" || { echo "ERR: không chép được bản mã hoá vào staging"; return 1; }
  u=$(app_uid_of); case "$u" in ''|*[!0-9]*) ;; *) chown "$u:$u" "$3" 2>/dev/null ;; esac
  chmod 600 "$3" 2>/dev/null
  restorecon "$3" 2>/dev/null
  echo "OK: $1 ($2).enc -> staging"
}
ab_enc_unpack() { # ab enc-unpack <pkg> <ts> <staging tar.gz đã giải mã>: giải nén thành snapshot trần
  okpkg "$1" && okts "$2" || { echo "ERR: tham số không hợp lệ"; return 1; }
  ok_stage_path "$3" || { echo "ERR: đường dẫn staging không hợp lệ"; return 1; }
  dir="$AB_ROOT/$1/$2"
  [ -f "$AB_ROOT/$1/$2.enc" ] || { echo "ERR: không thấy bản sao lưu mã hoá"; return 1; }
  [ ! -e "$dir" ] || { echo "ERR: thư mục snapshot $2 đã tồn tại, không ghi đè"; return 1; }
  [ -s "$3" ] || { echo "ERR: file đã giải mã rỗng/không có"; return 1; }
  tmp="$AB_ROOT/$1/.enc-unpack-$$.tar.gz"
  cp "$3" "$tmp" || { rm -f "$tmp"; echo "ERR: không chép được bản đã giải mã"; return 1; }
  # Kiểm entry trước khi giải nén bằng root: mọi entry phải nằm trong
  # "<ts>/", chặn ../, device/fifo/socket, link trỏ ra ngoài (check_arch).
  if ! verify_arch "$tmp" || ! check_arch "$tmp" "$2"; then
    rm -f "$tmp"; ablog "enc-unpack $1 $2: archive không an toàn/hỏng"
    echo "ERR: bản đã giải mã hỏng hoặc không an toàn, chưa khôi phục gì"; return 1
  fi
  if unpack "$tmp" "$AB_ROOT/$1" && [ -f "$dir/meta.txt" ]; then
    rm -f "$tmp"
    ablog "enc-unpack $1 $2: đã giải nén snapshot trần tạm"
    echo "OK: đã giải mã $1 ($2)"
  else
    rm -f "$tmp"; rm -rf "$dir"
    ablog "LỖI enc-unpack $1 $2"
    echo "ERR: không giải nén được bản đã giải mã"; return 1
  fi
}
ab_enc_rm_plain() { # ab enc-rm-plain <pkg> <ts>: xoá CHỈ snapshot trần (mã hoá lỗi, không để bản trần); giữ .enc/.meta nếu có
  okpkg "$1" && okts "$2" || { echo "ERR: tham số không hợp lệ"; return 1; }
  [ -d "$AB_ROOT/$1/$2" ] || { echo "ERR: không thấy snapshot trần $1 ($2)"; return 1; }
  rm -rf "$AB_ROOT/$1/$2"
  [ ! -e "$AB_ROOT/$1/$2" ] || { echo "ERR: không xoá được snapshot trần $1 ($2)"; return 1; }
  echo "OK: đã xoá snapshot trần $1 ($2)"
}
ab_enc_clean() { # ab enc-clean <pkg> <ts>: xoá snapshot trần tạm, chỉ khi .enc còn tồn tại
  okpkg "$1" && okts "$2" || { echo "ERR: tham số không hợp lệ"; return 1; }
  [ -f "$AB_ROOT/$1/$2.enc" ] || { echo "ERR: không có bản mã hoá, giữ nguyên snapshot trần"; return 1; }
  rm -rf "$AB_ROOT/$1/$2"
  echo "OK: đã xoá snapshot trần tạm $1 ($2)"
}
do_ab() {
  case "$1" in
    list)    ab_list "$2" ;;
    do)      ab_do "$2" "$3" "$4" ;;
    snaps)   ab_snaps "$2" ;;
    size)    shift; ab_size "$@" ;;
    restore) ab_restore "$2" "$3" "$4" ;;
    delete)  ab_delete "$2" "$3" ;;
    enc-pack)     ab_enc_pack "$2" "$3" "$4" ;;
    enc-commit)   ab_enc_commit "$2" "$3" "$4" ;;
    enc-stage-in) ab_enc_stage_in "$2" "$3" "$4" ;;
    enc-unpack)   ab_enc_unpack "$2" "$3" "$4" ;;
    enc-clean)    ab_enc_clean "$2" "$3" ;;
    enc-rm-plain) ab_enc_rm_plain "$2" "$3" ;;
    root)    echo "$AB_ROOT" ;;
    log)     tail -n 60 "$ABLOG" 2>/dev/null || echo "(chưa có log)" ;;
    *) echo "Lệnh ab không hợp lệ"; return 1 ;;
  esac
}

# App APK chạy `su -c` có thể ở mount namespace riêng (khác KernelSU Manager dùng namespace toàn cục) -> nhìn thấy
# /data/media, Android/data... khác nhau, làm backup từ 2 nơi ra kết quả khác nhau. Với lệnh ab: vào namespace của init.
if [ "$1" = ab ] && [ -z "$TB_NSDONE" ] && [ -z "$TB_AB_ROOT" ]; then
  _a=$(readlink /proc/self/ns/mnt 2>/dev/null); _b=$(readlink /proc/1/ns/mnt 2>/dev/null)
  if [ -n "$_a" ] && [ -n "$_b" ] && [ "$_a" != "$_b" ]; then
    for _ns in "/data/adb/ksu/bin/busybox nsenter" "/data/adb/magisk/busybox nsenter" "nsenter"; do
      if TB_NSDONE=1 $_ns -t 1 -m -- true >/dev/null 2>&1; then
        export TB_NSDONE=1; exec $_ns -t 1 -m -- sh "$0" "$@"
      fi
    done
  fi
fi

# Chiều cao thanh trạng thái (px) để giao diện chừa chỗ khi app chạy tràn viền. Chỉ đọc, chạy xong là thoát.
do_sbh() {
  _h=$(dumpsys window 2>/dev/null | grep -m1 -E 'type=(statusBars|ITYPE_STATUS_BAR)|mType=(statusBars|ITYPE_STATUS_BAR)' | sed -n 's/.*frame=\[[0-9]*,[0-9]*\]\[[0-9]*,\([0-9][0-9]*\)\].*/\1/p')
  case "$_h" in ''|*[!0-9]*) echo "";; *) echo "$_h";; esac
}

# Cài đặt giao diện DÙNG CHUNG app chính + OnePlus Guard: chủ đề (ui_theme), kiểu
# (ui_style), ngôn ngữ (ui_lang) trong $CONF, kèm mốc sửa
# (khoá accent cũ giữ trong lệnh all để tương thích, luôn rỗng từ v1.4.0)
# ui_rev_<khoá> (mili-giây) để hai bên biết bên nào sửa sau cùng. Trong app, nguồn
# chuẩn là SharedPreferences (UiPrefs.kt); các file này là bản sao bền cho WebUI
# module và khi WebView bị xoá dữ liệu. Chạy xong là thoát.
ui_rev_now() { # mili-giây; date không hỗ trợ %3N thì lấy giây * 1000
  _r=$(date +%s%3N 2>/dev/null)
  case "$_r" in ''|*[!0-9]*) _r="$(date +%s)000" ;; esac
  [ ${#_r} -lt 13 ] && _r="${_r}000"
  echo "$_r"
}
ui_file() { case "$1" in theme) echo ui_theme;; style) echo ui_style;; accent) echo ui_accent;; lang) echo ui_lang;; esac; }
ui_valid() { # ui_valid <khoá> <giá trị>
  case "$1:$2" in
    theme:auto|theme:light|theme:dark|theme:amoled) return 0 ;;
    style:coui) return 0 ;;
    lang:vi|lang:en) return 0 ;;
    accent:none) return 0 ;;
    *) return 1 ;;
  esac
}
ui_get() { # in giá trị đã kiểm tra (rỗng nếu chưa có/không hợp lệ)
  _v=$(head -n1 "$CONF/$(ui_file "$1")" 2>/dev/null)
  if [ "$1" = accent ]; then
    # v1.4.0 bỏ chọn màu nổi bật: khoá cũ luôn rỗng, file cũ bị bỏ qua.
    echo ""
  elif [ "$1" = style ]; then
    # v1.6.0 bỏ Material 3: giá trị cũ m3/apple coi như coui, ghi lại file
    # (giữ ui_rev_style để không thắng lựa chọn mới hơn ở SharedPreferences)
    [ "$_v" = coui ] || printf 'coui\n' > "$CONF/ui_style" 2>/dev/null; echo coui
  elif ui_valid "$1" "$_v"; then echo "$_v"; else echo ""; fi
}
ui_set() { # ui_set <khoá> <giá trị>
  [ "$1" = style ] && set -- style coui # v1.6.0 bỏ Material 3, luôn COUI
  [ "$1" = accent ] && set -- accent none # v1.4.0 bỏ chọn màu nổi bật
  ui_valid "$1" "$2" || { echo "ERR: giá trị không hợp lệ"; return 1; }
  mkdir -p "$CONF" || return 1
  if [ "$1" = accent ] && [ "$2" = none ]; then
    rm -f "$CONF/ui_accent"
  else
    printf '%s\n' "$2" > "$CONF/$(ui_file "$1")" || return 1
  fi
  printf '%s\n' "$(ui_rev_now)" > "$CONF/ui_rev_$1"
  echo "OK: $2"
}
do_ui() {
  case "$1" in
    get) ui_get style ;;  # tương thích lệnh cũ: ui get/set = kiểu giao diện
    set) ui_set style "$2" ;;
    all) # một lệnh đọc cả 4 khoá + mốc sửa, cho app.js đối chiếu lúc mở
      for _k in theme style accent lang; do
        echo "$_k=$(ui_get "$_k")"
        _r=$(head -n1 "$CONF/ui_rev_$_k" 2>/dev/null)
        case "$_r" in ''|*[!0-9]*) _r=0 ;; esac
        echo "rev_$_k=$_r"
      done ;;
    theme|style|accent|lang)
      case "$2" in
        get) ui_get "$1" ;;
        set) ui_set "$1" "$3" ;;
        *) echo "Dùng: ui $1 {get|set <giá trị>}"; return 1 ;;
      esac ;;
    *) echo "Dùng: ui {all|get|set coui|theme|style|accent|lang}"; return 1 ;;
  esac
}

# Gom log của module (chặn mạng fw.log, backup module root backup.log, sao lưu ứng dụng ab.log) vào MỘT luồng, cũ -> mới.
# Mỗi dòng: "YYYY-MM-DD HH:MM:SS|nguồn|nội dung" (nguồn: fw | bk | ab). `logs clear [fw|bk|ab]` làm rỗng log của nguồn đó (không đối số = cả 3 file). Chạy xong là thoát.
logfmt() { # logfmt <nguồn> <năm> <tháng>: đọc stdin; dòng không có mốc giờ (vd lỗi của tar) dùng lại mốc dòng trước
  awk -v s="$1" -v y="$2" -v m="$3" '
    /^\[20[0-9][0-9]-[0-9][0-9]-[0-9][0-9] [0-9][0-9]:[0-9][0-9]:[0-9][0-9]\] / { ts=substr($0,2,19); print ts "|" s "|" substr($0,23); next }
    /^[0-9][0-9]-[0-9][0-9] [0-9][0-9]:[0-9][0-9]:[0-9][0-9] / { mm=substr($0,1,2)+0; yy=(mm>m+0)?y-1:y; ts=yy "-" substr($0,1,14); print ts "|" s "|" substr($0,16); next }
    ts != "" && $0 != "" { print ts "|" s "|" $0 }'
}
do_logs() {
  _bl="$(bk_dest)/backup.log"
  case "$1" in
    clear) case "$2" in # logs clear [fw|bk|ab|all]: không đối số = cả ba; có đối số = chỉ log của nguồn đó
             fw) _fl="$CONF/fw.log" ;; bk) _fl="$_bl" ;; ab) _fl="$ABLOG" ;;
             ""|all) _fl="$CONF/fw.log
$_bl
$ABLOG" ;;
             *) echo "Dùng: logs clear [fw|bk|ab|all]"; return 1 ;;
           esac
           echo "$_fl" | while IFS= read -r _f; do [ -n "$_f" ] && [ -f "$_f" ] && : > "$_f"; done; echo "OK"; return 0 ;;
    ""|show) ;;
    *) echo "Dùng: logs [clear]"; return 1 ;;
  esac
  _y=$(date +%Y); _m=$(date +%m)
  { tail -n 150 "$CONF/fw.log" 2>/dev/null | logfmt fw "$_y" "$_m"
    tail -n 150 "$_bl" 2>/dev/null | logfmt bk "$_y" "$_m"
    tail -n 150 "$ABLOG" 2>/dev/null | logfmt ab "$_y" "$_m"
  } | sort -s -t'|' -k1,1
}

case "$1" in
  info)   do_info ;;
  overview) do_info; echo "keepon=$(keepon_state)" ;;
  report) do_report ;;
  unplug) do_unplug ;;
  state)  do_state ;;
  set)    do_set "$2" "$3" ;;
  act)    do_act "$2" ;;
  dns)    shift; do_dns "$@" ;;
  net)    do_net "$2" ;;
  bk)     shift; do_bk "$@" ;;
  ab)     shift; do_ab "$@" ;;
  cache)  do_cache "$2" "$3" ;;
  ui)     do_ui "$2" "$3" "$4" ;;
  sbh)    do_sbh ;;
  logs)   do_logs "$2" "$3" ;;
  ver)    sed -n 's/^version=//p' "$MODDIR/module.prop" | head -n1 ;;
  fw)     shift; sh "$MODDIR/fw.sh" "$@" ;;
  *) echo "Dùng: tb.sh {info|report|unplug|state|set KEY VAL|act NAME|dns ...|net signal|ping|down|up|bk ...|ab ...|cache size|clean|ui get|ui set coui|logs [clear [fw|bk|ab]]|fw ...}"; exit 1 ;;
esac
exit $?
