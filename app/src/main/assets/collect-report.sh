#!/system/bin/sh
# FCMFix issue-report collector. Needs root: su -c sh /sdcard/Download/collect-report.sh [output file] [target packages...]
# Output file "-" writes to stdout (used by the in-app report export). Read-only: collects state and logs, changes nothing.

if [ "$1" = "-" ]; then
  OUT=-
else
  # Chi nhan ten file don (khong duong dan/..): script chay root, tham so
  # chua ../ se ghi de file tuy y ngoai Download.
  case "${1:-fcmfix-report.txt}" in
    */*|..|.|"") OUT="/sdcard/Download/fcmfix-report.txt" ;;
    *) OUT="/sdcard/Download/$1" ;;
  esac
fi
[ $# -gt 0 ] && shift
GMS=com.google.android.gms
MODULE=com.oneplus.ace3v

section() { echo; echo "== $1"; }

# pm first; the data directory's owner still works when cmd cannot be reached.
uid_of() {
  uid=$(pm list packages -U "$1" 2>/dev/null | grep "^package:$1 " | grep -o 'uid:[0-9]*' | cut -d: -f2)
  [ -n "$uid" ] || uid=$(stat -c %u "/data/data/$1" 2>/dev/null)
  echo "$uid"
}

report() {
  echo "FCMFix report $(date '+%Y-%m-%d %H:%M:%S %z')"

  section "System version"
  echo "display=$(getprop ro.build.display.id)"
  echo "oplusrom=$(getprop ro.build.version.oplusrom.display)"
  echo "sdk=$(getprop ro.build.version.sdk)"
  echo "model=$(getprop ro.product.model)"

  section "Module version"
  # grep -m1 would close the pipe early and make dumpsys print "Broken pipe".
  version=$(dumpsys package "$MODULE" | grep versionName)
  if [ -n "$version" ]; then echo "$version" | sed -n 1p; else echo "$MODULE not installed"; fi

  # ColorOS keeps these in its own networking_control service (/data/oplus/common/networkingcontrolpolicy.xml),
  # not in AOSP netpolicy. Transaction 2 is getUidPolicy(uid).
  section "Google core package network policy (0 unrestricted, 1 no mobile data, 2 no Wi-Fi, 4 all blocked)"
  for p in com.google.android.gms com.google.android.gsf com.android.vending com.google.android.configupdater; do
    uid=$(uid_of "$p")
    if [ -z "$uid" ]; then echo "$p not installed"; continue; fi
    raw=$(service call networking_control 2 i32 "$uid" 2>&1)
    # Some builds print a tab after "Parcel(": Result: Parcel(<tab>00000000 00000004   '........')
    hex=$(echo "$raw" | sed -n 's/.*Parcel([[:space:]]*\([0-9a-f]\{8\}\)[[:space:]]\{1,\}\([0-9a-f]\{8\}\).*/\1 \2/p')
    if [ "${hex%% *}" = "00000000" ]; then
      echo "$p uid=$uid policy=$(printf '%d' "0x${hex##* }")"
    else
      echo "$p uid=$uid policy=query failed: $raw"
    fi
  done
  echo "oplus_user_change_gms_network_control=$(settings get global oplus_user_change_gms_network_control)"

  section "GMS standby bucket (10/20/30 normal, 40 = RARE restricted)"
  am get-standby-bucket "$GMS"

  section "google_restric_info (1 = system considers Google restricted)"
  settings get secure google_restric_info

  # Lines are "<list>,<package>,<uid>"; FCMFix keeps GMS/GSF on the Doze whitelist.
  section "Google core packages on the Doze whitelist"
  dumpsys deviceidle whitelist | grep -E ",(com\.google\.android\.gms|com\.google\.android\.gsf)," || echo "GMS/GSF not on the Doze whitelist"

  # Keep deep/light state and permanent/temporary allowlists, not only the Google entries.
  # Capture before slower log collection; a post-unlock report cannot reconstruct the idle state.
  section "Full Doze state and whitelist (snapshot at collection time, not at fault time)"
  dumpsys deviceidle

  # Do not truncate NetworkAgentInfo: VPN owner UID, UID ranges and underlying networks are
  # needed to interpret a GMS socket on a non-default network (issue #11).
  section "Full network and VPN state (default network, owner UID, UID ranges, underlying networks)"
  dumpsys connectivity
  dumpsys vpn_management

  # Battery reads Settings.Secure deepsleep_switch_state (1 = deep sleep may cut the network) and
  # logs every cut/restore to deepsleepRcd.txt, alternating with deepsleepRcdAnother.txt.
  section "Sleep standby optimization (deepsleep_switch_state: 1 allows deep-sleep network cut, null = system default)"
  echo "deepsleep_switch_state=$(settings get secure deepsleep_switch_state)"
  rcd=$(ls -t /data/oplus/os/battery/deepsleepRcd*.txt 2>/dev/null | head -n 1)
  if [ -n "$rcd" ]; then
    echo "-- $rcd (last 40 lines)"
    tail -n 40 "$rcd"
  else
    echo "No deep-sleep records"
  fi

  # ColorOS 17 liboplusNetd hangs its per-UID blocks on fw_INPUT/fw_OUTPUT as REJECT/DROP rules that
  # match pinned BPF programs; the UIDs live in BPF maps. The pkts column shows which block is firing.
  section "Firewall chains (reject_wlan_uid / drop_cell_uid / reject_qcom_uid = data-management policy, netdisable = deep-sleep cut, hans = freeze cut)"
  cleaner=/data/adb/modules/google-services-firewall-cleaner
  if [ -d "$cleaner" ]; then
    if [ -f "$cleaner/disable" ]; then echo "Block-rule cleaner module: installed, disabled"; else echo "Block-rule cleaner module: installed, enabled (rules below may already be removed)"; fi
  fi
  # Newer builds (17.0.0.102) move the rules into oplus_fw_INPUT / oplus_fw_OUTPUT / fw_OUTPUT_oplus_dns,
  # so also list every oplus chain that fw_INPUT / fw_OUTPUT jump to.
  for cmd in iptables ip6tables; do
    sub=$({ $cmd -w -t filter -nL fw_INPUT; $cmd -w -t filter -nL fw_OUTPUT; } 2>/dev/null \
      | awk '$1 != "Chain" && $1 != "target" {print $1}' | grep -i oplus | sort -u)
    for chain in fw_INPUT fw_OUTPUT $sub; do
      echo "-- $cmd $chain"
      $cmd -w -t filter -nvxL "$chain" 2>&1
    done
  done

  # The kernel can keep GMS's socket ESTABLISHED while GMS itself sits in "Connecting" (issue #6):
  # unacked + retrans or a large lastrcv show a dead socket, and the default network vs the one
  # GMS follows (FCM Diagnostics "GcmNetwork{netId ...}") shows whether it uses the wrong network.
  section "GMS FCM connection (non-zero unacked/retrans or a large lastrcv means an unresponsive connection)"
  gms_uid=$(uid_of "$GMS")
  echo "GMS uid=$gms_uid"
  if command -v ss >/dev/null 2>&1; then
    sockets=$(ss -tnie state established state syn-sent \
      '( dport = :5228 or dport = :5229 or dport = :5230 or dport = :443 )' | grep -A1 "uid:$gms_uid ")
    if [ -n "$sockets" ]; then echo "$sockets" | head -n 40; else echo "GMS has no connection to 5228-5230 / 443"; fi
  else
    echo "-- no ss; /proc/net/tcp* (ports 146C-146E = 5228-5230)"
    cat /proc/net/tcp /proc/net/tcp6 | awk -v u="$gms_uid" '$8 == u && $3 ~ /:146[CDE]$/'
  fi
  echo "-- Networks (the netId GMS uses is in FCM Diagnostics GcmNetwork{...})"
  dumpsys connectivity | grep -E "Active default network|^ *NetworkAgentInfo\{" | cut -c1-240 | head -n 12
  dumpsys netpolicy | grep -E "UID=$gms_uid " | head -n 5
  # A local proxy's TUN (Clash/Surfing use 198.18.0.0/15) can hold GMS's socket open after the
  # proxy stops or its upstream dies; the socket's local address above then shows 198.18.x.
  echo "-- TUN interfaces (local proxy)"
  ip -o addr show 2>/dev/null | grep -iE " tun|198\.18\.|198\.19\." | awk '{print $2, $3, $4}' || true
  echo "-- GMS connection log (by GMS uid; the FCM process name varies by version)"
  gms_log=$(logcat -d -b main,system --uid="$gms_uid" 2>/dev/null)
  if [ -z "$gms_log" ]; then
    # Older logcat without --uid: every process of the GMS uid.
    for pid in $(pgrep -u "$gms_uid" 2>/dev/null); do
      logcat -d -b main,system --pid="$pid" 2>/dev/null
    done | sort
  else
    echo "$gms_log"
  fi | grep -iE "gcm|mcs|heartbeat|connect" | tail -n 150

  section "FCMFix / ColorOS Google restriction logs"
  # Match the module's "[fcmfix]" prefix, not the package name io.github.artifical0.fcmfix.coloros,
  # which window-manager logs mention all the time.
  logcat -d | grep -E "\[fcmfix\]|GoogleController|OplusGoogle"

  # For "GMS sent the broadcast but no notification": whether the target was started, frozen or
  # killed, and whether its notifications or channels are turned off.
  for PKG in "$@"; do
    printf '%s' "$PKG" | grep -Eq '^[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z][A-Za-z0-9_]*)+$' || continue
    section "Target app $PKG"
    dumpsys package "$PKG" | grep -E "versionName|User 0:|POST_NOTIFICATIONS" || echo "$PKG not installed"
    app_uid=$(uid_of "$PKG")
    echo "uid=$app_uid"
    if [ -n "$app_uid" ]; then
      echo "-- ColorOS network policy (raw Parcel; second integer is the policy)"
      service call networking_control 2 i32 "$app_uid"
      echo "-- Android UID network policy"
      dumpsys netpolicy | grep -E "UID=$app_uid " || true
    fi
    echo "standby-bucket=$(am get-standby-bucket "$PKG")"
    echo "pid=$(pidof "$PKG")"
    echo "-- Notification settings (importance=0 or NONE means off)"
    dumpsys notification | awk -v p="AppSettings: $PKG (" '
      index($0, p) { on = 1; print; next }
      on && /AppSettings: / { exit }
      on { print }' | head -n 80

    section "System logs related to the target app"
    logcat -d -b main,system,events,crash | grep -F "$PKG" | tail -n 300
  done
}

# pm / settings / am go through cmd, which hands its stdin/stdout/stderr to system_server. A
# terminal app's pty or a file on /sdcard cannot be passed there ("Failed transaction"), so run
# with stdin from /dev/null and stdout/stderr on a pipe, as the in-app export does.
if [ "$OUT" = "-" ]; then
  report "$@" < /dev/null 2>&1 | cat
else
  report "$@" < /dev/null 2>&1 | cat > "$OUT"
  echo "Saved to $OUT"
fi
