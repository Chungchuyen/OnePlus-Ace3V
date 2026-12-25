#!/usr/bin/env python3
"""Quét tĩnh lỗi Kotlin nhỏ hay làm đỏ build (rút kinh nghiệm v2.2.1):
1) Hàm stdlib không tồn tại (mutableListOfNotNull...).
2) Escape không hợp lệ trong chuỗi thường (\\s, \\d... phải viết \\\\, hoặc dùng raw string).
3) Hàm khai kiểu trả về nhưng thân hàm không có return.
4) Wrapper tự viết (CouiCard/BorderedCard) thiếu tham số mà chỗ gọi dùng (insideMargin...).
5) Thiếu dấu phẩy giữa hai tham số đặt tên liên tiếp (containerColor... scrimColor, lỗi v2.3.5).
6) SystemServerStartingParam chỉ có classLoader, không có packageName/defaultClassLoader (lỗi v2.5.4).
Chạy trước khi đóng gói: python3 tools/check-kotlin.py
"""
import re, sys
from pathlib import Path

BANNED = ["mutableListOfNotNull", "mutableSetOfNotNull", "mutableMapOfNotNull", "currentSnackbarData", "BaselineShiftSpan", "snapVelocityThreshold"]  # snapVelocityThreshold: API pager hien tai khong co tham so nay (loi v2.6.8)  # BaselineShiftSpan: chi co trong Compose, Android text.style khong co (loi v2.5.6); dung MetricAffectingSpan tu che  # currentSnackbarData: API Material3, COUI SnackbarHostState không có (lỗi v2.4.9)
roots = [Path("app/src/main/java"), Path("videoengine/src/main/java")]
errors = []

# 5) Thiếu dấu phẩy: dòng "ten = giaTri" không phẩy, dòng sau là tham số đặt tên khác
for root in roots:
    for f in sorted(root.rglob("*.kt")):
        lines = f.read_text(encoding="utf-8", errors="ignore").splitlines()
        for i in range(len(lines) - 1):
            a, b = lines[i].rstrip(), lines[i + 1].strip()
            if re.match(r"^\s*(containerColor|scrimColor|contentColor)\s*=\s*[\w.]+$", a) and re.match(r"^\w+\s*=", b):
                errors.append(f"{f}:{i+1}: thiếu dấu phẩy sau tham số: {a.strip()}")


for root in roots:
    for f in sorted(root.rglob("*.kt")):
        src = f.read_text(encoding="utf-8", errors="ignore")
        # android.graphics.Color che mat compose Color: Color.Transparent tran se loi (v2.6.8)
        if "import android.graphics.Color" in src and re.search(r"(?<![\w.])Color\.Transparent", src):
            errors.append(f"{f}: Color.Transparent tran khi da import android.graphics.Color, dung androidx.compose.ui.graphics.Color.Transparent")
for root in roots:
    for f in sorted(root.rglob("*.kt")):
        src = f.read_text(encoding="utf-8", errors="ignore")
        for name in BANNED:
            for m in re.finditer(rf"\b{name}\b", src):
                line = src.count("\n", 0, m.start()) + 1
                errors.append(f"{f}:{line}: hàm không tồn tại '{name}'")
        # Bỏ raw string + comment để quét chuỗi thường
        scrub = re.sub(r'"""(?:.|\n)*?"""', lambda m: "\n" * m.group(0).count("\n"), src)
        scrub = re.sub(r"//[^\n]*", "", scrub)
        for m in re.finditer(r'"(?:\\.|[^"\\\n])*"', scrub):
            lit = m.group(0)
            for e in re.finditer(r"\\(.)", lit):
                if e.group(1) not in 'tnr"\'\\$u':
                    line = scrub.count("\n", 0, m.start()) + 1
                    errors.append(f"{f}:{line}: escape không hợp lệ '\\{e.group(1)}' trong chuỗi thường: {lit[:60]}")
        # Hàm có kiểu trả về tường minh, thân khối, không return
        for m in re.finditer(r"fun\s+\w+\s*\((?:[^()]|\([^()]*\))*\s*\)\s*:\s*([\w<>?, ]+)\s*\{", src):
            rtype = m.group(1).strip()
            if rtype in ("Unit",):
                continue
            depth, i = 1, m.end()
            while i < len(src) and depth:
                if src[i] == "{": depth += 1
                elif src[i] == "}": depth -= 1
                i += 1
            body = src[m.end():i]
            if "return" not in body and "throw" not in body:
                line = src.count("\n", 0, m.start()) + 1
                errors.append(f"{f}:{line}: hàm trả về {rtype} nhưng không có return")



# 6) onSystemServerStarting: param chi co classLoader (loi v2.5.4 FluidLyric)
for root in roots:
    for f in sorted(root.rglob("*.kt")):
        src = f.read_text(encoding="utf-8", errors="ignore")
        for m in re.finditer(r"fun\s+onSystemServerStarting\s*\(\s*(\w+)\s*:\s*SystemServerStartingParam\s*\)\s*\{", src):
            var, depth, i = m.group(1), 1, m.end()
            while i < len(src) and depth:
                if src[i] == "{": depth += 1
                elif src[i] == "}": depth -= 1
                i += 1
            body = src[m.end():i]
            for bad in ("packageName", "defaultClassLoader", "applicationInfo"):
                for mm in re.finditer(rf"\b{var}\.{bad}\b", body):
                    line = src.count("\n", 0, m.end() + mm.start()) + 1
                    errors.append(f"{f}:{line}: SystemServerStartingParam khong co '{bad}' (chi co classLoader)")

# 4) Wrapper thẻ: mọi named argument ở chỗ gọi phải có trong khai báo wrapper
WRAPPERS = ["CouiCard", "BorderedCard"]
all_src = {}
for root in roots:
    for f in sorted(root.rglob("*.kt")):
        all_src[f] = f.read_text(encoding="utf-8", errors="ignore")
for name in WRAPPERS:
    params = None
    for f, src in all_src.items():
        m = re.search(rf"fun\s+{name}\s*\((.*?)\)\s*\{{", src, re.S)
        if m:
            params = set(re.findall(r"(?m)^\s*(\w+)\s*:", m.group(1)))
    if params is None:
        continue
    for f, src in all_src.items():
        for m in re.finditer(rf"(?<!fun )(?<!\w){name}\s*\(", src):
            i, depth, start = m.end(), 1, m.end()
            while i < len(src) and depth:
                if src[i] == "(": depth += 1
                elif src[i] == ")": depth -= 1
                i += 1
            args, d = src[start:i - 1], 0
            for am in re.finditer(r"[(){}]|(?<![\w.])(\w+)\s*=(?!=)", args):
                tok = am.group(0)
                if tok in "({": d += 1
                elif tok in ")}": d -= 1
                elif d == 0 and am.group(1) and am.group(1) not in params:
                    line = src.count("\n", 0, start + am.start()) + 1
                    errors.append(f"{f}:{line}: {name} không có tham số '{am.group(1)}' (wrapper thiếu tham số của thẻ gốc)")


# 6) Chuỗi resource aapt: dấu nháy đơn chưa escape / escape unicode không hợp lệ (lỗi v2.4.9)
for res in sorted(Path("app/src/main/res").glob("values*/strings*.xml")):
    for i, line in enumerate(res.read_text(encoding="utf-8", errors="ignore").splitlines(), 1):
        m = re.search(r"<string[^>]*>(.*)</string>", line)
        if not m:
            continue
        body = m.group(1)
        for e in re.finditer(r"\\(u[0-9a-fA-F]{0,3}(?![0-9a-fA-F])|.)", body):
            esc = e.group(1)
            if esc.startswith("u") and len(esc) != 5:
                errors.append(f"{res}:{i}: escape unicode không hợp lệ '\\{esc}' trong chuỗi resource")
            elif not esc.startswith("u") and esc not in "tnr'\"\\@?":
                errors.append(f"{res}:{i}: escape không hợp lệ '\\{esc}' trong chuỗi resource")
        stripped = body.strip()
        if not (stripped.startswith('"') and stripped.endswith('"')):
            for a in re.finditer(r"(?<!\\)'", body):
                errors.append(f"{res}:{i}: dấu nháy đơn chưa escape trong chuỗi resource (aapt sẽ lỗi): {body[:60]}")
                break

# 7) Extension function goi bang ten day du .com.pkg.ext() khong ton tai trong Kotlin (loi v2.6.1)
for root in roots:
    for f in sorted(root.rglob("*.kt")):
        for i, line in enumerate(f.read_text(encoding="utf-8", errors="ignore").splitlines(), 1):
            if re.search(r"^\s*\.(com|io|net|shop|org)\.[\w.]+\s*\{", line):
                errors.append(f"{f}:{i}: extension goi bang ten day du, phai import: {line.strip()}")

# 8) Ke thua class final (loi v2.6.5: LyricBudgetExhaustedException : TransientLyricException)
declared = {}
for root in roots:
    for f in sorted(root.rglob("*.kt")):
        src = f.read_text(encoding="utf-8", errors="ignore")
        for m in re.finditer(r"(?m)^[ \t]*((?:(?:public|private|protected|internal|open|abstract|sealed|data|inner|value|annotation|enum)\s+)*)class\s+(\w+)", src):
            declared[m.group(2)] = ("open" in m.group(1).split() or "abstract" in m.group(1).split() or "sealed" in m.group(1).split(), f, src.count("\n", 0, m.start()) + 1)
for root in roots:
    for f in sorted(root.rglob("*.kt")):
        src = f.read_text(encoding="utf-8", errors="ignore")
        for m in re.finditer(r"(?m)^[ \t]*(?:(?:public|private|protected|internal|open|abstract|sealed|data|inner)\s+)*class\s+\w+(?:\s*\((?:[^()]|\([^()]*\))*\))?\s*:\s*(\w+)\s*\(", src):
            base = m.group(1)
            if base in declared and not declared[base][0]:
                line = src.count("\n", 0, m.start()) + 1
                errors.append(f"{f}:{line}: ke thua class final '{base}' (khai bao tai {declared[base][1]}:{declared[base][2]}, can 'open')")

# 9) Cau lenh cuoi ham la bieu thuc .also{}/.apply{} khong return
# (loi v2.6.5 PaxsenixSource: LyricResult(...).also{...} o cuoi ham -> Missing return)
for root in roots:
    for f in sorted(root.rglob("*.kt")):
        lines = f.read_text(encoding="utf-8", errors="ignore").splitlines()
        for i, ln in enumerate(lines):
            if not re.search(r"\)\.(also|apply)\s*\{", ln):
                continue
            if ln.strip().startswith(("return", "val ", "var ")):
                continue
            # Dong tiep theo phai la dong dong ham (chi dau }) thi moi la cau lenh cuoi
            nxt = [x.strip() for x in lines[i+1:i+4] if x.strip()]
            if not nxt or nxt[0] != "}":
                continue
            # Quet nguoc toi dau cau lenh: dung o dong bat dau bang return/val/var/fun hoac co dau =
            indent = len(ln) - len(ln.lstrip())
            head = ln.strip()
            for j in range(i - 1, max(-1, i - 12), -1):
                if not lines[j].strip():
                    continue
                if len(lines[j]) - len(lines[j].lstrip()) <= indent:
                    head = lines[j].strip()
                    break
            if head == "}" or head.startswith(("return", "val ", "var ", "fun ")) or re.search(r"(?<![=!<>])=(?!=)", head):
                continue
            # Chi bao khi ham bao ngoai co kieu tra ve khac Unit
            rtype = None
            for k in range(i, max(-1, i - 90), -1):
                fm = re.search(r"fun\s+\w+\s*\(.*\)\s*(?::\s*([\w<>?,. ]+))?\s*\{", lines[k])
                if fm:
                    rtype = (fm.group(1) or "Unit").strip()
                    break
            if not rtype or rtype == "Unit":
                continue
            errors.append(f"{f}:{i+1}: cau lenh cuoi .also/.apply khong return: {head[:70]}")


# Modifier.size/width/height... can import layout tuong ung (loi v1.0.5 CouiTabBar thieu import size)
for root in roots:
    for f in sorted(root.rglob("*.kt")):
        src = f.read_text(encoding="utf-8", errors="ignore")
        if "import androidx.compose.foundation.layout.*" in src:
            continue
        for name in ("size","width","height","fillMaxWidth","fillMaxHeight","fillMaxSize","padding","offset","aspectRatio"):
            if re.search(rf"Modifier\.{name}\b|\.{name}\(", src) and f"import androidx.compose.foundation.layout.{name}" not in src:
                # chi bao khi dung dang Modifier.<name> ro rang
                if re.search(rf"Modifier\.{name}\b", src):
                    errors.append(f"{f}: dung Modifier.{name} nhung thieu import androidx.compose.foundation.layout.{name}")


# Package runtime cu sot lai sau khi doi applicationId sang com.oneplus.ace3v
# (loi v1.0.5: FCMfix MODULE_PACKAGE_NAME con com.quicktoolbox.kt -> broadcast
# trang thai/cau hinh khong toi hook, UI luon bao "Chua tai" du da tick scope+restart)
for root in roots:
    for f in sorted(list(root.rglob("*.kt")) + list(root.rglob("*.java"))):
        src = f.read_text(encoding="utf-8", errors="ignore")
        for i, ln in enumerate(src.splitlines(), 1):
            if '"com.quicktoolbox.kt"' in ln:
                errors.append(f"{f}:{i}: con package runtime cu com.quicktoolbox.kt, phai la com.oneplus.ace3v")

if errors:
    print("\n".join(errors)); print(f"\n{len(errors)} lỗi — sửa trước khi đóng gói."); sys.exit(1)
print("check-kotlin: OK (hàm/API không tồn tại / escape sai / thiếu return / wrapper thiếu tham số / chuỗi resource aapt)")
