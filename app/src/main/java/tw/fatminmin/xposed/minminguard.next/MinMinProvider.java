package tw.fatminmin.xposed.minminguard.next;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;

/**
 * Nhận báo cáo số quảng cáo đã chặn từ các bridge trong app đích
 * (content://com.oneplus.ace3v/) và cộng dồn vào prefs riêng để
 * giao diện hiện thống kê theo app. Thay cho bản gốc dùng GreenDAO.
 */
public final class MinMinProvider extends ContentProvider
{
    private static final String STATS_PREFS = "AdBlockStats";

    @Override
    public boolean onCreate()
    {
        return getContext() != null;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values)
    {
        if (values == null || getContext() == null) return uri;
        String pkg = values.getAsString(Common.KEY_PKG_NAME);
        Integer num = values.getAsInteger(Common.KEY_BLOCK_NUM);
        if (pkg == null || pkg.isEmpty()) return uri;
        SharedPreferences prefs = getContext()
                .getSharedPreferences(STATS_PREFS, Context.MODE_PRIVATE);
        long total = prefs.getLong(pkg, 0L) + (num == null ? 1 : Math.max(1, num));
        prefs.edit().putLong(pkg, total).apply();
        return uri;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection,
                        String[] selectionArgs, String sortOrder)
    {
        MatrixCursor cursor = new MatrixCursor(
                new String[]{Common.KEY_PKG_NAME, Common.KEY_BLOCK_NUM});
        if (getContext() != null)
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
        return 0;
    }
}
