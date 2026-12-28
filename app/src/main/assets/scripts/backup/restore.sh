#!/system/bin/sh
# Khoi phuc tu ban backup cua rootbackup. Chay bang root:
#   su -c "sh /data/adb/modules/quick_toolbox/backup/restore.sh"
# Tuy chon: -b <ten_ban|latest|duong_dan>  -c <skld|a>  -y (khong hoi)   (khong con khoi phuc module KernelSU)
MODDIR=${0%/*}; [ "$MODDIR" = "$0" ] && MODDIR=.
. "$MODDIR/config.sh"
ROOT=${ROOT:-}                       # chi dung de test
TMPBASE=${TMPBASE:-/data/local/tmp}

BB=/data/adb/ksu/bin/busybox
[ -x "$BB" ] || BB=/data/adb/magisk/busybox
[ -x "$BB" ] || BB=""
t() { $BB "$@"; }
die() { echo "LOI: $*" >&2; exit 1; }
has() { case "$COMP" in *"$1"*) return 0;; esac; return 1; }
# Ten goi hop le (khong chua / hay ..): du lieu tu file backup khong duoc
# dung thang lam duong dan ghi bang root.
okpkg() { printf '%s' "$1" | grep -Eq '^[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z][A-Za-z0-9_]*)+$'; }
# Kiem tra archive truoc khi giai nen bang root: loai entry duong dan tuyet
# doi, chua thanh phan .., va symlink/hardlink tro ra ngoai (tuyet doi/..).
# check_tar <file> <z|''>
check_tar() {
  _f=$1; _z=$2
  t tar -t${_z}f "$_f" >/dev/null 2>&1 || die "Khong doc duoc archive: $_f"
  t tar -t${_z}f "$_f" 2>/dev/null | while IFS= read -r _e; do
    case "$_e" in
      /*|..|../*|*/..|*/../*) echo "LOI: entry archive khong an toan: $_e" >&2; exit 1 ;;
    esac
  done || die "Archive chua duong dan khong an toan: $_f"
  # Dong -tv: ky tu dau l/h = symlink/hardlink, dich nam sau " -> ".
  t tar -tv${_z}f "$_f" 2>/dev/null | while IFS= read -r _line; do
    case "$_line" in
      l*|h*)
        case "$_line" in
          *" -> "*)
            _target=${_line##* -> }
            case "$_target" in
              /*|..|../*|*/..|*/../*)
                echo "LOI: lien ket archive tro ra ngoai: $_line" >&2; exit 1 ;;
            esac
            ;;
        esac
        ;;
    esac
  done || die "Archive chua lien ket khong an toan: $_f"
}

[ -n "$ROOT" ] || [ "$(id -u)" = 0 ] || die "Can chay bang root (su)"

BAK=""; COMP=""; YES=0
while getopts "b:c:yh" o; do
  case $o in
    b) BAK=$OPTARG ;; c) COMP=$OPTARG ;; y) YES=1 ;;
    *) echo "Dung: sh restore.sh [-b ban|latest|duong_dan] [-c skld|a] [-y]"; exit 1 ;;
  esac
done

# ---- 1. Chon ban backup ----
list=$(ls -1d "$DEST"/20*.tar.gz "$DEST"/20*.tar.gz.enc "$DEST"/20*/ 2>/dev/null | sed 's#/$##' | sort)
if [ -z "$BAK" ]; then
  [ -n "$list" ] || die "Khong co ban backup nao trong $DEST"
  echo "Cac ban backup:"; i=0
  for d in $list; do
    i=$((i+1))
    echo "  $i) $(basename "$d")  [$(du -sh "$d" 2>/dev/null | cut -f1)]"
  done
  printf "Chon so (Enter = ban moi nhat): "; read -r n
  [ -n "$n" ] || n=$i
  BK=$(echo "$list" | sed -n "${n}p")
elif [ "$BAK" = latest ]; then BK=$(echo "$list" | tail -n1)
else case "$BAK" in /*) BK=$BAK ;; *) BK="$DEST/$BAK" ;; esac
  [ -e "$BK" ] || { [ -f "$BK.tar.gz" ] && BK="$BK.tar.gz"; }
fi
[ -d "$BK" ] || [ -f "$BK" ] || die "Khong tim thay ban backup: $BK"
case "$BK" in
  *.enc) die "Ban backup nay ma hoa bang mat khau: hay khoi phuc trong app OnePlus Ace3V va nhap mat khau (script dong lenh khong giai ma duoc). Chua co du lieu nao bi cham toi." ;;
esac
echo ">> Dung ban: $BK"

# ---- 2. Chon thanh phan ----
if [ -z "$COMP" ]; then
  cat <<'MENU'
Chon thanh phan can khoi phuc (go cac chu cai, a = tat ca):
  s  Script khoi dong (service.d...) + allowlist root
  k  Cai lai APK module LSPosed
  l  Config LSPosed (ap dung o lan reboot toi, truoc khi LSPosed chay)
  d  Du lieu/cau hinh cua tung module LSPosed (can da cai APK)
MENU
  printf "> "; read -r COMP
fi
[ "$COMP" = a ] && COMP=skld
[ -n "$COMP" ] || die "Chua chon gi"

# ---- 3. Giai nen ra thu muc tam ----
TMP="$TMPBASE/rootbackup_restore_$$"
mkdir -p "$TMP" || die "Khong tao duoc $TMP"
trap 'rm -rf "$TMP"' EXIT
# Ban backup dang file .tar.gz giai nen ra thu muc tam roi dung nhu thu muc
if [ -f "$BK" ]; then
  check_tar "$BK" z
  mkdir -p "$TMP/bk" && t tar -xzf "$BK" -C "$TMP/bk" || die "Giai nen $BK that bai"
  BK=$(ls -1d "$TMP/bk"/*/ 2>/dev/null | head -n1); BK=${BK%/}
  { [ -d "$BK" ] && [ ! -L "$BK" ]; } || die "File backup rong hoac sai cau truc"
fi
# archive ben trong: .tar (moi) hoac .tar.gz (ban cu)
xt() { # xt <ten-khong-duoi> <dich>
  if [ -f "$BK/$1.tar" ] && [ ! -L "$BK/$1.tar" ]; then
    check_tar "$BK/$1.tar" "" && t tar -xf "$BK/$1.tar" -C "$2"
  elif [ -f "$BK/$1.tar.gz" ] && [ ! -L "$BK/$1.tar.gz" ]; then
    check_tar "$BK/$1.tar.gz" z && t tar -xzf "$BK/$1.tar.gz" -C "$2"
  else return 2; fi
}
if has s || has l; then
  [ -f "$BK/adb_root.tar" ] || [ -f "$BK/adb_root.tar.gz" ] || die "Thieu adb_root trong ban backup"
  xt adb_root "$TMP" || die "Giai nen adb_root that bai"
fi

if [ "$YES" = 0 ]; then
  echo "Se khoi phuc: [$COMP] tu $(basename "$BK")"
  echo "Ban hien tai se duoc luu lai truoc khi ghi de."
  printf "Tiep tuc? (y/N): "; read -r ans
  case "$ans" in y|Y) ;; *) echo "Da huy."; exit 0 ;; esac
fi

# ---- 4. Luu ban hien tai (an toan) ----
P=""
has l && P="$P data/adb/lspd/config"
has s && P="$P data/adb/service.d data/adb/post-fs-data.d data/adb/boot-completed.d data/adb/ksu/.allowlist"
E=""; for p in $P; do [ -e "$ROOT/$p" ] && E="$E $p"; done
if [ -n "$E" ]; then
  mkdir -p "$DEST/pre-restore"
  SNAP="$DEST/pre-restore/$(date +%F_%H%M%S).tar.gz"
  t tar -czf "$SNAP" -C "${ROOT:-/}" $E 2>/dev/null && echo ">> Da luu trang thai hien tai: $SNAP"
fi

# ---- 5. Thuc hien ----
if has s; then
  echo ">> Khoi phuc script khoi dong + allowlist"
  for n in service.d post-fs-data.d boot-completed.d; do
    if [ -d "$TMP/data/adb/$n" ] && [ ! -L "$TMP/data/adb/$n" ]; then
      mkdir -p "$ROOT/data/adb/$n"
      cp -a "$TMP/data/adb/$n/." "$ROOT/data/adb/$n/" && echo "   + $n"
    fi
  done
  if [ -f "$TMP/data/adb/ksu/.allowlist" ] && [ ! -L "$TMP/data/adb/ksu/.allowlist" ]; then
    mkdir -p "$ROOT/data/adb/ksu"
    cp -a "$TMP/data/adb/ksu/.allowlist" "$ROOT/data/adb/ksu/.allowlist" && echo "   + ksu/.allowlist"
  fi
fi

if has k; then
  echo ">> Cai lai APK module LSPosed"
  if ! command -v pm >/dev/null 2>&1; then echo "   (khong co lenh pm, bo qua)"
  else
    for f in "$BK"/apks/*.apk; do
      [ -f "$f" ] || continue
      pkg=$(basename "$f" .apk)
      okpkg "$pkg" || { echo "   ! $pkg: ten goi khong hop le, bo qua"; continue; }
      [ -L "$f" ] && { echo "   ! $pkg: APK la symlink, bo qua"; continue; }
      if pm path "$pkg" >/dev/null 2>&1; then echo "   = $pkg (da cai, bo qua)"; continue; fi
      cp "$f" "$TMPBASE/_rb_install.apk" && chmod 644 "$TMPBASE/_rb_install.apk"
      if pm install -r "$TMPBASE/_rb_install.apk" >/dev/null 2>&1; then echo "   + $pkg"
      else echo "   ! $pkg: cai that bai (co the la APK split hoac xung dot chu ky)"; fi
      rm -f "$TMPBASE/_rb_install.apk"
    done
  fi
fi

if has l; then
  echo ">> Chuan bi config LSPosed (ap dung o lan reboot toi)"
  if [ -d "$TMP/data/adb/lspd/config" ] && [ ! -L "$TMP/data/adb/lspd/config" ]; then
    PEND="$ROOT/data/adb/rootbackup_pending"
    mkdir -p "$PEND"; rm -rf "$PEND/lspd_config"
    cp -a "$TMP/data/adb/lspd/config" "$PEND/lspd_config" && echo "   + da xep hang doi, se ap dung luc boot"
  else echo "   (ban backup khong co config LSPosed)"; fi
fi

if has d; then
  echo ">> Khoi phuc du lieu module LSPosed"
  if [ ! -f "$BK/lsposed_appdata.tar" ] && [ ! -f "$BK/lsposed_appdata.tar.gz" ]; then echo "   (ban backup khong co lsposed_appdata)"
  elif ! command -v pm >/dev/null 2>&1; then echo "   (khong co lenh pm, bo qua)"
  else
    [ -f "$BK/lsposed_modules.txt" ] || die "Thieu lsposed_modules.txt trong ban backup"
    mkdir -p "$TMP/ad"
    xt lsposed_appdata "$TMP/ad" || die "Giai nen appdata that bai"
    while read -r pkg; do
      [ -n "$pkg" ] || continue
      okpkg "$pkg" || { echo "   ! $pkg: ten goi khong hop le, bo qua"; continue; }
      if ! pm path "$pkg" >/dev/null 2>&1; then echo "   ! $pkg chua cai, bo qua"; continue; fi
      { [ -d "$TMP/ad/data/data/$pkg" ] && [ ! -L "$TMP/ad/data/data/$pkg" ]; } || continue
      { [ -d "$ROOT/data/data/$pkg" ] && [ ! -L "$ROOT/data/data/$pkg" ]; } || continue
      am force-stop "$pkg" 2>/dev/null
      uid=$(stat -c %u "$ROOT/data/data/$pkg")
      cp -a "$TMP/ad/data/data/$pkg/." "$ROOT/data/data/$pkg/"
      chown -R "$uid:$uid" "$ROOT/data/data/$pkg"
      restorecon -R "$ROOT/data/data/$pkg" 2>/dev/null
      echo "   + $pkg"
    done < "$BK/lsposed_modules.txt"
  fi
fi

echo ">> Xong. Hay REBOOT de ap dung.${E:+ Neu loi, ban cu nam trong $DEST/pre-restore/}"
