package tw.fatminmin.xposed.minminguard.next;

/**
 * Hằng số cấu hình chặn quảng cáo (cơ chế ReMinMinGuard, GPL-3.0).
 * Config nằm ở shared_prefs/ModSettings.xml trong vùng device-protected
 * của com.oneplus.ace3v để companion Zygisk đọc được lúc app khởi động.
 */
public final class Common
{
    public final static String PACKAGE_NAME = "com.oneplus.ace3v";
    public final static String MOD_PREFS = "ModSettings";

    public final static String KEY_MODE = "mode";
    public final static String VALUE_MODE_AUTO = "auto";
    public final static String VALUE_MODE_BLACKLIST = "blacklist";
    public final static String VALUE_MODE_WHITELIST = "whitelist";

    public final static String KEY_USER_BLOCK_PREFIXES = "user_block_prefixes";

    // Cờ companion Zygisk đã cài/hoạt động, ghi khi cài hoặc kiểm tra
    // thành công trong màn Chặn quảng cáo. Boot receiver đọc cờ này thay
    // vì chạy lệnh root lúc khởi động để quyết định có quét toàn bộ app.
    public final static String KEY_COMPANION_INSTALLED = "companion_installed";

    public final static String KEY_PKG_NAME = "PKG_NAME";
    public final static String KEY_NETWORK = "AD_NETWORKS";
    public final static String KEY_BLOCK_NUM = "BLOCK_NUM";

    private Common()
    {
    }

    public static String getWhiteListKey(String pkgName)
    {
        return pkgName + "_whitelist";
    }
}
