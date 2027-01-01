#!/bin/sh
# Test sao lưu/khôi phục 3 loại ở mức script (chạy trên CI + máy dev):
#  - AppBackup tb.sh: round-trip data, snapshot một phần không có meta.txt,
#    archive độc (cache/lib/root symlink/symlink ' -> '/fifo) bị từ chối
#    trước khi đụng dữ liệu, fix_owner sửa thư mục gốc.
#  - Module backup/restore.sh: kiểm toàn archive trước ghi đè, lỗi thành
#    phần exit thật, Boot Helper thiếu tự cài / bị disable báo rõ,
#    backup lỗi không xoay vòng xoá bản cũ tốt.
# Chạy: sh tools/test-backup-scripts.sh
set -u
REPO=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
SCRIPTS="$REPO/app/src/main/assets/scripts"
TMP=$(mktemp -d)
trap 'rm -rf "$TMP"' EXIT
FAIL=0
ok() { echo "ok - $1"; }
bad() { echo "FAIL - $1"; FAIL=1; }
expect() { # expect <mô tả> <0|1 mong đợi> <mã thật>
  if [ "$2" = "$3" ]; then ok "$1"; else bad "$1 (mong $2, thật $3)"; fi
}

# ---- stub lệnh Android ----
BIN="$TMP/bin"; mkdir -p "$BIN"
cat > "$BIN/pm" <<'EOF'
#!/bin/sh
case "$1 $2" in
  "path com.example.app") echo "package:$FAKE_APK"; exit 0 ;;
  "path "*) [ -d "$FAKE_DATA/$2" ] && { echo "package:$FAKE_APK"; exit 0; }; exit 1 ;;
  "list packages") exit 0 ;;
esac
exit 0
EOF
cat > "$BIN/am" <<EOF
#!/bin/sh
echo "\$*" >> "$TMP/am.log"
exit 0
EOF
printf '#!/bin/sh\necho "versionName=1.0"; echo "versionCode=1"; echo "userId=10123"\n' > "$BIN/dumpsys"
printf '#!/bin/sh\necho 34\n' > "$BIN/getprop"
printf '#!/bin/sh\nexit 0\n' > "$BIN/restorecon"
printf '#!/bin/sh\nexit 0\n' > "$BIN/chcon"
cat > "$BIN/chown" <<EOF
#!/bin/sh
echo "chown \$*" >> "$TMP/chown.log"
# Lỗi giữa chừng một lần ở ext_data để test rollback khôi phục dữ liệu.
if [ -f "$TMP/fail_chown_once" ]; then
  case "\$*" in *"/ext/com.example.app"*)
    rm -f "$TMP/fail_chown_once"; exit 1 ;;
  esac
fi
exit 0
EOF
printf '#!/bin/sh\nexec /usr/bin/stat "$@"\n' > "$BIN/stat"
chmod +x "$BIN"/*
export PATH="$BIN:$PATH"

# ================= AppBackup (tb.sh) =================
AB="$TMP/ab"; CE="$TMP/ce"; DE="$TMP/de"; EXT="$TMP/ext"
mkdir -p "$AB" "$CE/com.example.app/files" "$CE/com.example.app/cache" \
  "$DE/com.example.app" "$EXT/com.example.app"
echo "du-lieu-goc" > "$CE/com.example.app/files/data.txt"
echo "cache" > "$CE/com.example.app/cache/c.txt"
echo "apk" > "$TMP/base.apk"
export FAKE_APK="$TMP/base.apk" FAKE_DATA="$CE"
tb() {
  TB_CONF="$TMP/conf" TB_AB_ROOT="$AB" TB_D_CE="$CE" TB_D_DE="$DE" \
  TB_D_EXT="$EXT" TB_D_OBB="$TMP/obb" TB_D_MED="$TMP/med" \
  TB_MEDIA0="$TMP/media0" TB_SYS="$BIN" TB_NSDONE=1 \
  sh "$SCRIPTS/tb.sh" "$@"
}
mkdir -p "$TMP/conf" "$TMP/obb" "$TMP/med" "$TMP/media0/Android"

out=$(tb ab do com.example.app data 0 2>&1); rc=$?
expect "ab do data thành công" 0 "$rc"
ts=$(echo "$out" | sed -n 's/.*-> \([0-9_]*\).*/\1/p')
[ -f "$AB/com.example.app/$ts/meta.txt" ] && ok "snapshot đủ có meta.txt" || bad "snapshot đủ có meta.txt"
tar -tzf "$AB/com.example.app/$ts/data.tar.gz" | grep -q "cache" \
  && bad "archive không chứa cache" || ok "archive không chứa cache"

echo "da-sua" > "$CE/com.example.app/files/data.txt"
: > "$TMP/chown.log"
out=$(tb ab restore com.example.app "$ts" data 2>&1); rc=$?
expect "ab restore data round-trip" 0 "$rc"
[ "$(cat "$CE/com.example.app/files/data.txt")" = "du-lieu-goc" ] \
  && ok "dữ liệu khôi phục đúng nội dung gốc" || bad "dữ liệu khôi phục đúng nội dung gốc"
grep -q "chown [0-9]*:[0-9]* $CE/com.example.app\$" "$TMP/chown.log" \
  && ok "fix_owner sửa cả thư mục gốc" || bad "fix_owner sửa cả thư mục gốc"

# Snapshot một phần: symlink tuyệt đối trong data -> pack check_arch lỗi
ln -s /etc/passwd "$CE/com.example.app/files/abs_link"
sleep 1
out=$(tb ab do com.example.app full 0 2>&1); rc=$?
expect "sao lưu không khôi phục được báo lỗi ngay" 1 "$rc"
ts2=$(ls "$AB/com.example.app" | grep -v "^$ts\$" | head -n1)
if [ -n "$ts2" ] && [ -f "$AB/com.example.app/$ts2/meta.partial.txt" ] \
   && [ ! -f "$AB/com.example.app/$ts2/meta.txt" ]; then
  ok "snapshot một phần chỉ có meta.partial.txt"
else bad "snapshot một phần chỉ có meta.partial.txt"; fi
tb ab snaps com.example.app | grep -q "$ts2" \
  && bad "snapshot một phần không hiện trong danh sách" \
  || ok "snapshot một phần không hiện trong danh sách"
rm -f "$CE/com.example.app/files/abs_link"

# Archive độc: khôi phục phải từ chối, dữ liệu hiện tại nguyên vẹn
python3 - "$AB/com.example.app" <<'PY'
import io, os, sys, tarfile
base = sys.argv[1]
def make(ts, entries):
    d = os.path.join(base, ts); os.makedirs(d)
    with open(os.path.join(d, "meta.txt"), "w") as f:
        f.write("pkg=com.example.app\nmode=data\nversion_code=1\n")
    with tarfile.open(os.path.join(d, "data.tar.gz"), "w:gz") as t:
        for name, kind, target in entries:
            ti = tarfile.TarInfo(name)
            if kind == "file":
                data = b"doc"; ti.size = len(data)
                t.addfile(ti, io.BytesIO(data))
            elif kind == "dir":
                ti.type = tarfile.DIRTYPE; t.addfile(ti)
            elif kind == "sym":
                ti.type = tarfile.SYMTYPE; ti.linkname = target; t.addfile(ti)
            elif kind == "hard":
                ti.type = tarfile.LNKTYPE; ti.linkname = target; t.addfile(ti)
            elif kind == "fifo":
                ti.type = tarfile.FIFOTYPE; t.addfile(ti)
            elif kind == "chr":
                ti.type = tarfile.CHRTYPE; ti.devmajor = 1; ti.devminor = 3
                t.addfile(ti)
pkg = "com.example.app"
make("20990101_000001", [(f"{pkg}/cache/x", "file", None)])
make("20990101_000002", [(f"{pkg}/lib/x.so", "file", None)])
make("20990101_000003", [(pkg, "sym", "/etc")])
make("20990101_000004", [(f"{pkg}/link", "sym", "/evil -> innocent")])
make("20990101_000005", [(f"{pkg}/pipe", "fifo", None)])
make("20990101_000006", [(f"{pkg}/dev", "chr", None)])
make("20990101_000007", [(f"{pkg}/hard", "hard", "/etc/passwd")])
make("20990101_000008", [(f"{pkg}/no_backup/x", "file", None)])
make("20990101_000009", [(f"{pkg}/code_cache/x", "file", None)])
make("20990101_000010", [(f"{pkg}/.ota/x", "file", None)])
PY
for n in 1 2 3 4 5 6 7 8 9 10; do
  hts=$(printf '20990101_0000%02d' "$n")
  out=$(tb ab restore com.example.app "$hts" data 2>&1); rc=$?
  expect "archive độc $hts bị từ chối" 1 "$rc"
done
[ "$(cat "$CE/com.example.app/files/data.txt")" = "du-lieu-goc" ] \
  && ok "dữ liệu nguyên vẹn sau archive độc" || bad "dữ liệu nguyên vẹn sau archive độc"

# Rollback đầy đủ: ce khôi phục xong, ext lỗi giữa chừng (chown) ->
# cả ce lẫn ext quay lại trạng thái trước khôi phục, cache giữ nguyên.
mkdir -p "$EXT/com.example.app/files" "$AB/com.example.app/20990303_000000" \
  "$TMP/stage-ce/com.example.app/files" "$TMP/stage-ext/com.example.app/files"
echo "truoc-khoi-phuc" > "$CE/com.example.app/files/data.txt"
echo "ext-cu" > "$EXT/com.example.app/files/ext.txt"
echo "them-truoc" > "$EXT/com.example.app/files/extra.txt"
echo "moi" > "$TMP/stage-ce/com.example.app/files/data.txt"
echo "ext-moi" > "$TMP/stage-ext/com.example.app/files/ext.txt"
tar -czf "$AB/com.example.app/20990303_000000/data.tar.gz" -C "$TMP/stage-ce" com.example.app
tar -czf "$AB/com.example.app/20990303_000000/ext_data.tar.gz" -C "$TMP/stage-ext" com.example.app
printf 'pkg=com.example.app\nmode=data\nversion_code=1\n' \
  > "$AB/com.example.app/20990303_000000/meta.txt"
: > "$TMP/fail_chown_once"
out=$(tb ab restore com.example.app 20990303_000000 data 2>&1); rc=$?
expect "khôi phục lỗi giữa chừng báo lỗi" 1 "$rc"
echo "$out" | grep -q "đã quay lại trạng thái cũ" \
  && ok "báo đã rollback trạng thái cũ" || bad "báo đã rollback trạng thái cũ ($out)"
[ "$(cat "$CE/com.example.app/files/data.txt")" = "truoc-khoi-phuc" ] \
  && ok "rollback trả dữ liệu ce cũ" || bad "rollback trả dữ liệu ce cũ"
[ "$(cat "$EXT/com.example.app/files/ext.txt")" = "ext-cu" ] \
  && [ "$(cat "$EXT/com.example.app/files/extra.txt")" = "them-truoc" ] \
  && ok "rollback trả ext cũ kể cả file thêm trước" \
  || bad "rollback trả ext cũ kể cả file thêm trước"
[ "$(cat "$CE/com.example.app/cache/c.txt")" = "cache" ] \
  && ok "rollback giữ cache như cũ" || bad "rollback giữ cache như cũ"
ls -d "$AB"/.rollback-* >/dev/null 2>&1 \
  && bad "rollback xong xoá bản chụp tạm" || ok "rollback xong xoá bản chụp tạm"
# Khôi phục lại không lỗi: thay thế toàn bộ, file extra cũ không sống lại.
out=$(tb ab restore com.example.app 20990303_000000 data 2>&1); rc=$?
expect "khôi phục lại sau rollback thành công" 0 "$rc"
[ "$(cat "$CE/com.example.app/files/data.txt")" = "moi" ] \
  && [ "$(cat "$EXT/com.example.app/files/ext.txt")" = "ext-moi" ] \
  && [ ! -e "$EXT/com.example.app/files/extra.txt" ] \
  && ok "khôi phục thay thế toàn bộ ce+ext" || bad "khôi phục thay thế toàn bộ ce+ext"
ls -d "$AB"/.rollback-* >/dev/null 2>&1 \
  && bad "khôi phục xong xoá bản chụp rollback" || ok "khôi phục xong xoá bản chụp rollback"

# Mã hoá lỗi: xoá bản trần, giữ .enc
mkdir -p "$AB/com.example.app/20990202_000000"
echo x > "$AB/com.example.app/20990202_000000/meta.txt"
echo enc > "$AB/com.example.app/20990202_000000.enc"
out=$(tb ab enc-rm-plain com.example.app 20990202_000000 2>&1); rc=$?
expect "ab enc-rm-plain" 0 "$rc"
[ ! -e "$AB/com.example.app/20990202_000000" ] && [ -f "$AB/com.example.app/20990202_000000.enc" ] \
  && ok "xoá bản trần giữ bản mã hoá" || bad "xoá bản trần giữ bản mã hoá"

# ================= Module backup/restore =================
MOD="$TMP/mod"; mkdir -p "$MOD/backup" "$MOD/boot"
cp "$SCRIPTS/backup/backup.sh" "$SCRIPTS/backup/restore.sh" "$MOD/backup/"
cp "$SCRIPTS/boot/post-fs-data.sh" "$MOD/boot/"
cp "$SCRIPTS/module.prop" "$MOD/module.prop"
DEST="$TMP/rootbackup"; ROOTD="$TMP/rootfs"; mkdir -p "$DEST" "$ROOTD/data/adb/modules"
sed -e "s|^DEST=.*|DEST=$DEST|" -e "s|^NOTIFY=.*|NOTIFY=0|" \
  "$SCRIPTS/backup/config.sh" > "$MOD/backup/config.sh"
export FAKE_DATA="$ROOTD/data/data"
mkdir -p "$ROOTD/data/data"

# Dựng bản backup module hợp lệ
python3 - "$DEST" <<'PY'
import io, os, sys, tarfile
dest = sys.argv[1]
def tar_bytes(entries):
    buf = io.BytesIO()
    with tarfile.open(fileobj=buf, mode="w") as t:
        for name, data in entries:
            ti = tarfile.TarInfo(name); ti.size = len(data)
            t.addfile(ti, io.BytesIO(data))
    return buf.getvalue()
adb = tar_bytes([
    ("data/adb/service.d/10-test.sh", b"echo hi\n"),
    ("data/adb/lspd/config/modules_config.db", b"db"),
])
appdata = tar_bytes([
    ("data/data/com.example.app/files/x.txt", b"x"),
    ("data/data/com.oneplus.ace3v/files/settings.xml", b"old-toolbox-settings"),
])
stamp = "2026-01-01_000000"
with tarfile.open(os.path.join(dest, stamp + ".tar.gz"), "w:gz") as t:
    for name, data in [(f"{stamp}/adb_root.tar", adb),
                       (f"{stamp}/lsposed_appdata.tar", appdata),
                       (f"{stamp}/lsposed_modules.txt", b"com.example.app\ncom.oneplus.ace3v\n")]:
        ti = tarfile.TarInfo(name); ti.size = len(data)
        t.addfile(ti, io.BytesIO(data))
# Bản có appdata độc (symlink đích chứa ' -> ') + s hợp lệ
bad_app = io.BytesIO()
with tarfile.open(fileobj=bad_app, mode="w") as t:
    ti = tarfile.TarInfo("data/data/com.example.app/link")
    ti.type = tarfile.SYMTYPE; ti.linkname = "/evil -> innocent"
    t.addfile(ti)
stamp2 = "2026-01-02_000000"
with tarfile.open(os.path.join(dest, stamp2 + ".tar.gz"), "w:gz") as t:
    for name, data in [(f"{stamp2}/adb_root.tar", adb),
                       (f"{stamp2}/lsposed_appdata.tar", bad_app.getvalue()),
                       (f"{stamp2}/lsposed_modules.txt", b"com.example.app\n")]:
        ti = tarfile.TarInfo(name); ti.size = len(data)
        t.addfile(ti, io.BytesIO(data))
# Bản thiếu config LSPosed
adb2 = tar_bytes([("data/adb/service.d/10-test.sh", b"echo hi\n")])
stamp3 = "2026-01-03_000000"
with tarfile.open(os.path.join(dest, stamp3 + ".tar.gz"), "w:gz") as t:
    ti = tarfile.TarInfo(f"{stamp3}/adb_root.tar"); ti.size = len(adb2)
    t.addfile(ti, io.BytesIO(adb2))
# Thêm manifest SHA-256 bên trong từng archive fixture.
import hashlib
for filename in os.listdir(dest):
    if filename.endswith(".tar.gz"):
        path = os.path.join(dest, filename)
        with tarfile.open(path, "r:gz") as src:
            members = [(m.name, src.extractfile(m).read()) for m in src.getmembers() if m.isfile()]
        stamp = filename[:-7]
        manifest = "".join(f"{hashlib.sha256(data).hexdigest()}  ./{name[len(stamp)+1:]}\n"
                           for name, data in members)
        tmp_path = path + ".new"
        with tarfile.open(tmp_path, "w:gz") as out:
            for name, data in members:
                ti = tarfile.TarInfo(name); ti.size = len(data)
                out.addfile(ti, io.BytesIO(data))
            data = manifest.encode()
            ti = tarfile.TarInfo(f"{stamp}/SHA256SUMS"); ti.size = len(data)
            out.addfile(ti, io.BytesIO(data))
        os.replace(tmp_path, path)
PY

restore() { ROOT="$ROOTD" TMPBASE="$TMP" sh "$MOD/backup/restore.sh" "$@"; }

out=$(restore -b 2026-01-01_000000 -c s -y 2>&1); rc=$?
expect "restore s hợp lệ" 0 "$rc"
[ -f "$ROOTD/data/adb/service.d/10-test.sh" ] \
  && ok "script khởi động đã khôi phục" || bad "script khởi động đã khôi phục"

# Chế độ chỉ kiểm tra manifest không được ghi dữ liệu.
out=$(restore -b 2026-01-01_000000 -v 2>&1); rc=$?
expect "verify-only manifest hợp lệ" 0 "$rc"
echo "$out" | grep -q "SHA-256 manifest hop le" \
  && ok "verify-only báo manifest hợp lệ" || bad "verify-only báo manifest hợp lệ"

# Archive bị sửa: manifest bên trong phải phát hiện sai lệch trước khi ghi đè.
cp "$DEST/2026-01-01_000000.tar.gz" "$DEST/2026-01-04_000000.tar.gz"
python3 - "$DEST/2026-01-04_000000.tar.gz" <<'PY'
import sys, tarfile, io
p=sys.argv[1]
with tarfile.open(p, "r:gz") as src:
    members=[(m.name, src.extractfile(m).read()) for m in src.getmembers() if m.isfile()]
with tarfile.open(p+".new", "w:gz") as out:
    for name,data in members:
        if name.endswith("adb_root.tar"): data += b"tamper"
        ti=tarfile.TarInfo(name); ti.size=len(data); out.addfile(ti,io.BytesIO(data))
import os; os.replace(p+".new",p)
PY
echo "ban-cu" > "$ROOTD/data/adb/service.d/10-test.sh"
out=$(restore -b 2026-01-04_000000 -c s -y 2>&1); rc=$?
expect "restore archive sai SHA-256 bị chặn" 1 "$rc"
[ "$(cat "$ROOTD/data/adb/service.d/10-test.sh")" = "ban-cu" ] \
  && ok "SHA-256 sai không ghi đè dữ liệu hiện tại" || bad "SHA-256 sai không ghi đè dữ liệu hiện tại"
rm -f "$DEST/2026-01-04_000000.tar.gz"

# Archive appdata độc: s không được ghi đè trước khi kiểm appdata
echo "ban-cu" > "$ROOTD/data/adb/service.d/10-test.sh"
out=$(restore -b 2026-01-02_000000 -c sd -y 2>&1); rc=$?
expect "appdata độc bị từ chối" 1 "$rc"
[ "$(cat "$ROOTD/data/adb/service.d/10-test.sh")" = "ban-cu" ] \
  && ok "kiểm toàn archive trước mọi ghi đè" || bad "kiểm toàn archive trước mọi ghi đè"


# Restore data: khong duoc force-stop hay ghi de data cua chinh Toolbox,
# nhung van phai khoi phuc data cua module khac trong cung backup.
mkdir -p "$ROOTD/data/data/com.example.app/files" "$ROOTD/data/data/com.oneplus.ace3v/files"
echo "data-cu" > "$ROOTD/data/data/com.example.app/files/x.txt"
echo "toolbox-hien-tai" > "$ROOTD/data/data/com.oneplus.ace3v/files/settings.xml"
: > "$TMP/am.log"
out=$(restore -b 2026-01-01_000000 -c d -y 2>&1); rc=$?
expect "restore d bo qua data Toolbox" 0 "$rc"
[ "$(cat "$ROOTD/data/data/com.example.app/files/x.txt")" = "x" ] \
  && ok "data module khac van duoc khoi phuc" || bad "data module khac van duoc khoi phuc"
[ "$(cat "$ROOTD/data/data/com.oneplus.ace3v/files/settings.xml")" = "toolbox-hien-tai" ] \
  && ok "data Toolbox duoc giu nguyen" || bad "data Toolbox duoc giu nguyen"
if grep -q '^force-stop com.oneplus.ace3v$' "$TMP/am.log"; then
  bad "khong force-stop Toolbox"
else
  ok "khong force-stop Toolbox"
fi

out=$(restore -b 2026-01-03_000000 -c l -y 2>&1); rc=$?
expect "restore l thiếu config exit lỗi" 1 "$rc"
echo "$out" | grep -q ">> Xong" && bad "không in Xong giả" || ok "không in Xong giả"

# Boot Helper thiếu -> tự cài + xếp hàng đợi
out=$(restore -b 2026-01-01_000000 -c l -y 2>&1); rc=$?
expect "restore l tự cài Boot Helper" 0 "$rc"
[ -f "$ROOTD/data/adb/modules/quick_toolbox_boot/post-fs-data.sh" ] \
  && [ -f "$ROOTD/data/adb/rootbackup_pending/lspd_config/modules_config.db" ] \
  && ok "Boot Helper + hàng đợi config sẵn sàng" \
  || bad "Boot Helper + hàng đợi config sẵn sàng"

# Boot Helper bị disable -> báo rõ, exit lỗi
touch "$ROOTD/data/adb/modules/quick_toolbox_boot/disable"
out=$(restore -b 2026-01-01_000000 -c l -y 2>&1); rc=$?
expect "Boot Helper disable exit lỗi" 1 "$rc"
echo "$out" | grep -q "Boot Helper" && ok "báo rõ Boot Helper bị tắt" || bad "báo rõ Boot Helper bị tắt"
rm -f "$ROOTD/data/adb/modules/quick_toolbox_boot/disable"

# backup.sh: lỗi không xoay vòng xoá bản cũ tốt
mkdir -p "$ROOTD/data/adb/lspd/config"
echo db > "$ROOTD/data/adb/lspd/config/modules_config.db"
echo old1 > "$DEST/2020-01-01_000000.tar.gz"
echo old2 > "$DEST/2020-01-02_000000.tar.gz"
# ROOT rỗng -> không có thành phần root nào -> backup lỗi
mkdir -p "$TMP/emptyroot"
ROOT="$TMP/emptyroot" sh "$MOD/backup/backup.sh" >/dev/null 2>&1; rc=$?
expect "backup thiếu thành phần exit lỗi" 1 "$rc"
[ -f "$DEST/2020-01-01_000000.tar.gz" ] && [ -f "$DEST/2020-01-02_000000.tar.gz" ] \
  && ok "backup lỗi không xoá bản cũ tốt" || bad "backup lỗi không xoá bản cũ tốt"
ls "$DEST"/*.partial >/dev/null 2>&1 \
  && ok "bản backup lỗi đánh dấu .partial" || bad "bản backup lỗi đánh dấu .partial"

# backup thành công: tạo .tar.gz đọc được + xoay vòng giữ KEEP=2
rm -rf "$DEST"/*.partial "$DEST"/2026-*.tar.gz
ROOT="$ROOTD" sh "$MOD/backup/backup.sh" >/dev/null 2>&1; rc=$?
expect "backup module thành công" 0 "$rc"
n=$(ls "$DEST"/20*.tar.gz 2>/dev/null | wc -l)
[ "$n" = 2 ] && ok "xoay vòng giữ đúng KEEP=2" || bad "xoay vòng giữ đúng KEEP=2 (n=$n)"
latest=$(ls -1 "$DEST"/20*.tar.gz | sort | tail -n1)
tar -xOf "$latest" "$(basename "$latest" .tar.gz)/SHA256SUMS" 2>/dev/null | grep -q '^[0-9a-fA-F]\{64\}  ' \
  && ok "backup mới chứa manifest SHA-256" || bad "backup mới chứa manifest SHA-256"

if [ "$FAIL" = 0 ]; then echo "TẤT CẢ TEST SCRIPT ĐẠT"; else echo "CÓ TEST SCRIPT HỎNG"; fi
exit "$FAIL"
 "$TMP/am.log" \
  && bad "khong force-stop Toolbox" || ok "khong force-stop Toolbox"

# Lỗi thành phần: thiếu config LSPosed -> exit 1, không 'Xong' giả
out=$(restore -b 2026-01-03_000000 -c l -y 2>&1); rc=$?
expect "restore l thiếu config exit lỗi" 1 "$rc"
echo "$out" | grep -q ">> Xong" && bad "không in Xong giả" || ok "không in Xong giả"

# Boot Helper thiếu -> tự cài + xếp hàng đợi
out=$(restore -b 2026-01-01_000000 -c l -y 2>&1); rc=$?
expect "restore l tự cài Boot Helper" 0 "$rc"
[ -f "$ROOTD/data/adb/modules/quick_toolbox_boot/post-fs-data.sh" ] \
  && [ -f "$ROOTD/data/adb/rootbackup_pending/lspd_config/modules_config.db" ] \
  && ok "Boot Helper + hàng đợi config sẵn sàng" \
  || bad "Boot Helper + hàng đợi config sẵn sàng"

# Boot Helper bị disable -> báo rõ, exit lỗi
touch "$ROOTD/data/adb/modules/quick_toolbox_boot/disable"
out=$(restore -b 2026-01-01_000000 -c l -y 2>&1); rc=$?
expect "Boot Helper disable exit lỗi" 1 "$rc"
echo "$out" | grep -q "Boot Helper" && ok "báo rõ Boot Helper bị tắt" || bad "báo rõ Boot Helper bị tắt"
rm -f "$ROOTD/data/adb/modules/quick_toolbox_boot/disable"

# backup.sh: lỗi không xoay vòng xoá bản cũ tốt
mkdir -p "$ROOTD/data/adb/lspd/config"
echo db > "$ROOTD/data/adb/lspd/config/modules_config.db"
echo old1 > "$DEST/2020-01-01_000000.tar.gz"
echo old2 > "$DEST/2020-01-02_000000.tar.gz"
# ROOT rỗng -> không có thành phần root nào -> backup lỗi
mkdir -p "$TMP/emptyroot"
ROOT="$TMP/emptyroot" sh "$MOD/backup/backup.sh" >/dev/null 2>&1; rc=$?
expect "backup thiếu thành phần exit lỗi" 1 "$rc"
[ -f "$DEST/2020-01-01_000000.tar.gz" ] && [ -f "$DEST/2020-01-02_000000.tar.gz" ] \
  && ok "backup lỗi không xoá bản cũ tốt" || bad "backup lỗi không xoá bản cũ tốt"
ls "$DEST"/*.partial >/dev/null 2>&1 \
  && ok "bản backup lỗi đánh dấu .partial" || bad "bản backup lỗi đánh dấu .partial"

# backup thành công: tạo .tar.gz đọc được + xoay vòng giữ KEEP=2
rm -rf "$DEST"/*.partial "$DEST"/2026-*.tar.gz
ROOT="$ROOTD" sh "$MOD/backup/backup.sh" >/dev/null 2>&1; rc=$?
expect "backup module thành công" 0 "$rc"
n=$(ls "$DEST"/20*.tar.gz 2>/dev/null | wc -l)
[ "$n" = 2 ] && ok "xoay vòng giữ đúng KEEP=2" || bad "xoay vòng giữ đúng KEEP=2 (n=$n)"
latest=$(ls -1 "$DEST"/20*.tar.gz | sort | tail -n1)
tar -xOf "$latest" "$(basename "$latest" .tar.gz)/SHA256SUMS" 2>/dev/null | grep -q '^[0-9a-fA-F]\{64\}  ' \
  && ok "backup mới chứa manifest SHA-256" || bad "backup mới chứa manifest SHA-256"

if [ "$FAIL" = 0 ]; then echo "TẤT CẢ TEST SCRIPT ĐẠT"; else echo "CÓ TEST SCRIPT HỎNG"; fi
exit "$FAIL"
 "$TMP/am.log"; then
  bad "khong force-stop Toolbox"
else
  ok "khong force-stop Toolbox"
fi

out=$(restore -b 2026-01-03_000000 -c l -y 2>&1); rc=$?
expect "restore l thiếu config exit lỗi" 1 "$rc"
echo "$out" | grep -q ">> Xong" && bad "không in Xong giả" || ok "không in Xong giả"

# Boot Helper thiếu -> tự cài + xếp hàng đợi
out=$(restore -b 2026-01-01_000000 -c l -y 2>&1); rc=$?
expect "restore l tự cài Boot Helper" 0 "$rc"
[ -f "$ROOTD/data/adb/modules/quick_toolbox_boot/post-fs-data.sh" ] \
  && [ -f "$ROOTD/data/adb/rootbackup_pending/lspd_config/modules_config.db" ] \
  && ok "Boot Helper + hàng đợi config sẵn sàng" \
  || bad "Boot Helper + hàng đợi config sẵn sàng"

# Boot Helper bị disable -> báo rõ, exit lỗi
touch "$ROOTD/data/adb/modules/quick_toolbox_boot/disable"
out=$(restore -b 2026-01-01_000000 -c l -y 2>&1); rc=$?
expect "Boot Helper disable exit lỗi" 1 "$rc"
echo "$out" | grep -q "Boot Helper" && ok "báo rõ Boot Helper bị tắt" || bad "báo rõ Boot Helper bị tắt"
rm -f "$ROOTD/data/adb/modules/quick_toolbox_boot/disable"

# backup.sh: lỗi không xoay vòng xoá bản cũ tốt
mkdir -p "$ROOTD/data/adb/lspd/config"
echo db > "$ROOTD/data/adb/lspd/config/modules_config.db"
echo old1 > "$DEST/2020-01-01_000000.tar.gz"
echo old2 > "$DEST/2020-01-02_000000.tar.gz"
# ROOT rỗng -> không có thành phần root nào -> backup lỗi
mkdir -p "$TMP/emptyroot"
ROOT="$TMP/emptyroot" sh "$MOD/backup/backup.sh" >/dev/null 2>&1; rc=$?
expect "backup thiếu thành phần exit lỗi" 1 "$rc"
[ -f "$DEST/2020-01-01_000000.tar.gz" ] && [ -f "$DEST/2020-01-02_000000.tar.gz" ] \
  && ok "backup lỗi không xoá bản cũ tốt" || bad "backup lỗi không xoá bản cũ tốt"
ls "$DEST"/*.partial >/dev/null 2>&1 \
  && ok "bản backup lỗi đánh dấu .partial" || bad "bản backup lỗi đánh dấu .partial"

# backup thành công: tạo .tar.gz đọc được + xoay vòng giữ KEEP=2
rm -rf "$DEST"/*.partial "$DEST"/2026-*.tar.gz
ROOT="$ROOTD" sh "$MOD/backup/backup.sh" >/dev/null 2>&1; rc=$?
expect "backup module thành công" 0 "$rc"
n=$(ls "$DEST"/20*.tar.gz 2>/dev/null | wc -l)
[ "$n" = 2 ] && ok "xoay vòng giữ đúng KEEP=2" || bad "xoay vòng giữ đúng KEEP=2 (n=$n)"
latest=$(ls -1 "$DEST"/20*.tar.gz | sort | tail -n1)
tar -xOf "$latest" "$(basename "$latest" .tar.gz)/SHA256SUMS" 2>/dev/null | grep -q '^[0-9a-fA-F]\{64\}  ' \
  && ok "backup mới chứa manifest SHA-256" || bad "backup mới chứa manifest SHA-256"

if [ "$FAIL" = 0 ]; then echo "TẤT CẢ TEST SCRIPT ĐẠT"; else echo "CÓ TEST SCRIPT HỎNG"; fi
exit "$FAIL"
 "$TMP/am.log" \
  && bad "khong force-stop Toolbox" || ok "khong force-stop Toolbox"

# Lỗi thành phần: thiếu config LSPosed -> exit 1, không 'Xong' giả
out=$(restore -b 2026-01-03_000000 -c l -y 2>&1); rc=$?
expect "restore l thiếu config exit lỗi" 1 "$rc"
echo "$out" | grep -q ">> Xong" && bad "không in Xong giả" || ok "không in Xong giả"

# Boot Helper thiếu -> tự cài + xếp hàng đợi
out=$(restore -b 2026-01-01_000000 -c l -y 2>&1); rc=$?
expect "restore l tự cài Boot Helper" 0 "$rc"
[ -f "$ROOTD/data/adb/modules/quick_toolbox_boot/post-fs-data.sh" ] \
  && [ -f "$ROOTD/data/adb/rootbackup_pending/lspd_config/modules_config.db" ] \
  && ok "Boot Helper + hàng đợi config sẵn sàng" \
  || bad "Boot Helper + hàng đợi config sẵn sàng"

# Boot Helper bị disable -> báo rõ, exit lỗi
touch "$ROOTD/data/adb/modules/quick_toolbox_boot/disable"
out=$(restore -b 2026-01-01_000000 -c l -y 2>&1); rc=$?
expect "Boot Helper disable exit lỗi" 1 "$rc"
echo "$out" | grep -q "Boot Helper" && ok "báo rõ Boot Helper bị tắt" || bad "báo rõ Boot Helper bị tắt"
rm -f "$ROOTD/data/adb/modules/quick_toolbox_boot/disable"

# backup.sh: lỗi không xoay vòng xoá bản cũ tốt
mkdir -p "$ROOTD/data/adb/lspd/config"
echo db > "$ROOTD/data/adb/lspd/config/modules_config.db"
echo old1 > "$DEST/2020-01-01_000000.tar.gz"
echo old2 > "$DEST/2020-01-02_000000.tar.gz"
# ROOT rỗng -> không có thành phần root nào -> backup lỗi
mkdir -p "$TMP/emptyroot"
ROOT="$TMP/emptyroot" sh "$MOD/backup/backup.sh" >/dev/null 2>&1; rc=$?
expect "backup thiếu thành phần exit lỗi" 1 "$rc"
[ -f "$DEST/2020-01-01_000000.tar.gz" ] && [ -f "$DEST/2020-01-02_000000.tar.gz" ] \
  && ok "backup lỗi không xoá bản cũ tốt" || bad "backup lỗi không xoá bản cũ tốt"
ls "$DEST"/*.partial >/dev/null 2>&1 \
  && ok "bản backup lỗi đánh dấu .partial" || bad "bản backup lỗi đánh dấu .partial"

# backup thành công: tạo .tar.gz đọc được + xoay vòng giữ KEEP=2
rm -rf "$DEST"/*.partial "$DEST"/2026-*.tar.gz
ROOT="$ROOTD" sh "$MOD/backup/backup.sh" >/dev/null 2>&1; rc=$?
expect "backup module thành công" 0 "$rc"
n=$(ls "$DEST"/20*.tar.gz 2>/dev/null | wc -l)
[ "$n" = 2 ] && ok "xoay vòng giữ đúng KEEP=2" || bad "xoay vòng giữ đúng KEEP=2 (n=$n)"
latest=$(ls -1 "$DEST"/20*.tar.gz | sort | tail -n1)
tar -xOf "$latest" "$(basename "$latest" .tar.gz)/SHA256SUMS" 2>/dev/null | grep -q '^[0-9a-fA-F]\{64\}  ' \
  && ok "backup mới chứa manifest SHA-256" || bad "backup mới chứa manifest SHA-256"

if [ "$FAIL" = 0 ]; then echo "TẤT CẢ TEST SCRIPT ĐẠT"; else echo "CÓ TEST SCRIPT HỎNG"; fi
exit "$FAIL"
