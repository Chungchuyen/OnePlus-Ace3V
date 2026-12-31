package com.quicktoolbox.kt

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.Assert.assertThrows

class ConfigBackupTest {

    @Test
    fun `sensitive keys and nested tokens are filtered`() {
        assertTrue(ConfigBackup.isSensitive("apple_music_auth", "{}"))
        assertTrue(ConfigBackup.isSensitive("qq_token", "abc"))
        assertTrue(ConfigBackup.isSensitive("social_cookie", "abc"))
        assertTrue(ConfigBackup.isSensitive("user_password", "abc"))
        assertTrue(
            ConfigBackup.isSensitive(
                "apple",
                """{"mediaUserToken":"secret-value"}""",
            ),
        )
        assertTrue(
            ConfigBackup.isSensitive(
                "auth",
                """{"token":"secret-value"}""",
            ),
        )
        assertFalse(ConfigBackup.isSensitive("enabled", "true"))
        assertFalse(ConfigBackup.isSensitive("title_size", 18))
        assertFalse(ConfigBackup.isSensitive("token_count", 3))
    }

    @Test
    fun `empty group does not clear existing prefs`() {
        val prefs = FakePrefs(mutableMapOf<String, Any>("enabled" to true, "name" to "cu"))
        assertTrue(ConfigBackup.applyPrefs(prefs, JSONObject()))
        assertEquals(true, prefs.all["enabled"])
        assertEquals("cu", prefs.all["name"])
    }

    @Test
    fun `group with no valid item does not commit`() {
        val prefs = FakePrefs(mutableMapOf<String, Any>("enabled" to true))
        val group = JSONObject().put(
            "enabled",
            JSONObject().put("t", "b").put("v", "khong-phai-boolean"),
        )
        assertFalse(ConfigBackup.applyPrefs(prefs, group))
        assertEquals(true, prefs.all["enabled"])
    }

    @Test
    fun `valid import keeps sensitive value already on device`() {
        val prefs = FakePrefs(
            mutableMapOf<String, Any>(
                "enabled" to false,
                "apple_music_auth" to """{"mediaUserToken":"giu-lai"}""",
            ),
        )
        val group = JSONObject().put(
            "enabled",
            JSONObject().put("t", "b").put("v", true),
        )
        assertTrue(ConfigBackup.applyPrefs(prefs, group))
        assertEquals(true, prefs.all["enabled"])
        assertEquals("""{"mediaUserToken":"giu-lai"}""", prefs.all["apple_music_auth"])
    }

    @Test
    fun `sensitive string in import file is not applied`() {
        val prefs = FakePrefs(mutableMapOf<String, Any>("enabled" to true))
        val group = JSONObject()
            .put("enabled", JSONObject().put("t", "b").put("v", false))
            .put("qq_token", JSONObject().put("t", "s").put("v", "lo-token"))
        assertTrue(ConfigBackup.applyPrefs(prefs, group))
        assertEquals(false, prefs.all["enabled"])
        assertFalse(prefs.all.containsKey("qq_token"))
    }

    @Test
    fun `import keeps keys absent from the file`() {
        // Nhập chỉ ghi đè từng key có trong file, không clear() toàn bộ nhóm.
        val prefs = FakePrefs(
            mutableMapOf<String, Any>(
                "enabled" to true,
                "other_key" to "giu-lai",
                "count" to 7,
            ),
        )
        val group = JSONObject()
            .put("enabled", JSONObject().put("t", "b").put("v", false))
        assertTrue(ConfigBackup.applyPrefs(prefs, group))
        assertEquals(false, prefs.all["enabled"])
        assertEquals("giu-lai", prefs.all["other_key"])
        assertEquals(7, prefs.all["count"])
    }

    @Test
    fun `config group keeps enabled when file lacks it`() {
        val prefs = FakePrefs(mutableMapOf<String, Any>("enabled" to true))
        val group = JSONObject()
            .put("other_key", JSONObject().put("t", "s").put("v", "moi"))
        assertTrue(ConfigBackup.applyPrefs(prefs, group, "config"))
        assertEquals(true, prefs.all["enabled"])
        assertEquals("moi", prefs.all["other_key"])
    }

    @Test
    fun `export merges local and service coogle prefs with service winning`() {
        // Ca lỗi v1.8.0: file local chỉ có 8 key companion, service (daemon
        // LSPosed) có đủ 12 toggle — export phải ra đủ 12 toggle, service
        // thắng khi khác nhau, local chỉ lấp key service thiếu.
        val local = FakePrefs(
            mutableMapOf<String, Any>(
                "hey_google" to false,
                "android_auto" to true,
                "live_caption" to true,
                "hey_blocked" to false,
                "auto_blocked" to false,
                "caption_blocked" to false,
                "companion_ready" to true,
                "companion_known" to true,
            ),
        )
        val service = FakePrefs(
            mutableMapOf<String, Any>(
                "hey_google" to true,
                "navigation" to true,
                "search_bar" to false,
                "lens" to true,
                "action_button_lens" to false,
                "gallery_lens" to true,
                "wallet" to false,
                "android_auto" to true,
                "live_caption" to true,
                "quick_entries" to false,
                "gms" to true,
                "google_entry" to false,
            ),
        )
        val merged = ConfigBackup.mergeRemoteGroupJson("coogle", local, service)
        assertTrue(merged != null)
        // Đủ 12 toggle + 5 key chỉ local có (blocked/ready/known).
        assertEquals(17, merged!!.length())
        // Service thắng khi khác nhau (local hey_google=false đã cũ).
        assertEquals(true, merged.getJSONObject("hey_google").getBoolean("v"))
        assertEquals(true, merged.getJSONObject("gms").getBoolean("v"))
        assertEquals(true, merged.getJSONObject("navigation").getBoolean("v"))
        assertEquals(false, merged.getJSONObject("wallet").getBoolean("v"))
        // Local lấp key service thiếu.
        assertEquals(true, merged.getJSONObject("companion_ready").getBoolean("v"))
        assertEquals(false, merged.getJSONObject("hey_blocked").getBoolean("v"))
    }

    @Test
    fun `export falls back to local when service is missing or empty`() {
        val local = FakePrefs(mutableMapOf<String, Any>("hey_google" to true))
        val fromNull = ConfigBackup.mergeRemoteGroupJson("coogle", local, null)
        assertTrue(fromNull != null)
        assertEquals(true, fromNull!!.getJSONObject("hey_google").getBoolean("v"))
        val fromEmpty = ConfigBackup.mergeRemoteGroupJson(
            "coogle",
            local,
            FakePrefs(mutableMapOf()),
        )
        assertTrue(fromEmpty != null)
        assertEquals(true, fromEmpty!!.getJSONObject("hey_google").getBoolean("v"))
        assertEquals(
            null,
            ConfigBackup.mergeRemoteGroupJson(
                "coogle",
                FakePrefs(mutableMapOf()),
                FakePrefs(mutableMapOf()),
            ),
        )
    }

    @Test
    fun `describe names missing remote groups`() {
        val text = JSONObject()
            .put("format", "coloros-plus-config")
            .put("schema", 1)
            .put("versionName", "1.7.8")
            .put("exportedAt", "2026-12-31T00:00:00")
            .put("localPrefs", JSONObject())
            .put("remotePrefs", JSONObject())
            .put(
                "missingRemoteGroups",
                org.json.JSONArray().put("colortweaks_prefs").put("capsule"),
            )
            .toString()
        val desc = ConfigBackup.describe(text)
        assertTrue(desc != null)
        assertTrue(desc!!.contains("colortweaks_prefs"))
        assertTrue(desc.contains("capsule"))
    }

    @Test
    fun `auto backup guard keeps old backup when new export loses remote groups`() {
        // Ca lỗi v1.8.1: export lúc module tắt thiếu cả 5 nhóm remote — bản
        // mới đó không được ghi đè bản auto-backup tốt cũ.
        val old = JSONObject()
            .put("format", "coloros-plus-config")
            .put("schema", 1)
            .put(
                "remotePrefs",
                JSONObject()
                    .put("coogle", JSONObject().put("gms", JSONObject().put("t", "b").put("v", true)))
                    .put("capsule", JSONObject().put("enabled", JSONObject().put("t", "b").put("v", true))),
            )
            .toString()
        val worse = JSONObject()
            .put("format", "coloros-plus-config")
            .put("schema", 1)
            .put("remotePrefs", JSONObject())
            .put(
                "missingRemoteGroups",
                org.json.JSONArray().put("coogle").put("capsule"),
            )
            .toString()
        assertTrue(ConfigBackup.newAutoBackupIsWorse(old, worse))
        // Bản mới đủ nhóm thì không tệ hơn — ghi đè như cũ.
        val fine = JSONObject()
            .put("format", "coloros-plus-config")
            .put("schema", 1)
            .put(
                "remotePrefs",
                JSONObject()
                    .put("coogle", JSONObject().put("gms", JSONObject().put("t", "b").put("v", true)))
                    .put("capsule", JSONObject().put("enabled", JSONObject().put("t", "b").put("v", true))),
            )
            .toString()
        assertFalse(ConfigBackup.newAutoBackupIsWorse(old, fine))
        // Không có bản cũ, hoặc bản cũ hỏng/không có remote thì ghi như cũ.
        assertFalse(ConfigBackup.newAutoBackupIsWorse(null, worse))
        assertFalse(ConfigBackup.newAutoBackupIsWorse("khong-phai-json", worse))
        val oldNoRemote = JSONObject()
            .put("format", "coloros-plus-config").put("schema", 1)
            .put("remotePrefs", JSONObject()).toString()
        assertFalse(ConfigBackup.newAutoBackupIsWorse(oldNoRemote, worse))
        // Bản mới thiếu nhóm mà bản cũ cũng không có thì không tệ hơn.
        val worseOther = JSONObject()
            .put("format", "coloros-plus-config")
            .put("schema", 1)
            .put("remotePrefs", JSONObject())
            .put(
                "missingRemoteGroups",
                org.json.JSONArray().put("config"),
            )
            .toString()
        assertFalse(ConfigBackup.newAutoBackupIsWorse(old, worseOther))
    }

    @Test
    fun `dns host validation matches tb sh valid_host`() {
        assertTrue(ConfigBackup.isValidDnsHost("dns.google"))
        assertTrue(ConfigBackup.isValidDnsHost("one.one.one.one"))
        assertTrue(ConfigBackup.isValidDnsHost("b31f13.dns.nextdns.io"))
        assertFalse(ConfigBackup.isValidDnsHost("1.1.1.1"))
        assertFalse(ConfigBackup.isValidDnsHost("localhost"))
        assertFalse(ConfigBackup.isValidDnsHost(""))
        assertFalse(ConfigBackup.isValidDnsHost("a..b"))
        assertFalse(ConfigBackup.isValidDnsHost("-bad.example.com"))
        assertFalse(ConfigBackup.isValidDnsHost("bad host.example.com"))
    }

    @Test
    fun `describe warns guard images are not in the backup`() {
        val text = JSONObject()
            .put("format", "coloros-plus-config")
            .put("schema", 1)
            .put("versionName", "1.8.2")
            .put("exportedAt", "2026-12-31T00:00:00")
            .put("localPrefs", JSONObject())
            .put("remotePrefs", JSONObject())
            .put("guardProfileMeta", JSONObject().put("init_boot", JSONObject()))
            .toString()
        val desc = ConfigBackup.describe(text)
        assertTrue(desc != null)
        assertTrue(desc!!.contains(".img"))
    }

    @Test
    fun `import drops repos the user unfollowed, keeps the rest`() {
        val tracked = JSONArray().apply {
            put(JSONObject().put("owner", "Chungchuyen").put("repo", "OnePlus-Ace3V"))
            put(JSONObject().put("owner", "renosang").put("repo", "Oneplus-Guard"))
            put(JSONObject().put("owner", "Luckyumimi").put("repo", "Color-lyric"))
            put(JSONObject().put("owner", "Chungchuyen").put("repo", "AppPatcher"))
        }
        val untracked = setOf("renosang/oneplus-guard", "luckyumimi/color-lyric")
        val kept = ConfigBackup.filterUntrackedTracked(tracked) { owner, repo ->
            "${owner.lowercase()}/${repo.lowercase()}" in untracked
        }
        assertEquals(2, kept.length())
        assertEquals("OnePlus-Ace3V", kept.getJSONObject(0).optString("repo"))
        assertEquals("AppPatcher", kept.getJSONObject(1).optString("repo"))
    }

    @Test
    fun `import keeps tracked entries without owner or repo`() {
        val tracked = JSONArray().apply {
            put(JSONObject().put("name", "khong-ro-chu"))
            put(JSONObject().put("owner", "Chungchuyen").put("repo", "OnePlus-Ace3V"))
        }
        // Vị từ "mọi repo đều đã bỏ theo dõi": mục có đủ owner/repo bị
        // loại, mục không rõ chủ (không ghép được với danh sách bỏ theo
        // dõi) vẫn được giữ — tránh mất dữ liệu vì không xác định được.
        val kept = ConfigBackup.filterUntrackedTracked(tracked) { _, _ -> true }
        assertEquals(1, kept.length())
        assertEquals("khong-ro-chu", kept.getJSONObject(0).optString("name"))
    }

    @Test
    fun `coogle pending remote keeps typed flags and applies late`() {
        // Lỗi v1.8.6: pendingRemote dùng chung obj với nhóm coogle, cờ
        // companion ghi Boolean trần làm localMatchesImported hỏng cả
        // nhóm khi LSPosed bind muộn.
        val obj = JSONObject()
            .put("hey_google", JSONObject().put("t", "b").put("v", true))
            .put("gms", JSONObject().put("t", "b").put("v", true))
            .put("hey_blocked", JSONObject().put("t", "b").put("v", true))
        val pending = ConfigBackup.copyGroupJson(obj)
        ConfigBackup.markCoogleCompanionApplied(obj)
        ConfigBackup.markCoogleCompanionApplied(pending)
        // Ghi đè obj gốc sau đó không làm hỏng bản sao chờ retry.
        obj.put("gms", false)
        val local = FakePrefs(
            mutableMapOf<String, Any>(
                "hey_google" to true, "gms" to true, "hey_blocked" to false,
                "auto_blocked" to false, "caption_blocked" to false,
                "companion_ready" to true, "companion_known" to true,
            ),
        )
        assertTrue(ConfigBackup.localMatchesImported(local, pending, "coogle"))
        val remote = FakePrefs(mutableMapOf())
        assertTrue(ConfigBackup.applyPrefs(remote, pending, "coogle"))
        assertEquals(true, remote.all["hey_google"])
        assertEquals(false, remote.all["hey_blocked"])
        assertEquals(true, remote.all["companion_ready"])
    }

    @Test
    fun `root flag absent is off only when verified, unreadable keeps current`() {
        val missing = JSONArray().put("fw_enabled").put("keepon.saved")
        val unreadable = JSONArray().put("fw_enabled")
        val empty = JSONObject()
        // Vắng mặt đã kiểm chứng bằng root = tắt thật.
        assertEquals(
            ConfigBackup.RootFlagAction.OFF,
            ConfigBackup.rootFlagAction("fw_enabled", empty, missing, null, true),
        )
        // Không đọc được lúc xuất (thiếu root) = giữ nguyên, không gỡ.
        assertEquals(
            ConfigBackup.RootFlagAction.KEEP_UNKNOWN,
            ConfigBackup.rootFlagAction("fw_enabled", empty, missing, unreadable, true),
        )
        // Bản cũ không có dấu kiểm chứng: missing có thể là thiếu root.
        assertEquals(
            ConfigBackup.RootFlagAction.KEEP_UNKNOWN,
            ConfigBackup.rootFlagAction("fw_enabled", empty, missing, null, false),
        )
        // Thiếu hẳn rootFiles/missingRootFiles: giữ nguyên.
        assertEquals(
            ConfigBackup.RootFlagAction.KEEP_UNKNOWN,
            ConfigBackup.rootFlagAction("keepon.saved", null, null, null, false),
        )
        // Có file = bật.
        assertEquals(
            ConfigBackup.RootFlagAction.ON,
            ConfigBackup.rootFlagAction(
                "fw_enabled", JSONObject().put("fw_enabled", "1"), missing, null, true,
            ),
        )
    }

    @Test
    fun `describe warns when root files unreadable or unknown`() {
        fun backup(extra: JSONObject.() -> Unit): String = JSONObject()
            .put("format", "coloros-plus-config").put("schema", 1)
            .put("versionName", "1.8.7").put("exportedAt", "2027-01-01T00:00:00")
            .put("localPrefs", JSONObject()).put("remotePrefs", JSONObject())
            .apply(extra).toString()
        val unreadable = ConfigBackup.describe(backup {
            put("rootFiles", JSONObject())
            put("rootFilesKnown", false)
            put("unreadableRootFiles", JSONArray().put("fw_enabled"))
        })
        assertTrue(unreadable!!.contains("Thiếu quyền root"))
        assertTrue(unreadable.contains("fw_enabled"))
        val unknown = ConfigBackup.describe(backup { })
        assertTrue(unknown!!.contains("không rõ trạng thái file cấu hình root"))
        val known = ConfigBackup.describe(backup {
            put("rootFiles", JSONObject().put("fw_enabled", "1"))
            put("rootFilesKnown", true)
        })
        assertFalse(known!!.contains("Thiếu quyền root"))
        assertFalse(known.contains("không rõ trạng thái"))
    }

    @Test
    fun `auto backup guard covers root download guard and font`() {
        fun base(): JSONObject = JSONObject()
            .put("format", "coloros-plus-config").put("schema", 1)
            .put("remotePrefs", JSONObject())
            .put("rootFiles", JSONObject().put("fw_enabled", "1"))
            .put("rootFilesKnown", true)
            .put("trackedApps", JSONArray().put(JSONObject().put("owner", "a").put("repo", "b")))
            .put("untrackedRepos", JSONArray().put("c/d"))
            .put("guardProfileMeta", JSONObject().put("init_boot", JSONObject()))
            .put("customLyricFont", JSONObject().put("id", "x"))
        val old = base().toString()
        // Mất trạng thái root (thiếu root lúc xuất).
        assertTrue(ConfigBackup.newAutoBackupIsWorse(old, base()
            .put("rootFilesKnown", false).toString()))
        assertTrue(ConfigBackup.newAutoBackupIsWorse(old, base()
            .put("unreadableRootFiles", JSONArray().put("fw_enabled")).toString()))
        // Tắt chặn mạng thật (vắng mặt đã kiểm chứng) không tệ hơn.
        assertFalse(ConfigBackup.newAutoBackupIsWorse(old, base()
            .put("rootFiles", JSONObject())
            .put("missingRootFiles", JSONArray().put("fw_enabled")).toString()))
        // Mất danh sách tải xuống / repo đã bỏ / Guard meta / font.
        assertTrue(ConfigBackup.newAutoBackupIsWorse(old, base()
            .apply { remove("trackedApps") }.toString()))
        assertTrue(ConfigBackup.newAutoBackupIsWorse(old, base()
            .apply { remove("untrackedRepos") }.toString()))
        assertTrue(ConfigBackup.newAutoBackupIsWorse(old, base()
            .apply { remove("guardProfileMeta") }.toString()))
        assertTrue(ConfigBackup.newAutoBackupIsWorse(old, base()
            .apply { remove("customLyricFont") }.toString()))
        // Danh sách rỗng tường minh là lựa chọn người dùng.
        assertFalse(ConfigBackup.newAutoBackupIsWorse(old, base()
            .put("trackedApps", JSONArray()).toString()))
        assertFalse(ConfigBackup.newAutoBackupIsWorse(old, base().toString()))
    }

    @Test
    fun `untracked repos merge is union normalized`() {
        val merged = ConfigBackup.mergeUntrackedRepos(
            JSONArray().put("Owner/Repo").put("a/b"),
            JSONArray().put("owner/repo").put("C/D").put("khong-co-gach"),
        )
        assertEquals(3, merged.length())
        val values = (0 until merged.length()).map { merged.optString(it) }.toSet()
        assertEquals(setOf("owner/repo", "a/b", "c/d"), values)
        assertEquals(0, ConfigBackup.mergeUntrackedRepos(null, null).length())
    }

    @Test
    fun `fcmfix update broadcast action matches ConfigStore`() {
        assertEquals(
            "com.oneplus.ace3v.update.config",
            ConfigBackup.fcmfixUpdateAction("com.oneplus.ace3v"),
        )
    }

    @Test
    fun `config round trip typed values survive export shape`() {
        // Round-trip dạng xuất: prefs -> {t,v} -> nhập vào prefs trống.
        val group = JSONObject()
            .put("enabled", JSONObject().put("t", "b").put("v", false))
            .put("allowList", JSONObject().put("t", "ss")
                .put("v", JSONArray().put("com.example.app")))
        val prefs = FakePrefs(mutableMapOf())
        assertTrue(ConfigBackup.applyPrefs(prefs, group, "config"))
        assertEquals(false, prefs.all["enabled"])
        assertEquals(setOf("com.example.app"), prefs.all["allowList"])
    }

    @Test
    fun `encrypted config export round trips and wrong password is rejected`() {
        val json = """{"format":"coloros-plus-config","schema":1,"localPrefs":{}}"""
        val cipher = ConfigBackup.encryptExport(json, "mat-khau-dung-123".toCharArray())
        assertTrue(ConfigBackup.isEncryptedExport(cipher))
        assertFalse(cipher.toString(Charsets.UTF_8).contains("coloros-plus-config"))
        assertEquals(
            json,
            ConfigBackup.decryptExport(cipher, "mat-khau-dung-123".toCharArray()),
        )
        assertThrows(BackupCrypto.WrongPasswordException::class.java) {
            ConfigBackup.decryptExport(cipher, "mat-khau-sai-123".toCharArray())
        }
    }

    @Test
    fun `old plain config json is not mistaken for encrypted export`() {
        val json = """{"format":"coloros-plus-config","schema":1,"localPrefs":{},"remotePrefs":{}}"""
        assertFalse(ConfigBackup.isEncryptedExport(json.toByteArray(Charsets.UTF_8)))
        assertTrue(ConfigBackup.describe(json) != null)
    }

    /** SharedPreferences giả lập tối thiểu cho applyPrefs trên JVM. */
    private class FakePrefs(
        private val data: MutableMap<String, Any>,
    ) : SharedPreferences {
        override fun getAll(): MutableMap<String, *> = HashMap(data)
        override fun getString(key: String?, defValue: String?): String? =
            data[key] as? String ?: defValue
        override fun getStringSet(
            key: String?,
            defValues: MutableSet<String>?,
        ): MutableSet<String>? =
            (data[key] as? Set<*>)?.map { it.toString() }?.toMutableSet() ?: defValues
        override fun getInt(key: String?, defValue: Int): Int =
            data[key] as? Int ?: defValue
        override fun getLong(key: String?, defValue: Long): Long =
            data[key] as? Long ?: defValue
        override fun getFloat(key: String?, defValue: Float): Float =
            data[key] as? Float ?: defValue
        override fun getBoolean(key: String?, defValue: Boolean): Boolean =
            data[key] as? Boolean ?: defValue
        override fun contains(key: String?): Boolean = data.containsKey(key)
        override fun edit(): SharedPreferences.Editor = FakeEditor()
        override fun registerOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener?,
        ) = Unit
        override fun unregisterOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener?,
        ) = Unit

        private inner class FakeEditor : SharedPreferences.Editor {
            private val staged = HashMap<String, Any?>(data)
            override fun putString(
                key: String?,
                value: String?,
            ): SharedPreferences.Editor = apply { if (key != null) staged[key] = value }
            override fun putStringSet(
                key: String?,
                values: MutableSet<String>?,
            ): SharedPreferences.Editor = apply { if (key != null) staged[key] = values }
            override fun putInt(key: String?, value: Int): SharedPreferences.Editor =
                apply { if (key != null) staged[key] = value }
            override fun putLong(key: String?, value: Long): SharedPreferences.Editor =
                apply { if (key != null) staged[key] = value }
            override fun putFloat(key: String?, value: Float): SharedPreferences.Editor =
                apply { if (key != null) staged[key] = value }
            override fun putBoolean(
                key: String?,
                value: Boolean,
            ): SharedPreferences.Editor = apply { if (key != null) staged[key] = value }
            override fun remove(key: String?): SharedPreferences.Editor =
                apply { staged.remove(key) }
            override fun clear(): SharedPreferences.Editor = apply { staged.clear() }
            override fun commit(): Boolean {
                data.clear()
                for ((key, value) in staged) if (value != null) data[key] = value
                return true
            }
            override fun apply() {
                commit()
            }
        }
    }
}
