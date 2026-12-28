# ---- Cau hinh backup ----
DEST=/sdcard/Backup/RootBackup   # noi luu backup (.tar.gz chua ma hoa, .tar.gz.enc ma hoa mat khau trong app; chua config LSPosed + du lieu module, dung chia se file chua ma hoa)
KEEP=2                           # mac dinh: giu N ban moi nhat, 0 = khong gioi han (app OnePlus Ace3V co the ghi de qua /data/adb/quick_toolbox/backup_keep)
BACKUP_APPDATA=1                 # 1 = backup them du lieu /data/data cua cac module LSPosed (cau hinh module)
NOTIFY=1                         # 1 = hien thong bao khi backup xong
