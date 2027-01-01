#!/system/bin/sh
# Backup: LSPosed (config, danh sach, APK module) + script service.d + allowlist. KHONG backup module KernelSU (/data/adb/modules).
# Ket qua cuoi cung: MOT file $DEST/<thoi-gian>.tar.gz (thu muc tam duoc xoa sau khi nen + kiem tra thanh cong)
MODDIR=${0%/*}; [ "$MODDIR" = "$0" ] && MODDIR=.
. "$MODDIR/config.sh"
# Số bản giữ lại do người dùng chọn trong app (ưu tiên hơn config.sh); 0 = không giới hạn
_k=$(cat /data/adb/quick_toolbox/backup_keep 2>/dev/null); case "$_k" in ''|*[!0-9]*) ;; *) KEEP=$_k;; esac
case "$KEEP" in ''|*[!0-9]*) KEEP=2;; esac
ROOT=${ROOT:-}          # chi dung de test; tren may that de trong

BB=/data/adb/ksu/bin/busybox
[ -x "$BB" ] || BB=/data/adb/magisk/busybox
[ -x "$BB" ] || BB=""
t() { $BB "$@"; }

STAMP=$(date +%Y-%m-%d_%H%M%S)
OUT="$DEST/$STAMP"
mkdir -p "$OUT/apks" || exit 1
# Ban backup do script nay tao (thu cong qua app hoac tu dong sau khoi
# dong) la .tar.gz CHUA ma hoa: ma hoa mat khau do app lam sau khi backup
# thu cong xong (app giai ma/ma hoa bang PBKDF2/AES-GCM, file .tar.gz.enc).
# Backup tu dong sau khoi dong khong co mat khau nen van chua ma hoa.
# Ghi canh bao ro trong ban backup va .nomedia de MediaStore khong lap
# chi muc thu muc nay.
touch "$DEST/.nomedia" 2>/dev/null
cat > "$OUT/CANH-BAO.txt" <<'EOF'
Ban backup nay chua cau hinh LSPosed, allowlist root va du lieu/cau hinh
cua cac module LSPosed o dang KHONG MA HOA. Dung chia se file nay cho
nguoi khac va dung de o noi app khac doc duoc lau dai.
EOF
LOG="$DEST/backup.log"
# Giới hạn dung lượng nhật ký: quá 128 KB chỉ giữ 200 dòng cuối.
if [ -f "$LOG" ] && [ "$(wc -c < "$LOG" 2>/dev/null || echo 0)" -gt 131072 ]; then
  tail -n 200 "$LOG" > "$LOG.tmp" 2>/dev/null && mv "$LOG.tmp" "$LOG"
fi
log() { echo "[$(date '+%F %T')] $*" >> "$LOG"; }
NOTIFY=${NOTIFY:-1}
OK=1
notify() {
  [ "$NOTIFY" = "1" ] || return 0
  command -v cmd >/dev/null 2>&1 || { log "notify: khong co lenh cmd"; return 0; }
  _t="$1"; _m="$2"
  # Cach 2: ha xuong uid shell (2000) bang busybox
  if [ -n "$BB" ]; then
    out=$($BB setuidgid 2000 cmd notification post -S bigtext -t "$_t" quick_toolbox "$_m" 2>&1) \
      && { log "notify OK (setuidgid): $out"; return 0; }
    log "notify cach 2 loi: $out"
  else
    log "notify cach 2: khong tim thay busybox"
  fi
  return 0
}
log "=== Bat dau backup -> $OUT ==="

# 1) Thu muc root: LSPosed (config + db), script khoi dong, allowlist
PATHS=""
for p in data/adb/lspd data/adb/service.d data/adb/post-fs-data.d \
         data/adb/boot-completed.d data/adb/ksu/.allowlist; do
  [ -e "$ROOT/$p" ] && PATHS="$PATHS $p"
done
if [ -n "$PATHS" ]; then
  if t tar -cf "$OUT/adb_root.tar" -C "${ROOT:-/}" $PATHS 2>>"$LOG" && t tar -tf "$OUT/adb_root.tar" >/dev/null 2>&1; then
    log "OK adb_root.tar"
  else log "LOI khi nen adb_root"; OK=0; fi
else
  log "LOI: khong co thanh phan root nao de backup (lspd/service.d/allowlist deu thieu)"; OK=0
fi

# 3) Module LSPosed (APK) - nhan dien bang cau truc Xposed trong APK
: > "$OUT/lsposed_modules.txt"
if command -v pm >/dev/null 2>&1; then
  pm list packages -3 -f 2>/dev/null | sed 's/^package://; s/=\([^=]*\)$/ \1/' | \
  while read -r apk pkg; do
    if t unzip -l "$apk" 2>/dev/null | t grep -qE 'assets/xposed_init|META-INF/xposed/'; then
      if cp "$apk" "$OUT/apks/$pkg.apk"; then echo "$pkg" >> "$OUT/lsposed_modules.txt"
      else echo "LOI chep APK module $pkg" >> "$LOG"; echo "$pkg" >> "$OUT/.apk_fail"; fi
    fi
  done
  [ -f "$OUT/.apk_fail" ] && { log "LOI: khong chep duoc APK module: $(cat "$OUT/.apk_fail")"; OK=0; rm -f "$OUT/.apk_fail"; }
fi
log "Module LSPosed: $(wc -l < "$OUT/lsposed_modules.txt") (APK trong apks/)"

# 4) Du lieu/cau hinh cua tung module LSPosed (tuy chon)
if [ "$BACKUP_APPDATA" = "1" ] && [ -s "$OUT/lsposed_modules.txt" ]; then
  DPATHS=""
  while read -r pkg; do
    printf '%s' "$pkg" | grep -Eq '^[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z][A-Za-z0-9_]*)+$' || continue
    # Khong sao luu data cua chinh Toolbox.
    [ "$pkg" = "com.oneplus.ace3v" ] && continue
    [ -d "$ROOT/data/data/$pkg" ] && [ ! -L "$ROOT/data/data/$pkg" ] && DPATHS="$DPATHS data/data/$pkg"
  done < "$OUT/lsposed_modules.txt"
  if [ -n "$DPATHS" ]; then
    if { t tar -cf "$OUT/lsposed_appdata.tar" --exclude='cache' --exclude='code_cache' \
        -C "${ROOT:-/}" $DPATHS 2>>"$LOG" \
      || t tar -cf "$OUT/lsposed_appdata.tar" -C "${ROOT:-/}" $DPATHS 2>>"$LOG"; } \
      && t tar -tf "$OUT/lsposed_appdata.tar" >/dev/null 2>&1; then
      log "OK lsposed_appdata.tar"
    else
      log "LOI khi nen lsposed_appdata"; OK=0
    fi
  fi
fi

# 5) Nen ca thu muc backup thanh 1 file .tar.gz, kiem tra doc duoc roi moi xoa thu muc tam
NMOD=$(wc -l < "$OUT/lsposed_modules.txt" 2>/dev/null)
ARC="$DEST/$STAMP.tar.gz"
# Manifest nằm bên trong archive, băm tất cả file dữ liệu trừ chính manifest.
# Dùng đường dẫn tương đối để có thể xác minh sau khi giải nén vào staging.
if command -v sha256sum >/dev/null 2>&1; then
  (cd "$OUT" && find . -type f ! -name SHA256SUMS -exec sha256sum {} \; > SHA256SUMS) || OK=0
elif command -v toybox >/dev/null 2>&1; then
  (cd "$OUT" && find . -type f ! -name SHA256SUMS -exec toybox sha256sum {} \; > SHA256SUMS) || OK=0
else
  log "LOI: thiet bi khong ho tro SHA-256"; OK=0
fi
if [ "$OK" = 1 ] && [ -s "$OUT/SHA256SUMS" ] &&
   t tar -czf "$ARC.tmp" -C "$DEST" "$STAMP" 2>>"$LOG" &&
   t tar -tzf "$ARC.tmp" >/dev/null 2>&1 &&
   mv "$ARC.tmp" "$ARC"; then
  rm -rf "$OUT"; FINAL="$ARC"; log "OK nen + SHA-256 manifest ben trong $STAMP.tar.gz"
else
  rm -f "$ARC.tmp"; FINAL="$OUT"; OK=0
  log "LOI tao manifest/nen $STAMP.tar.gz (giu lai thu muc $OUT)"
fi

# Ban loi/thieu thanh phan: danh dau .partial de khong hien nhu ban
# thuong trong danh sach khoi phuc (giu lai de xem log/xoa tay).
if [ "$OK" != 1 ]; then
  if [ -e "$FINAL" ] && mv "$FINAL" "$FINAL.partial" 2>/dev/null; then
    FINAL="$FINAL.partial"; log "Ban backup loi da danh dau: $FINAL"
  fi
fi
# 6) Xoay vong CHI khi backup thanh cong: ban loi/thieu thanh phan
# khong duoc xoa ban cu tot. Giu KEEP ban moi nhat; KEEP=0 = khong gioi han
list() { ls -1d "$DEST"/20*.tar.gz "$DEST"/20*.tar.gz.enc "$DEST"/20*/ 2>/dev/null | sed 's#/$##' | sort; }
if [ "$OK" = 1 ]; then
  n=$(list | wc -l)
  while [ "$KEEP" -gt 0 ] && [ "$n" -gt "$KEEP" ]; do
    old=$(list | head -n1)
    [ -n "$old" ] || break
    rm -rf "$old"; log "Xoa ban cu: $old"; n=$((n-1))
  done
else
  log "Backup loi: khong xoay vong, giu nguyen cac ban cu"
fi
SIZE=$(du -sh "$FINAL" 2>/dev/null | cut -f1)
log "=== Xong ($SIZE) -> $FINAL ==="
if [ "$OK" = 1 ]; then
  notify "Auto Root Backup" "Backup root thành công ($SIZE, ${NMOD:-0} module LSPosed) → $STAMP.tar.gz. Lưu ý: file không mã hoá, đừng chia sẻ."
  exit 0
else
  notify "Auto Root Backup" "Backup root thất bại, xem backup.log"
  exit 1
fi
 || continue
    # Khong sao luu data cua chinh Toolbox: restore se force-stop package
    # truoc khi ghi data, co the dong app ngay trong qua trinh khoi phuc.
    [ "$pkg" = "com.oneplus.ace3v" ] && continue
    [ -d "$ROOT/data/data/$pkg" ] && [ ! -L "$ROOT/data/data/$pkg" ] && DPATHS="$DPATHS data/data/$pkg"
  done < "$OUT/lsposed_modules.txt"
  if [ -n "$DPATHS" ]; then
    if { t tar -cf "$OUT/lsposed_appdata.tar" --exclude='cache' --exclude='code_cache' \
        -C "${ROOT:-/}" $DPATHS 2>>"$LOG" \
      || t tar -cf "$OUT/lsposed_appdata.tar" -C "${ROOT:-/}" $DPATHS 2>>"$LOG"; } \
      && t tar -tf "$OUT/lsposed_appdata.tar" >/dev/null 2>&1; then
      log "OK lsposed_appdata.tar"
    else
      log "LOI khi nen lsposed_appdata"; OK=0
    fi
  fi
fi

# 5) Nen ca thu muc backup thanh 1 file .tar.gz, kiem tra doc duoc roi moi xoa thu muc tam
NMOD=$(wc -l < "$OUT/lsposed_modules.txt" 2>/dev/null)
ARC="$DEST/$STAMP.tar.gz"
# Manifest nằm bên trong archive, băm tất cả file dữ liệu trừ chính manifest.
# Dùng đường dẫn tương đối để có thể xác minh sau khi giải nén vào staging.
if command -v sha256sum >/dev/null 2>&1; then
  (cd "$OUT" && find . -type f ! -name SHA256SUMS -exec sha256sum {} \; > SHA256SUMS) || OK=0
elif command -v toybox >/dev/null 2>&1; then
  (cd "$OUT" && find . -type f ! -name SHA256SUMS -exec toybox sha256sum {} \; > SHA256SUMS) || OK=0
else
  log "LOI: thiet bi khong ho tro SHA-256"; OK=0
fi
if [ "$OK" = 1 ] && [ -s "$OUT/SHA256SUMS" ] &&
   t tar -czf "$ARC.tmp" -C "$DEST" "$STAMP" 2>>"$LOG" &&
   t tar -tzf "$ARC.tmp" >/dev/null 2>&1 &&
   mv "$ARC.tmp" "$ARC"; then
  rm -rf "$OUT"; FINAL="$ARC"; log "OK nen + SHA-256 manifest ben trong $STAMP.tar.gz"
else
  rm -f "$ARC.tmp"; FINAL="$OUT"; OK=0
  log "LOI tao manifest/nen $STAMP.tar.gz (giu lai thu muc $OUT)"
fi

# Ban loi/thieu thanh phan: danh dau .partial de khong hien nhu ban
# thuong trong danh sach khoi phuc (giu lai de xem log/xoa tay).
if [ "$OK" != 1 ]; then
  if [ -e "$FINAL" ] && mv "$FINAL" "$FINAL.partial" 2>/dev/null; then
    FINAL="$FINAL.partial"; log "Ban backup loi da danh dau: $FINAL"
  fi
fi
# 6) Xoay vong CHI khi backup thanh cong: ban loi/thieu thanh phan
# khong duoc xoa ban cu tot. Giu KEEP ban moi nhat; KEEP=0 = khong gioi han
list() { ls -1d "$DEST"/20*.tar.gz "$DEST"/20*.tar.gz.enc "$DEST"/20*/ 2>/dev/null | sed 's#/$##' | sort; }
if [ "$OK" = 1 ]; then
  n=$(list | wc -l)
  while [ "$KEEP" -gt 0 ] && [ "$n" -gt "$KEEP" ]; do
    old=$(list | head -n1)
    [ -n "$old" ] || break
    rm -rf "$old"; log "Xoa ban cu: $old"; n=$((n-1))
  done
else
  log "Backup loi: khong xoay vong, giu nguyen cac ban cu"
fi
SIZE=$(du -sh "$FINAL" 2>/dev/null | cut -f1)
log "=== Xong ($SIZE) -> $FINAL ==="
if [ "$OK" = 1 ]; then
  notify "Auto Root Backup" "Backup root thành công ($SIZE, ${NMOD:-0} module LSPosed) → $STAMP.tar.gz. Lưu ý: file không mã hoá, đừng chia sẻ."
  exit 0
else
  notify "Auto Root Backup" "Backup root thất bại, xem backup.log"
  exit 1
fi
