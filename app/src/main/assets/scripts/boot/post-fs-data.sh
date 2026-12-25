#!/system/bin/sh
# Ap dung config LSPosed da duoc restore.sh xep hang doi, TRUOC khi LSPosed khoi dong.
# Chep vao thu muc tam canh dich truoc, thanh cong moi doi cho; giu ban cu
# toi khi doi xong de loi giua chung khong lam mat config hien tai (rollback),
# va chi xoa hang doi khi da ap dung thanh cong (boot sau thu lai neu loi).
ROOT=${ROOT:-}
P="$ROOT/data/adb/rootbackup_pending"
[ -d "$P/lspd_config" ] || exit 0
[ -L "$P/lspd_config" ] && exit 0
LSPD="$ROOT/data/adb/lspd"
mkdir -p "$LSPD" || exit 0
TMP="$LSPD/.config.tmp.$$"
OLD="$LSPD/.config.old.$$"
rm -rf "$TMP" "$OLD"
if ! cp -a "$P/lspd_config" "$TMP"; then
  rm -rf "$TMP"
  exit 0
fi
# Doi cho: ban cu -> OLD, ban tam -> config; loi o buoc hai thi tra ban cu lai.
if [ -e "$LSPD/config" ] && ! mv "$LSPD/config" "$OLD"; then
  rm -rf "$TMP"
  exit 0
fi
if ! mv "$TMP" "$LSPD/config"; then
  [ -e "$OLD" ] && mv "$OLD" "$LSPD/config"
  rm -rf "$TMP"
  exit 0
fi
rm -rf "$OLD" "$P/lspd_config"
restorecon -R "$LSPD" 2>/dev/null
exit 0
