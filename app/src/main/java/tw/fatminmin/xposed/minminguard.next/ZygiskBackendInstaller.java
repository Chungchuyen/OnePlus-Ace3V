package tw.fatminmin.xposed.minminguard.next;

import android.content.Context;

import com.quicktoolbox.kt.BuildConfig;
import android.content.pm.ApplicationInfo;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/**
 * Installs and verifies the app-embedded Zygisk backend using the active root
 * manager's module installer. The module payload is a standard Zygisk module
 * and is compatible with KernelSU, APatch and Magisk module packaging.
 */
public final class ZygiskBackendInstaller
{
    private static final String MODULE_ID = "reminminguard_zygisk";
    private static final long COMMAND_TIMEOUT_MS = 120_000L;
    private static final String MAGISK_UPDATE_BINARY =
            "#!/sbin/sh\n"
                    + "umask 022\n"
                    + "ui_print() { echo \"$1\"; }\n"
                    + "require_new_magisk() { ui_print \"Cần Magisk v20.4 trở lên\"; exit 1; }\n"
                    + "OUTFD=$2\n"
                    + "ZIPFILE=$3\n"
                    + "mount /data 2>/dev/null\n"
                    + "[ -f /data/adb/magisk/util_functions.sh ] || require_new_magisk\n"
                    + ". /data/adb/magisk/util_functions.sh\n"
                    + "[ $MAGISK_VER_CODE -lt 20400 ] && require_new_magisk\n"
                    + "install_module\n"
                    + "exit 0\n";

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    public static final class Result
    {
        public final boolean success;
        public final int exitCode;
        public final String output;
        public final String error;
        public final boolean rebootRequired;

        private Result(
                boolean success,
                int exitCode,
                String output,
                String error,
                boolean rebootRequired)
        {
            this.success = success;
            this.exitCode = exitCode;
            this.output = output;
            this.error = error;
            this.rebootRequired = rebootRequired;
        }
    }

    public interface Callback
    {
        void onResult(Result result);
    }

    private ZygiskBackendInstaller()
    {
        throw new AssertionError("No instances");
    }

    public static void install(Context context, Callback callback)
    {
        Context appContext = context.getApplicationContext();
        EXECUTOR.execute(() ->
        {
            Result result = installNow(appContext);
            if (callback != null)
            {
                MAIN.post(() -> callback.onResult(result));
            }
        });
    }

    /**
     * Checks that the companion has been activated by the root manager after
     * a reboot. A staged modules_update copy is deliberately not treated as
     * active, and disabled or removal-pending modules are rejected.
     */
    /** Đánh dấu xoá module root (remove flag), gỡ hẳn sau khởi động lại. */
    public static void uninstall(Context context, Callback callback)
    {
        EXECUTOR.execute(() ->
        {
            Result result = uninstallNow();
            if (callback != null)
            {
                MAIN.post(() -> callback.onResult(result));
            }
        });
    }

    private static Result uninstallNow()
    {
        String modulePath = "/data/adb/modules/" + MODULE_ID;
        String updatePath = "/data/adb/modules_update/" + MODULE_ID;
        String command = "if [ ! -d '" + modulePath + "' ] && [ ! -d '" + updatePath + "' ]; "
                + "then echo missing; "
                + "else rm -rf '" + updatePath + "'; "
                + "if [ -d '" + modulePath + "' ]; then touch '" + modulePath + "/remove'; fi; "
                + "echo marked; fi";
        Process process = null;
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        Thread outputReader = null;
        try
        {
            process = new ProcessBuilder("su", "-c", command)
                    .redirectErrorStream(true)
                    .start();
            final Process runningProcess = process;
            outputReader = new Thread(() -> copyOutput(runningProcess, output),
                    "ReMinMinGuard-ZygiskRemoveOutput");
            outputReader.setDaemon(true);
            outputReader.start();
            long deadline = SystemClock.elapsedRealtime() + 30_000L;
            boolean finished = false;
            while (SystemClock.elapsedRealtime() < deadline)
            {
                try
                {
                    process.exitValue();
                    finished = true;
                    break;
                }
                catch (IllegalThreadStateException stillRunning)
                {
                    Thread.sleep(100L);
                }
            }
            if (!finished)
            {
                process.destroy();
                if (outputReader != null) outputReader.join(1_000L);
                return new Result(false, -1, outputText(output),
                        "Hết thời gian chờ xoá companion chặn quảng cáo.", false);
            }
            if (outputReader != null) outputReader.join(1_000L);
            int exitCode = process.exitValue();
            String state = outputText(output).trim();
            if (exitCode == 0 && "marked".equals(state))
            {
                return new Result(true, exitCode, state, null, true);
            }
            if (exitCode == 0 && "missing".equals(state))
            {
                return new Result(true, exitCode, state, null, false);
            }
            return new Result(false, exitCode, state,
                    "Không xoá được companion chặn quảng cáo (mã " + exitCode + ").", false);
        }
        catch (IOException e)
        {
            return new Result(false, -1, outputText(output),
                    "Không chạy được lệnh root để xoá companion.", false);
        }
        catch (InterruptedException e)
        {
            Thread.currentThread().interrupt();
            if (process != null) process.destroy();
            return new Result(false, -1, outputText(output),
                    "Xoá companion bị gián đoạn.", false);
        }
        catch (Throwable e)
        {
            if (process != null) process.destroy();
            return new Result(false, -1, outputText(output),
                    "Không xoá được companion chặn quảng cáo.", false);
        }
    }

    public static void checkInstalled(Context context, Callback callback)
    {
        EXECUTOR.execute(() ->
        {
            Result result = checkInstalledNow();
            if (callback != null)
            {
                MAIN.post(() -> callback.onResult(result));
            }
        });
    }

    private static Result checkInstalledNow()
    {
        String modulePath = "/data/adb/modules/" + MODULE_ID;
        String updatePath = "/data/adb/modules_update/" + MODULE_ID;
        String expectedVersionCode = Integer.toString(BuildConfig.VERSION_CODE);
        String command = "if [ -d '" + updatePath + "' ]; then echo pending_reboot; "
                + "elif [ ! -d '" + modulePath + "' ]; then echo missing; "
                + "elif [ -f '" + modulePath + "/disable' ]; then echo disabled; "
                + "elif [ -f '" + modulePath + "/remove' ]; then echo pending_removal; "
                + "elif grep -Fqx 'versionCode=" + expectedVersionCode + "' '" + modulePath + "/module.prop' "
                + "&& { [ -s '" + modulePath + "/zygisk/arm64-v8a.so' ] "
                + "|| [ -s '" + modulePath + "/zygisk/armeabi-v7a.so' ]; }; then echo active; "
                + "else echo incomplete; fi";

        Process process = null;
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        Thread outputReader = null;
        try
        {
            process = new ProcessBuilder("su", "-c", command)
                    .redirectErrorStream(true)
                    .start();
            final Process runningProcess = process;
            outputReader = new Thread(() -> copyOutput(runningProcess, output),
                    "ReMinMinGuard-ZygiskVerifyOutput");
            outputReader.setDaemon(true);
            outputReader.start();

            long deadline = SystemClock.elapsedRealtime() + 30_000L;
            boolean finished = false;
            while (SystemClock.elapsedRealtime() < deadline)
            {
                try
                {
                    process.exitValue();
                    finished = true;
                    break;
                }
                catch (IllegalThreadStateException stillRunning)
                {
                    Thread.sleep(100L);
                }
            }
            if (!finished)
            {
                process.destroy();
                if (outputReader != null) outputReader.join(1_000L);
                return new Result(false, -1, outputText(output),
                        "Hết thời gian chờ kiểm tra companion chặn quảng cáo.", false);
            }
            if (outputReader != null) outputReader.join(1_000L);

            int exitCode = process.exitValue();
            String state = outputText(output).trim();
            boolean active = exitCode == 0 && "active".equals(state);
            String error;
            switch (state)
            {
                case "pending_reboot":
                    error = "Bản cập nhật companion chặn quảng cáo đang chờ khởi động lại máy.";
                    break;
                case "disabled":
                    error = "Companion chặn quảng cáo đã cài nhưng đang bị tắt trong trình quản lý root.";
                    break;
                case "pending_removal":
                    error = "Companion chặn quảng cáo đã đánh dấu xoá, khởi động lại máy để gỡ hẳn.";
                    break;
                case "incomplete":
                    error = "Companion đã cài bị thiếu hoặc không có thư viện Zygisk.";
                    break;
                case "missing":
                    error = "Chưa cài companion chặn quảng cáo.";
                    break;
                default:
                    error = active ? null : "Không kiểm tra được companion chặn quảng cáo (mã "
                            + exitCode + ").";
                    break;
            }
            return new Result(active, exitCode, state, error, false);
        }
        catch (IOException e)
        {
            return new Result(false, -1, outputText(output),
                    "Không chạy được lệnh root để kiểm tra companion.", false);
        }
        catch (InterruptedException e)
        {
            Thread.currentThread().interrupt();
            if (process != null) process.destroy();
            return new Result(false, -1, outputText(output),
                    "Kiểm tra companion bị gián đoạn.", false);
        }
        catch (Throwable e)
        {
            if (process != null) process.destroy();
            return new Result(false, -1, outputText(output),
                    "Không kiểm tra được companion chặn quảng cáo.", false);
        }
    }

    private static Result installNow(Context context)
    {
        File moduleZip = null;
        Process process = null;
        Thread outputReader = null;
        ByteArrayOutputStream output = new ByteArrayOutputStream();

        try
        {
            moduleZip = buildModuleZip(context);

            String stagedPath = "/data/local/tmp/reminminguard-zygisk-backend.zip";
            String path = shellQuote(stagedPath);
            String command = "cp " + shellQuote(moduleZip.getAbsolutePath()) + " " + path
                    + " && chmod 644 " + path + " && "
                    + "if command -v ksud >/dev/null 2>&1; then "
                    + "echo 'Trình quản lý root: KernelSU'; ksud module install " + path
                    + "; elif [ -x /data/adb/ksud ]; then "
                    + "echo 'Trình quản lý root: KernelSU'; /data/adb/ksud module install " + path
                    + "; elif command -v apd >/dev/null 2>&1; then "
                    + "echo 'Trình quản lý root: APatch'; apd module install " + path
                    + "; elif [ -x /data/adb/ap/bin/apd ]; then "
                    + "echo 'Trình quản lý root: APatch'; /data/adb/ap/bin/apd module install " + path
                    + "; elif command -v magisk >/dev/null 2>&1; then "
                    + "echo 'Trình quản lý root: Magisk'; magisk --install-module " + path
                    + "; elif [ -x /data/adb/magisk ]; then "
                    + "echo 'Trình quản lý root: Magisk'; /data/adb/magisk --install-module " + path
                    + "; else echo 'Không tìm thấy trình cài module được hỗ trợ (KernelSU ksud, APatch apd hoặc Magisk)'; exit 127; fi; _rc=$?; rm -f " + path + "; exit $_rc";

            process = new ProcessBuilder("su", "-c", command)
                    .redirectErrorStream(true)
                    .start();

            final Process runningProcess = process;
            final ByteArrayOutputStream capturedOutput = output;
            outputReader = new Thread(() -> copyOutput(runningProcess, capturedOutput),
                    "ReMinMinGuard-ZygiskInstallOutput");
            outputReader.setDaemon(true);
            outputReader.start();

            long deadline = SystemClock.elapsedRealtime() + COMMAND_TIMEOUT_MS;
            boolean finished = false;
            while (SystemClock.elapsedRealtime() < deadline)
            {
                try
                {
                    process.exitValue();
                    finished = true;
                    break;
                }
                catch (IllegalThreadStateException stillRunning)
                {
                    Thread.sleep(100L);
                }
            }

            if (!finished)
            {
                process.destroy();
                if (outputReader != null) outputReader.join(2_000L);
                return new Result(false, -1, outputText(output),
                        "Cài companion quá thời gian chờ, hãy thử lại.", false);
            }

            if (outputReader != null)
            {
                outputReader.join(2_000L);
            }

            int exitCode = process.exitValue();
            String commandOutput = outputText(output).trim();
            String tail = commandOutput.length() > 400
                    ? commandOutput.substring(commandOutput.length() - 400)
                    : commandOutput;
            return new Result(exitCode == 0, exitCode, commandOutput,
                    exitCode == 0 ? null
                            : "Cài companion thất bại (mã " + exitCode + ")"
                                    + (tail.isEmpty() ? "" : ": " + tail),
                    exitCode == 0);
        }
        catch (IOException e)
        {
            // Chỉ giữ nguyên lỗi đóng gói tiếng Việt của buildModuleZip; lỗi
            // hệ thống tiếng Anh (không chạy được su...) thay bằng câu tiếng Việt.
            String message = e.getMessage();
            boolean knownVietnamese = "APK thiếu thư viện Zygisk chặn quảng cáo.".equals(message)
                    || "Không đóng gói được thư viện Zygisk trong APK.".equals(message);
            return new Result(false, -1, outputText(output),
                    knownVietnamese ? message : "Không chạy được lệnh root để cài companion.",
                    false);
        }
        catch (InterruptedException e)
        {
            Thread.currentThread().interrupt();
            if (process != null) process.destroy();
            return new Result(false, -1, outputText(output),
                    "Cài companion chặn quảng cáo bị gián đoạn.", false);
        }
        catch (Throwable e)
        {
            if (process != null) process.destroy();
            return new Result(false, -1, outputText(output),
                    "Không cài được companion chặn quảng cáo.", false);
        }
        finally
        {
            if (moduleZip != null) moduleZip.delete();
        }
    }

    private static File buildModuleZip(Context context) throws IOException
    {
        ApplicationInfo appInfo = context.getApplicationInfo();
        File zipFile = new File(context.getCacheDir(), "reminminguard-zygisk-backend.zip");

        String moduleProp = "id=" + MODULE_ID + "\n"
                + "name=OnePlus Ace3V - Chặn quảng cáo\n"
                + "version=v" + BuildConfig.VERSION_NAME + "\n"
                + "versionCode=" + BuildConfig.VERSION_CODE + "\n"
                + "author=OnePlus Ace3V\n"
                + "description=Lõi chặn quảng cáo trong tiến trình app (LSPlant) cho OnePlus Ace3V.\n";

        try (ZipFile apk = new ZipFile(appInfo.sourceDir);
             ZipOutputStream zip = new ZipOutputStream(
                     new BufferedOutputStream(new FileOutputStream(zipFile))))
        {
            addBytes(zip, "module.prop", moduleProp.getBytes(StandardCharsets.UTF_8));
            addBytes(zip, "skip_mount", new byte[0]);

            boolean anyLibrary = addApkLibrary(apk, zip, "arm64-v8a");
            anyLibrary |= addApkLibrary(apk, zip, "armeabi-v7a");
            if (!anyLibrary)
            {
                throw new IOException("APK thiếu thư viện Zygisk chặn quảng cáo.");
            }
            // Magisk requires the classic installer entry; KernelSU/APatch ignore it.
            addBytes(zip, "META-INF/com/google/android/updater-script",
                    "#MAGISK\n".getBytes(StandardCharsets.UTF_8));
            addBytes(zip, "META-INF/com/google/android/update-binary",
                    MAGISK_UPDATE_BINARY.getBytes(StandardCharsets.UTF_8));
        }
        catch (Throwable e)
        {
            zipFile.delete();
            if (e instanceof IOException) throw (IOException) e;
            throw new IOException("Không đóng gói được thư viện Zygisk trong APK.", e);
        }

        return zipFile;
    }

    private static boolean addApkLibrary(ZipFile apk, ZipOutputStream zip, String abi)
            throws IOException
    {
        String apkEntryName = "lib/" + abi + "/libreminminguard_zygisk.so";
        ZipEntry sourceEntry = apk.getEntry(apkEntryName);
        if (sourceEntry == null)
        {
            return false;
        }

        zip.putNextEntry(new ZipEntry("zygisk/" + abi + ".so"));
        try (InputStream input = new BufferedInputStream(apk.getInputStream(sourceEntry)))
        {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1)
            {
                zip.write(buffer, 0, count);
            }
        }
        zip.closeEntry();
        return true;
    }

    private static void addBytes(ZipOutputStream zip, String name, byte[] contents)
            throws IOException
    {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(contents);
        zip.closeEntry();
    }

    private static String shellQuote(String value)
    {
        return "'" + value.replace("'", "'\\''") + "'";
    }

    private static String outputText(ByteArrayOutputStream output)
    {
        return new String(output.toByteArray(), StandardCharsets.UTF_8);
    }

    private static void copyOutput(Process process, ByteArrayOutputStream output)
    {
        try (InputStream input = process.getInputStream())
        {
            byte[] buffer = new byte[1024];
            int count;
            while ((count = input.read(buffer)) != -1)
            {
                output.write(buffer, 0, count);
            }
        }
        catch (IOException ignored)
        {
        }
    }
}
