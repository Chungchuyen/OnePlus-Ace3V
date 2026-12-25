package tw.fatminmin.xposed.minminguard.next;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Binder;
import android.os.Process;

/**
 * Nhận báo cáo số quảng cáo đã chặn từ các bridge trong app đích
 * (content://com.oneplus.ace3v/) và cộng dồn vào prefs riêng để
 * giao diện hiện thống kê theo app. Thay cho bản gốc dùng GreenDAO.
 *
 * Bridge gửi bằng update() (đúng cơ chế ReMinMinGuard gốc), nên cả
 * insert() lẫn update() đều cộng đếm qua cùng một hàm. Mỗi báo cáo
 * phải qua xác thực người gửi kiểu ReMinMinGuard v4.0.2: UID tiến
 * trình gọi phải thuộc đúng gói khai trong báo cáo, không khớp thì
 * bỏ qua — app khác không giả mạo số cho gói khác được, còn báo cáo
 * thật từ mọi tiến trình của app đích (cùng UID) vẫn qua.
 */
public final class MinMinProvider extends ContentProvider
{
    private static final String STATS_PREFS = "AdBlockStats";
    /** Bridge chỉ gửi từng 1; trần này chặn báo cáo phồng số bất thường. */
    private static final int MAX_BLOCK_NUM = 10000;
    /** Khoá cộng dồn: nhiều app đích báo cùng lúc không ghi đè nhau. */
    private static final Object COUNT_LOCK = new Object();

    @Override
    public boolean onCreate()
    {
        return getContext() != null;
    }

    /** Cộng một báo cáo vào thống kê; true nếu đã cộng. */
    private boolean record(ContentValues values)
    {
        if (values == null || getContext() == null) return false;
        String pkg = values.getAsString(Common.KEY_PKG_NAME);
        Integer num = values.getAsInteger(Common.KEY_BLOCK_NUM);
        if (pkg == null || pkg.isEmpty()) return false;
        // Báo cáo AD_NETWORKS (phát hiện mạng quảng cáo) không có
        // BLOCK_NUM: không phải lần chặn, tuyệt đối không cộng đếm.
        // Chỉ cộng khi BLOCK_NUM hợp lệ (> 0), kẹp trần chống phồng số.
        if (num == null || num <= 0) return false;
        if (!isSenderPackage(pkg)) return false;
        int add = Math.min(MAX_BLOCK_NUM, num);
        synchronized (COUNT_LOCK)
        {
            SharedPreferences prefs = getContext()
                    .getSharedPreferences(STATS_PREFS, Context.MODE_PRIVATE);
            long total = prefs.getLong(pkg, 0L) + add;
            prefs.edit().putLong(pkg, total).apply();
        }
        return true;
    }

    /**
     * UID người gọi có thuộc gói [pkg] không. App của chính mình luôn
     * qua; app đích nhiều tiến trình vẫn cùng UID nên không hụt báo
     * cáo, gói dùng sharedUserId thì danh sách gói của UID chứa đủ.
     */
    private boolean isSenderPackage(String pkg)
    {
        int uid = Binder.getCallingUid();
        if (uid == Process.myUid()) return true;
        Context context = getContext();
        if (context == null) return false;
        PackageManager pm = context.getPackageManager();
        String[] packages = pm.getPackagesForUid(uid);
        if (packages == null) return false;
        for (String candidate : packages)
        {
            if (pkg.equals(candidate)) return true;
        }
        return false;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values)
    {
        record(values);
        return uri;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection,
                        String[] selectionArgs, String sortOrder)
    {
        MatrixCursor cursor = new MatrixCursor(
                new String[]{Common.KEY_PKG_NAME, Common.KEY_BLOCK_NUM});
        // Thống kê chỉ cho chính app đọc (giao diện đọc prefs trực tiếp);
        // app ngoài không cần và không được xem số của app khác.
        if (getContext() != null && Binder.getCallingUid() == Process.myUid())
        {
            SharedPreferences prefs = getContext()
                    .getSharedPreferences(STATS_PREFS, Context.MODE_PRIVATE);
            for (java.util.Map.Entry<String, ?> e : prefs.getAll().entrySet())
            {
                if (e.getValue() instanceof Number)
                {
                    cursor.addRow(new Object[]{e.getKey(),
                            ((Number) e.getValue()).longValue()});
                }
            }
        }
        return cursor;
    }

    @Override
    public String getType(Uri uri)
    {
        return "vnd.android.cursor.dir/vnd.oneplus.ace3v.adblock";
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs)
    {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection,
                      String[] selectionArgs)
    {
        return record(values) ? 1 : 0;
    }
}
