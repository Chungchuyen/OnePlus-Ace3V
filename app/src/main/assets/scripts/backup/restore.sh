#!/system/bin/sh
# Khoi phuc tu ban backup cua rootbackup. Chay bang root:
#   su -c "sh /data/adb/quick_toolbox_app/backup/restore.sh"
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
  _list=$(t tar -t${_z}f "$_f" 2>/dev/null) || die "Khong doc duoc archive: $_f"
  [ -n "$_list" ] || die "Archive rong: $_f"
  printf '%s\n' "$_list" | while IFS= read -r _e; do
    case "$_e" in
      /*|..|../*|*/..|*/../*) echo "LOI: entry archive khong an toan: $_e" >&2; exit 1 ;;
      # Ten entry chua " -> "/" link to " lam dong -tv khong phan biet
      # duoc ten voi dich lien ket (symlink dich "/evil -> innocent"
      # tung qua mat ban kiem tra cu): tu choi thang.
      *" -> "*|*" link to "*) echo "LOI: entry chua dau lien ket trong ten: $_e" >&2; exit 1 ;;
    esac
  done || die "Archive chua duong dan khong an toan: $_f"
  # Dong -tv: ky tu dau la loai file. Chi chap nhan file thuong (-),
  # thu muc (d), symlink (l), hardlink (h); device/fifo/socket
  # (c/b/p/s) va loai la deu tu choi. Dich lien ket lay sau dau phan
  # cach DAU TIEN va khong duoc chua dau phan cach nua.
  _listv=$(t tar -tv${_z}f "$_f" 2>/dev/null) || die "Khong doc duoc chi tiet archive: $_f"
  printf '%s\n' "$_listv" | while IFS= read -r _line; do
    case "$_line" in
      -*|d*) ;;
      l*)
        case "$_line" in
          *" -> "*)
            _target=${_line#* -> }
            case "$_target" in
              ''|*" -> "*|*" link to "*|/*|..|../*|*/..|*/../*)
                echo "LOI: lien ket archive tro ra ngoai: $_line" >&2; exit 1 ;;
            esac
            ;;
          *) echo "LOI: symlink khong ro dich: $_line" >&2; exit 1 ;;
        esac
        ;;
      h*)
        case "$_line" in
          *" link to "*) _target=${_line#* link to } ;;
          *" -> "*) _target=${_line#* -> } ;;
          *) echo "LOI: hardlink khong ro dich: $_line" >&2; exit 1 ;;
        esac
        case "$_target" in
          ''|*" -> "*|*" link to "*|/*|..|../*|*/..|*/../*)
            echo "LOI: hardlink archive tro ra ngoai: $_line" >&2; exit 1 ;;
        esac
        ;;
      *)
        echo "LOI: entry device/fifo/socket/loai la: $_line" >&2; exit 1 ;;
    esac
  done || die "Archive chua lien ket/loai file khong an toan: $_f"
}
# Theo doi loi tung thanh phan: co loi thi cuoi cung bao LOI + exit 1,
# khong in "Xong" gia.
FAIL=""
fail_comp() { FAIL="$FAIL $1"; echo "   ! LOI thanh phan $1: $2" >&2; }
[ -n "$ROOT" ] || [ "$(id -u)" = 0 ] || die "Can chay bang root (su)"

BAK=""; COMP=""; YES=0; VERIFY_ONLY=0
while getopts "b:c:yvh" o; do
  case $o in
    b) BAK=$OPTARG ;; c) COMP=$OPTARG ;; y) YES=1 ;; v) VERIFY_ONLY=1 ;;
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
# Chỉ chấp nhận archive file; thư mục backup cũ không có manifest nên bị từ chối.
[ -f "$BK" ] && [ ! -L "$BK" ] || die "Ban backup cu/khong phai file nen — khong co manifest SHA-256"
echo ">> Dung ban: $BK"

# ---- 2. Chon thanh phan ----
if [ "$VERIFY_ONLY" != 1 ]; then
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
fi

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
  # Manifest bắt buộc, nằm ở gốc archive. Không giải nén tiếp/chạm dữ liệu
  # thật trước khi mọi file dữ liệu được xác minh thành công.
  MANIFEST="$BK/SHA256SUMS"
  [ -f "$MANIFEST" ] && [ ! -L "$MANIFEST" ] || die "Thieu SHA256SUMS trong backup — tu choi khoi phuc ban cu/chua xac minh"
  [ -s "$MANIFEST" ] || die "Manifest SHA-256 rong"
  _manifest_count=0
  while IFS= read -r _line || [ -n "$_line" ]; do
    _expected=${_line%%  *}
    _path=${_line#*  }
    case "$_expected" in *[!0-9a-fA-F]*|'') die "Manifest SHA-256 khong hop le" ;; esac
    [ "${#_expected}" = 64 ] && [ "$_path" != "$_line" ] || die "Dong manifest SHA-256 sai dinh dang"
    case "$_path" in ./*) ;; *) die "Duong dan manifest khong an toan" ;; esac
    case "$_path" in *..*|*\\*|*' '*|*'	'*) die "Duong dan manifest khong an toan: $_path" ;; esac
    _file="$BK/$_path"
    [ -f "$_file" ] && [ ! -L "$_file" ] || die "Thieu file/loai file khong hop le trong manifest: $_path"
    _actual=$(sha256sum "$_file" 2>/dev/null | awk '{print $1}')
    [ -n "$_actual" ] || _actual=$(toybox sha256sum "$_file" 2>/dev/null | awk '{print $1}')
    [ "$_actual" = "$_expected" ] || die "SHA-256 khong khop: $_path"
    _manifest_count=$((_manifest_count + 1))
  done < "$MANIFEST"
  _file_count=$(find "$BK" -type f ! -name SHA256SUMS 2>/dev/null | wc -l | tr -d ' ')
  [ "$_file_count" = "$_manifest_count" ] || die "Manifest khong bao phu day du file backup"
  _links=$(find "$BK" -type l 2>/dev/null)
  [ -z "$_links" ] || die "Backup chua symlink — tu choi khoi phuc"
  echo "OK: SHA-256 manifest hop le ($_manifest_count file)"
  [ "$VERIFY_ONLY" = 1 ] && exit 0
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
# Kiem tra + giai nen san lsposed_appdata ra thu muc tam TRUOC moi ghi
# de du lieu that: archive appdata doc/hong phai bi tu choi khi s/k/l
# con chua cham vao may (truoc day kiem o muc d, sau khi s/k/l da ghi de).
APPDATA_OK=0
if has d; then
  if [ -f "$BK/lsposed_appdata.tar" ] || [ -f "$BK/lsposed_appdata.tar.gz" ]; then
    [ -f "$BK/lsposed_modules.txt" ] || die "Thieu lsposed_modules.txt trong ban backup"
    mkdir -p "$TMP/ad"
    xt lsposed_appdata "$TMP/ad" || die "Giai nen appdata that bai (chua ghi de gi)"
    APPDATA_OK=1
  fi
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
  _s_any=0
  for n in service.d post-fs-data.d boot-completed.d; do
    if [ -d "$TMP/data/adb/$n" ] && [ ! -L "$TMP/data/adb/$n" ]; then
      _s_any=1
      mkdir -p "$ROOT/data/adb/$n"
      if cp -a "$TMP/data/adb/$n/." "$ROOT/data/adb/$n/"; then echo "   + $n"
      else fail_comp s "chep $n that bai"; fi
    fi
  done
  if [ -f "$TMP/data/adb/ksu/.allowlist" ] && [ ! -L "$TMP/data/adb/ksu/.allowlist" ]; then
    _s_any=1
    mkdir -p "$ROOT/data/adb/ksu"
    if cp -a "$TMP/data/adb/ksu/.allowlist" "$ROOT/data/adb/ksu/.allowlist"; then echo "   + ksu/.allowlist"
    else fail_comp s "chep ksu/.allowlist that bai"; fi
  fi
  [ "$_s_any" = 1 ] || fail_comp s "ban backup khong co script khoi dong/allowlist nao"
fi

if has k; then
  echo ">> Cai lai APK module LSPosed"
  if ! command -v pm >/dev/null 2>&1; then fail_comp k "khong co lenh pm"
  else
    for f in "$BK"/apks/*.apk; do
      [ -f "$f" ] || continue
      pkg=$(basename "$f" .apk)
      okpkg "$pkg" || { fail_comp k "$pkg: ten goi khong hop le"; continue; }
      [ -L "$f" ] && { fail_comp k "$pkg: APK la symlink"; continue; }
      if pm path "$pkg" >/dev/null 2>&1; then echo "   = $pkg (da cai, bo qua)"; continue; fi
      cp "$f" "$TMPBASE/_rb_install.apk" && chmod 644 "$TMPBASE/_rb_install.apk"
      if pm install -r "$TMPBASE/_rb_install.apk" >/dev/null 2>&1; then echo "   + $pkg"
      else fail_comp k "$pkg: cai that bai (co the la APK split hoac xung dot chu ky)"; fi
      rm -f "$TMPBASE/_rb_install.apk"
    done
  fi
fi

if has l; then
  echo ">> Chuan bi config LSPosed (ap dung o lan reboot toi)"
  if [ -d "$TMP/data/adb/lspd/config" ] && [ ! -L "$TMP/data/adb/lspd/config" ]; then
    PEND="$ROOT/data/adb/rootbackup_pending"
    mkdir -p "$PEND"; rm -rf "$PEND/lspd_config"
    if cp -a "$TMP/data/adb/lspd/config" "$PEND/lspd_config"; then
      echo "   + da xep hang doi, se ap dung luc boot"
    else
      fail_comp l "xep hang doi config LSPosed that bai"
    fi
    # Hang doi chi duoc ap dung neu module Boot Helper ton tai va khong
    # bi disable: thieu thi tu cai tu script cung goi (an toan: dung
    # post-fs-data.sh cua app), bi disable/remove thi bao ro va khong
    # tu bat lai lua chon cua nguoi dung.
    BH="$ROOT/data/adb/modules/quick_toolbox_boot"
    if [ -f "$BH/disable" ] || [ -f "$BH/remove" ]; then
      fail_comp l "Boot Helper dang bi tat/xoa (disable/remove) - config da xep hang doi nhung se KHONG ap dung luc boot; hay bat lai Boot Helper trong Companion/KernelSU roi reboot"
    elif [ -f "$BH/post-fs-data.sh" ] && [ -f "$BH/module.prop" ]; then
      echo "   + Boot Helper san sang"
    elif [ -f "$MODDIR/../boot/post-fs-data.sh" ] && [ -d "$ROOT/data/adb/modules" ]; then
      if mkdir -p "$BH" && cp "$MODDIR/../boot/post-fs-data.sh" "$BH/post-fs-data.sh" && chmod 755 "$BH/post-fs-data.sh"; then
        _v=$(sed -n 's/^version=//p' "$MODDIR/../module.prop" 2>/dev/null | head -n1)
        _vc=$(sed -n 's/^versionCode=//p' "$MODDIR/../module.prop" 2>/dev/null | head -n1)
        case "$_vc" in ''|*[!0-9]*) _vc=1 ;; esac
        [ -n "$_v" ] || _v=v0
        printf 'id=quick_toolbox_boot\nname=OnePlus Ace3V - Boot Helper\nversion=%s\nversionCode=%s\nauthor=Nguyen Chung\ndescription=Ap dung cau hinh LSPosed da khoi phuc khi khoi dong (post-fs-data).\n' "$_v" "$_vc" > "$BH/module.prop"
        rm -f "$BH/disable" "$BH/remove"
        echo "   + da tu cai Boot Helper (thieu truoc do)"
      else
        fail_comp l "khong tu cai duoc Boot Helper - config se khong ap dung luc boot"
      fi
    else
      fail_comp l "thieu Boot Helper va khong tu cai duoc (khong co thu muc modules/script nguon) - hay mo app OnePlus Ace3V de cai Boot Helper roi reboot"
    fi
  else fail_comp l "ban backup khong co config LSPosed"; fi
fi

if has d; then
  echo ">> Khoi phuc du lieu module LSPosed"
  if [ "$APPDATA_OK" != 1 ]; then fail_comp d "ban backup khong co lsposed_appdata"
  elif ! command -v pm >/dev/null 2>&1; then fail_comp d "khong co lenh pm"
  else
    while read -r pkg; do
      [ -n "$pkg" ] || continue
      okpkg "$pkg" || { fail_comp d "$pkg: ten goi khong hop le"; continue; }
      # Bao ve chinh Toolbox, ke ca backup cu co ten package nay.
      # Khong force-stop hoac ghi de data cua app dang thuc hien restore.
      [ "$pkg" = "com.oneplus.ace3v" ] && { echo "   = $pkg (bo qua data cua Toolbox)"; continue; }
      if ! pm path "$pkg" >/dev/null 2>&1; then fail_comp d "$pkg chua cai (khoi phuc k truoc)"; continue; fi
      { [ -d "$TMP/ad/data/data/$pkg" ] && [ ! -L "$TMP/ad/data/data/$pkg" ]; } || { fail_comp d "$pkg: ban backup khong co du lieu"; continue; }
      { [ -d "$ROOT/data/data/$pkg" ] && [ ! -L "$ROOT/data/data/$pkg" ]; } || { fail_comp d "$pkg: khong co thu muc du lieu tren may"; continue; }
      am force-stop "$pkg" 2>/dev/null
      uid=$(stat -c %u "$ROOT/data/data/$pkg")
      if cp -a "$TMP/ad/data/data/$pkg/." "$ROOT/data/data/$pkg/" && chown -R "$uid:$uid" "$ROOT/data/data/$pkg"; then
        restorecon -R "$ROOT/data/data/$pkg" 2>/dev/null
        echo "   + $pkg"
      else
        fail_comp d "$pkg: chep/chown du lieu that bai"
      fi
    done < "$BK/lsposed_modules.txt"
  fi
fi

if [ -n "$FAIL" ]; then
  echo "LOI: khoi phuc loi thanh phan:$FAIL. Cac thanh phan con lai da ap dung; hay xem dong ! o tren.${E:+ Ban cu nam trong $DEST/pre-restore/}" >&2
  exit 1
fi
echo ">> Xong. Hay REBOOT de ap dung.${E:+ Neu loi, ban cu nam trong $DEST/pre-restore/}"
