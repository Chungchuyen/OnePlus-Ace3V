package net.rainview.colortweaks.xposed.hooks

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.Bundle
import android.util.AttributeSet
import android.util.Log
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import io.github.libxposed.api.XposedModule
import net.rainview.colortweaks.config.PrefKeys
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.lang.reflect.Proxy

object SettingsHook {
    private const val TAG = "ColorTweaks-Settings"
    private const val PKG_MANAGE_APPS = "com.android.settings.applications.manageapplications"
    private const val CLS_MANAGE_APPLICATIONS = "$PKG_MANAGE_APPS.ManageApplications"
    private const val CLS_APPLICATIONS_ADAPTER = "$CLS_MANAGE_APPLICATIONS\$ApplicationsAdapter"
    private const val CLS_APP_VIEW_HOLDER = "$PKG_MANAGE_APPS.ApplicationViewHolder"
    private const val CLS_APP_FILTER_ITEM = "$PKG_MANAGE_APPS.AppFilterItem"
    private const val CLS_APPLICATIONS_STATE = "com.oplus.settingslib.applications.ApplicationsState"
    private const val CLS_APP_ENTRY = "$CLS_APPLICATIONS_STATE\$AppEntry"
    private const val CLS_SESSION = "$CLS_APPLICATIONS_STATE\$Session"
    private const val CLS_SEARCH_RESULT_ADAPTER =
        "com.oplus.settings.feature.appmanager.ManageAppSearchResultAdapter"
    private const val CLS_SEARCH_FEATURE =
        "com.oplus.settings.feature.appmanager.ManageAppSearchFeature"
    private const val CLS_OPLUS_APP_VIEW_HOLDER =
        "com.oplus.settings.feature.appmanager.OplusApplicationViewHolder"
    private const val CLS_APP_INFO_FEATURE =
        "com.oplus.settings.feature.appmanager.AppInfoFeature"
    private const val CLS_OTA_UPDATE_CONTROLLER =
        "com.oplus.settings.feature.deviceinfo.controller.OtaUpdateController"
    private const val CLS_SOFTWARE_UPDATE_CONTROLLER =
        "com.oplus.settings.feature.othersettings.controller.SoftwareUpdatePreferenceController"
    private const val CLS_DASHBOARD_FRAGMENT =
        "com.android.settings.dashboard.DashboardFragment"
    private const val CLS_MORE_SYSTEM_SETTINGS =
        "com.oplus.settings.feature.othersettings.MoreSystemSettingsFragment"
    private const val CLS_SETTING_JUMP_PREF =
        "com.oplus.settings.widget.preference.SettingJumpPreference"
    private const val CLS_SETTINGS_PREF_CATEGORY =
        "com.oplus.settings.widget.preference.SettingsPreferenceCategory"
    private const val CLS_COUI_PREF_CATEGORY =
        "com.coui.appcompat.preference.COUIPreferenceCategory"
    private const val CLS_PREFERENCE = "androidx.preference.Preference"
    private const val CLS_PREF_CATEGORY = "androidx.preference.PreferenceCategory"
    private const val CLS_ON_PREF_CLICK_LISTENER =
        "androidx.preference.Preference\$OnPreferenceClickListener"

    // Quick Toolbox: module đã gộp vào APK com.quicktoolbox.kt
    private const val MODULE_PKG = "com.oneplus.ace3v"
    private const val MODULE_MAIN_ACTIVITY = "net.rainview.colortweaks.MainActivity"
    private const val KEY_MODULE_ENTRY_CATEGORY = "colortweaks_module_entry_category"
    private const val KEY_MODULE_ENTRY_PREF = "colortweaks_module_entry"

    private const val LIST_TYPE_MAIN = 0
    private const val KEY_OTA_UPDATE_CARD = "key_ota_update"
    private const val AVAILABILITY_AVAILABLE = 0
    private const val AVAILABILITY_UNSUPPORTED_ON_DEVICE = 3
    private const val AVAILABILITY_DISABLED_FOR_USER = 4
    private const val FLAG_SESSION_REQUEST_SIZES = 4
    private const val VIEW_TYPE_BUTTON_TEAM = 106
    private const val VIEW_TYPE_NULL = 107
    private const val VIEW_TYPE_HEADER = 2

    fun init(
        module: XposedModule,
        classLoader: ClassLoader,
        isDefaultShowSystemAppsEnabled: () -> Boolean,
        isShowAppSizeEnabled: () -> Boolean,
        isDisableAppWithoutPasswordEnabled: () -> Boolean,
        getOtaCardMode: () -> Int,
        getSystemUpdateMode: () -> Int,
        isShowModuleEntryEnabled: () -> Boolean,
    ) {
        hookDefaultShowSystemApps(module, classLoader, isDefaultShowSystemAppsEnabled)
        hookShowAppSize(module, classLoader, isShowAppSizeEnabled)
        hookDisableAppWithoutPassword(module, classLoader, isDisableAppWithoutPasswordEnabled)
        hookOtaVisibility(module, classLoader, getOtaCardMode, getSystemUpdateMode)
        EmbeddedActivityHost.init(module)
        hookTopLevelModuleEntry(module, classLoader, isShowModuleEntryEnabled)
    }

    private fun hookOtaVisibility(
        module: XposedModule,
        classLoader: ClassLoader,
        getOtaCardMode: () -> Int,
        getSystemUpdateMode: () -> Int,
    ) {
        runCatching {
            val clazz = classLoader.loadClass(CLS_OTA_UPDATE_CONTROLLER)
            val softwareUpdateClass = runCatching {
                classLoader.loadClass(CLS_SOFTWARE_UPDATE_CONTROLLER)
            }.getOrNull()
            val method = clazz.getDeclaredMethod("getAvailabilityStatus")
            val prefKeyField = generateSequence<Class<*>>(clazz) { it.superclass }
                .firstNotNullOfOrNull { cls ->
                    runCatching { cls.getDeclaredField("mPreferenceKey").apply { isAccessible = true } }.getOrNull()
                }

            module.hook(method).intercept { chain ->
                val status = chain.proceed() as Int
                val instance = chain.thisObject ?: return@intercept status
                val mode = when {
                    instance.javaClass == clazz &&
                        (prefKeyField == null || prefKeyField.get(instance) == KEY_OTA_UPDATE_CARD) -> getOtaCardMode()
                    softwareUpdateClass != null && instance.javaClass == softwareUpdateClass -> getSystemUpdateMode()
                    else -> return@intercept status
                }
                resolveAvailabilityMode(mode, status)
            }
            module.log(Log.INFO, TAG, "Hooked $CLS_OTA_UPDATE_CONTROLLER.getAvailabilityStatus()")
        }.onFailure {
            module.log(Log.ERROR, TAG, "Failed to hook $CLS_OTA_UPDATE_CONTROLLER.getAvailabilityStatus()", it)
        }
    }

    private fun resolveAvailabilityMode(mode: Int, originalStatus: Int): Int = when (mode) {
        PrefKeys.OTA_CARD_MODE_FORCE_SHOW -> {
            if (originalStatus != AVAILABILITY_DISABLED_FOR_USER) AVAILABILITY_AVAILABLE else originalStatus
        }
        PrefKeys.OTA_CARD_MODE_FORCE_HIDE -> AVAILABILITY_UNSUPPORTED_ON_DEVICE
        else -> originalStatus
    }

    private fun hookDisableAppWithoutPassword(
        module: XposedModule,
        classLoader: ClassLoader,
        isEnabled: () -> Boolean,
    ) {
        runCatching {
            val clazz = classLoader.loadClass(CLS_APP_INFO_FEATURE)
            val method = clazz.declaredMethods.firstOrNull {
                it.name == "runKeyguardConfirmation" && it.parameterCount == 3
            } ?: error("runKeyguardConfirmation method not found")

            module.hook(method).intercept { chain ->
                if (isEnabled()) false else chain.proceed()
            }
            module.log(Log.INFO, TAG, "Hooked $CLS_APP_INFO_FEATURE.runKeyguardConfirmation")
        }.onFailure {
            module.log(Log.ERROR, TAG, "Failed to hook $CLS_APP_INFO_FEATURE.runKeyguardConfirmation", it)
        }
    }

    private fun hookDefaultShowSystemApps(
        module: XposedModule,
        classLoader: ClassLoader,
        isEnabled: () -> Boolean,
    ) {
        runCatching {
            val clazz = classLoader.loadClass(CLS_MANAGE_APPLICATIONS)
            val onCreateMethod = clazz.getDeclaredMethod("onCreate", Bundle::class.java)
            val listTypeField = clazz.getDeclaredField("mListType").apply { isAccessible = true }
            val showSystemField = clazz.getDeclaredField("mShowSystem").apply { isAccessible = true }

            module.hook(onCreateMethod).intercept { chain ->
                val result = chain.proceed()
                if (isEnabled()) {
                    val instance = chain.thisObject
                    val savedInstanceState = chain.args.firstOrNull() as? Bundle
                    if (instance != null && savedInstanceState == null && listTypeField.getInt(instance) == LIST_TYPE_MAIN) {
                        showSystemField.setBoolean(instance, true)
                    }
                }
                result
            }
            module.log(Log.INFO, TAG, "Hooked $CLS_MANAGE_APPLICATIONS.onCreate(Bundle)")
        }.onFailure {
            module.log(Log.ERROR, TAG, "Failed to hook $CLS_MANAGE_APPLICATIONS", it)
        }
    }

    private fun hookShowAppSize(
        module: XposedModule,
        classLoader: ClassLoader,
        isEnabled: () -> Boolean,
    ) {
        runCatching {
            val manageAppsClass = classLoader.loadClass(CLS_MANAGE_APPLICATIONS)
            val adapterClass = classLoader.loadClass(CLS_APPLICATIONS_ADAPTER)
            val viewHolderClass = classLoader.loadClass(CLS_APP_VIEW_HOLDER)
            val appFilterItemClass = classLoader.loadClass(CLS_APP_FILTER_ITEM)
            val appStateClass = classLoader.loadClass(CLS_APPLICATIONS_STATE)
            val appEntryClass = classLoader.loadClass(CLS_APP_ENTRY)
            val sessionClass = classLoader.loadClass(CLS_SESSION)

            val listTypeField = manageAppsClass.getDeclaredField("mListType").apply { isAccessible = true }
            val recyclerViewField = manageAppsClass.getDeclaredField("mRecyclerView").apply { isAccessible = true }
            val getAdaptorMethod = manageAppsClass.getDeclaredMethod("getAdaptor").apply { isAccessible = true }
            val adapterManageAppsField = adapterClass.getDeclaredField("mManageApplications").apply { isAccessible = true }
            val adapterSessionField = adapterClass.getDeclaredField("mSession").apply { isAccessible = true }
            val adapterEntriesField = adapterClass.getDeclaredField("mEntries").apply { isAccessible = true }
            val sessionFlagsField = sessionClass.getDeclaredField("mFlags").apply { isAccessible = true }
            val setSessionFlagsMethod = sessionClass.getDeclaredMethod("setSessionFlags", Int::class.javaPrimitiveType)
            val summaryField = viewHolderClass.getDeclaredField("mSummary").apply { isAccessible = true }
            val sizeStrField = appEntryClass.getDeclaredField("sizeStr").apply { isAccessible = true }
            val infoField = appEntryClass.getDeclaredField("info").apply { isAccessible = true }

            val getItemViewTypeMethod = adapterClass.getDeclaredMethod("getItemViewType", Int::class.javaPrimitiveType)
            val getAppPositionMethod = adapterClass.getDeclaredMethod(
                "getApplicationPosition",
                Int::class.javaPrimitiveType,
                Int::class.javaPrimitiveType,
            )

            val adapterCtor = adapterClass.getDeclaredConstructor(
                appStateClass,
                manageAppsClass,
                appFilterItemClass,
                Bundle::class.java,
            )
            module.hook(adapterCtor).intercept { chain ->
                val result = chain.proceed()
                if (isEnabled()) {
                    val adapter = chain.thisObject ?: return@intercept result
                    val manageApps = adapterManageAppsField.get(adapter) ?: return@intercept result
                    if (listTypeField.getInt(manageApps) == LIST_TYPE_MAIN) {
                        val session = adapterSessionField.get(adapter) ?: return@intercept result
                        val currentFlags = sessionFlagsField.getInt(session)
                        setSessionFlagsMethod.invoke(session, currentFlags or FLAG_SESSION_REQUEST_SIZES)
                    }
                }
                result
            }

            val onBindMethod = adapterClass.getDeclaredMethod(
                "onBindViewHolder",
                viewHolderClass,
                Int::class.javaPrimitiveType,
            )
            module.hook(onBindMethod).intercept { chain ->
                val result = chain.proceed()
                if (!isEnabled()) return@intercept result
                val adapter = chain.thisObject ?: return@intercept result
                val manageApps = adapterManageAppsField.get(adapter) ?: return@intercept result
                if (listTypeField.getInt(manageApps) != LIST_TYPE_MAIN) return@intercept result

                val holder = chain.args[0] ?: return@intercept result
                val position = chain.args[1] as? Int ?: return@intercept result
                val viewType = getItemViewTypeMethod.invoke(adapter, position) as Int
                if (viewType == VIEW_TYPE_BUTTON_TEAM || viewType == VIEW_TYPE_NULL || viewType == VIEW_TYPE_HEADER) {
                    return@intercept result
                }

                val appPos = getAppPositionMethod.invoke(null, LIST_TYPE_MAIN, position) as Int
                val entries = adapterEntriesField.get(adapter) as? List<*> ?: return@intercept result
                if (appPos < 0 || appPos >= entries.size) return@intercept result

                bindAppSize(holder, entries[appPos], summaryField, sizeStrField, infoField)
                result
            }

            val onPackageSizeChangedMethod = adapterClass.getDeclaredMethod("onPackageSizeChanged", String::class.java)
            var getChildViewHolderMethod: Method? = null
            module.hook(onPackageSizeChangedMethod).intercept { chain ->
                val result = chain.proceed()
                if (!isEnabled()) return@intercept result
                val adapter = chain.thisObject ?: return@intercept result
                val manageApps = adapterManageAppsField.get(adapter) ?: return@intercept result
                if (listTypeField.getInt(manageApps) != LIST_TYPE_MAIN) return@intercept result

                val pkgName = chain.args.firstOrNull() as? String ?: return@intercept result
                val recyclerView = recyclerViewField.get(manageApps) as? ViewGroup ?: return@intercept result
                val entries = adapterEntriesField.get(adapter) as? List<*> ?: return@intercept result

                val matchingEntry = entries.firstOrNull { entry ->
                    val appInfo = entry?.let { infoField.get(it) as? ApplicationInfo }
                    appInfo?.packageName == pkgName
                } ?: return@intercept result

                val childVhMethod = getChildViewHolderMethod ?: recyclerView.javaClass
                    .getMethod("getChildViewHolder", View::class.java)
                    .also { getChildViewHolderMethod = it }

                for (i in 0 until recyclerView.childCount) {
                    val child = recyclerView.getChildAt(i) ?: continue
                    val vh = childVhMethod.invoke(recyclerView, child) ?: continue
                    if (!viewHolderClass.isInstance(vh)) continue
                    val summaryView = summaryField.get(vh) as? TextView ?: continue
                    if (summaryView.tag == pkgName) {
                        bindAppSize(vh, matchingEntry, summaryField, sizeStrField, infoField)
                    }
                }
                result
            }

            hookSearchLoadingFix(
                module = module,
                classLoader = classLoader,
                isEnabled = isEnabled,
                adapterClass = adapterClass,
                adapterManageAppsField = adapterManageAppsField,
                adapterEntriesField = adapterEntriesField,
                listTypeField = listTypeField,
                getAdaptorMethod = getAdaptorMethod,
            )
            hookSearchResultAdapter(module, classLoader, isEnabled, summaryField, sizeStrField, infoField)
            module.log(Log.INFO, TAG, "Hooked $CLS_APPLICATIONS_ADAPTER size display")
        }.onFailure {
            module.log(Log.ERROR, TAG, "Failed to hook app size display", it)
        }
    }

    private fun hookSearchLoadingFix(
        module: XposedModule,
        classLoader: ClassLoader,
        isEnabled: () -> Boolean,
        adapterClass: Class<*>,
        adapterManageAppsField: Field,
        adapterEntriesField: Field,
        listTypeField: Field,
        getAdaptorMethod: Method,
    ) {
        runCatching {
            val searchFeatureClass = classLoader.loadClass(CLS_SEARCH_FEATURE)
            val appEntriesField = searchFeatureClass.getDeclaredField("mAppEntries").apply { isAccessible = true }
            val refreshHintMethod = searchFeatureClass.getDeclaredMethod(
                "refreshSearchViewHint",
                ArrayList::class.java,
                Boolean::class.javaPrimitiveType,
            )
            val onLauncherInfoChangedMethod = searchFeatureClass.getDeclaredMethod("onLauncherInfoChanged")

            module.hook(onLauncherInfoChangedMethod).intercept { chain ->
                val result = chain.proceed()
                val feature = chain.thisObject ?: return@intercept result
                val entries = appEntriesField.get(feature) as? ArrayList<*>
                if (!entries.isNullOrEmpty()) {
                    refreshHintMethod.invoke(feature, entries, true)
                }
                result
            }

            val onRebuildCompleteMethod = adapterClass.getDeclaredMethod("onRebuildComplete", ArrayList::class.java)
            module.hook(onRebuildCompleteMethod).intercept { chain ->
                val result = chain.proceed()
                if (!isEnabled()) return@intercept result
                val adapter = chain.thisObject ?: return@intercept result
                val manageApps = adapterManageAppsField.get(adapter) ?: return@intercept result
                if (listTypeField.getInt(manageApps) != LIST_TYPE_MAIN) return@intercept result

                val entries = adapterEntriesField.get(adapter) as? ArrayList<*>
                if (!entries.isNullOrEmpty()) {
                    val adaptor = getAdaptorMethod.invoke(manageApps)
                    adaptor?.javaClass?.getMethod("onLauncherInfoChanged")?.invoke(adaptor)
                }
                result
            }
        }.onFailure {
            module.log(Log.ERROR, TAG, "Failed to hook search loading fix", it)
        }
    }

    private fun hookSearchResultAdapter(
        module: XposedModule,
        classLoader: ClassLoader,
        isEnabled: () -> Boolean,
        summaryField: Field,
        sizeStrField: Field,
        infoField: Field,
    ) {
        runCatching {
            val searchAdapterClass = classLoader.loadClass(CLS_SEARCH_RESULT_ADAPTER)
            val oplusHolderClass = classLoader.loadClass(CLS_OPLUS_APP_VIEW_HOLDER)
            val entriesField = searchAdapterClass.getDeclaredField("mEntries").apply { isAccessible = true }
            val onBindMethod: Method = searchAdapterClass.getDeclaredMethod(
                "onBindViewHolder",
                oplusHolderClass,
                Int::class.javaPrimitiveType,
            )

            module.hook(onBindMethod).intercept { chain ->
                val result = chain.proceed()
                if (!isEnabled()) return@intercept result
                val adapter = chain.thisObject ?: return@intercept result
                val holder = chain.args[0] ?: return@intercept result
                val position = chain.args[1] as? Int ?: return@intercept result
                val entries = entriesField.get(adapter) as? List<*> ?: return@intercept result
                if (position < 0 || position >= entries.size) return@intercept result

                bindAppSize(holder, entries[position], summaryField, sizeStrField, infoField)
                result
            }
        }.onFailure {
            module.log(Log.ERROR, TAG, "Failed to hook $CLS_SEARCH_RESULT_ADAPTER", it)
        }
    }

    private fun bindAppSize(
        holder: Any,
        appEntry: Any?,
        summaryField: Field,
        sizeStrField: Field,
        infoField: Field,
    ) {
        val summaryView = summaryField.get(holder) as? TextView ?: return
        val pkgName = (appEntry?.let { infoField.get(it) as? ApplicationInfo })?.packageName
        summaryView.tag = pkgName
        val sizeStr = appEntry?.let { sizeStrField.get(it) as? String }
        if (sizeStr.isNullOrEmpty()) {
            summaryView.visibility = View.GONE
            return
        }

        val lp = summaryView.layoutParams
        if (lp != null && lp.width != ViewGroup.LayoutParams.WRAP_CONTENT) {
            lp.width = ViewGroup.LayoutParams.WRAP_CONTENT
            if (lp is ViewGroup.MarginLayoutParams) {
                val marginEndPx = TypedValue.applyDimension(
                    TypedValue.COMPLEX_UNIT_DIP,
                    6f,
                    summaryView.resources.displayMetrics,
                ).toInt()
                if (lp.marginEnd < marginEndPx) {
                    lp.marginEnd = marginEndPx
                }
            }
            summaryView.layoutParams = lp
        }
        summaryView.maxLines = 1
        summaryView.text = sizeStr
        summaryView.visibility = View.VISIBLE
    }

    private fun hookTopLevelModuleEntry(
        module: XposedModule,
        classLoader: ClassLoader,
        isShowModuleEntryEnabled: () -> Boolean,
    ) {
        runCatching {
            val dashboardCls = classLoader.loadClass(CLS_DASHBOARD_FRAGMENT)
            val moreSystemCls = classLoader.loadClass(CLS_MORE_SYSTEM_SETTINGS)
            val onCreatePrefsMethod = findMethodUpward(
                dashboardCls,
                "onCreatePreferences",
                Bundle::class.java,
                String::class.java,
            )
            val onStartMethod = findMethodUpward(dashboardCls, "onStart") ?: return
            val getPrefScreenMethod = findMethodUpward(dashboardCls, "getPreferenceScreen") ?: return
            val getContextMethod = findMethodUpward(dashboardCls, "getContext") ?: return
            val getListViewMethod = findMethodUpward(dashboardCls, "getListView")

            val syncEntry: (Any, Boolean) -> Unit = { fragment, scrollToTopIfAdded ->
                runCatching {
                    val prefScreen = getPrefScreenMethod.invoke(fragment) ?: return@runCatching
                    val context = getContextMethod.invoke(fragment) as? Context ?: return@runCatching
                    val added = syncModuleEntryPreference(
                        context = context,
                        prefScreen = prefScreen,
                        classLoader = classLoader,
                        enabled = isShowModuleEntryEnabled(),
                    )
                    if (added && scrollToTopIfAdded && getListViewMethod != null) {
                        val listView = getListViewMethod.invoke(fragment)
                        listView?.javaClass?.getMethod("scrollToPosition", Int::class.javaPrimitiveType)
                            ?.invoke(listView, 0)
                    }
                }.onFailure {
                    Log.e(TAG, "Failed to sync ColorTweaks entry in System & Update", it)
                    module.log(Log.ERROR, TAG, "Failed to sync ColorTweaks entry in System & Update", it)
                }
            }

            if (onCreatePrefsMethod != null) {
                module.hook(onCreatePrefsMethod).intercept { chain ->
                    val result = chain.proceed()
                    val fragment = chain.thisObject
                    if (fragment != null && moreSystemCls.isInstance(fragment)) {
                        syncEntry(fragment, false)
                    }
                    result
                }
            }

            module.hook(onStartMethod).intercept { chain ->
                val result = chain.proceed()
                val fragment = chain.thisObject ?: return@intercept result
                if (moreSystemCls.isInstance(fragment)) {
                    syncEntry(fragment, true)
                }
                result
            }
            module.log(Log.INFO, TAG, "Hooked $CLS_DASHBOARD_FRAGMENT for $CLS_MORE_SYSTEM_SETTINGS")
        }.onFailure {
            module.log(Log.ERROR, TAG, "Failed to hook $CLS_MORE_SYSTEM_SETTINGS entry", it)
        }
    }

    private fun syncModuleEntryPreference(
        context: Context,
        prefScreen: Any,
        classLoader: ClassLoader,
        enabled: Boolean,
    ): Boolean {
        val prefGroupCls = prefScreen.javaClass
        val findPrefMethod = findMethodUpward(prefGroupCls, "findPreference", CharSequence::class.java)
            ?: return false
        val addPrefMethod = findMethodUpward(prefGroupCls, "addPreference", classLoader.loadClass(CLS_PREFERENCE))
            ?: return false
        val removePrefMethod = findMethodUpward(prefGroupCls, "removePreference", classLoader.loadClass(CLS_PREFERENCE))
            ?: return false
        val getCountMethod = findMethodUpward(prefGroupCls, "getPreferenceCount") ?: return false
        val getPrefAtMethod = findMethodUpward(prefGroupCls, "getPreference", Int::class.javaPrimitiveType!!) ?: return false
        val prefCls = classLoader.loadClass(CLS_PREFERENCE)
        val getKeyMethod = prefCls.getMethod("getKey")
        val getOrderMethod = prefCls.getMethod("getOrder")
        val setOrderMethod = prefCls.getMethod("setOrder", Int::class.javaPrimitiveType)

        val existingCategory = findPrefMethod.invoke(prefScreen, KEY_MODULE_ENTRY_CATEGORY)
        if (!enabled) {
            if (existingCategory != null) {
                removePrefMethod.invoke(prefScreen, existingCategory)
            }
            return false
        }

        val isVisibleMethod = runCatching { prefCls.getMethod("isVisible") }.getOrNull()
        val setVisibleMethod = runCatching {
            prefCls.getMethod("setVisible", Boolean::class.javaPrimitiveType)
        }.getOrNull()
        val prefGroupBaseCls = runCatching {
            classLoader.loadClass("androidx.preference.PreferenceGroup")
        }.getOrNull()

        val count = (getCountMethod.invoke(prefScreen) as? Int) ?: 0
        var minOrder = 0
        var hasOther = false
        val visibleOriginals = ArrayList<Any>(count)
        for (i in 0 until count) {
            val child = getPrefAtMethod.invoke(prefScreen, i) ?: continue
            val childKey = getKeyMethod.invoke(child) as? String
            if (childKey == KEY_MODULE_ENTRY_CATEGORY) continue
            val order = (getOrderMethod.invoke(child) as? Int) ?: 0
            if (!hasOther || order < minOrder) {
                minOrder = order
                hasOther = true
            }

            // Hide native PreferenceGroups whose children are all hidden (e.g. hidden Software Update)
            var isChildVisible = (isVisibleMethod?.invoke(child) as? Boolean) ?: true
            if (prefGroupBaseCls != null && prefGroupBaseCls.isInstance(child) && isVisibleMethod != null && setVisibleMethod != null) {
                val subCount = (getCountMethod.invoke(child) as? Int) ?: 0
                if (subCount > 0) {
                    var hasVisibleSub = false
                    for (j in 0 until subCount) {
                        val sub = getPrefAtMethod.invoke(child, j) ?: continue
                        if ((isVisibleMethod.invoke(sub) as? Boolean) != false) {
                            hasVisibleSub = true
                            break
                        }
                    }
                    if (!hasVisibleSub && isChildVisible) {
                        setVisibleMethod.invoke(child, false)
                        isChildVisible = false
                    } else if (hasVisibleSub && !isChildVisible) {
                        setVisibleMethod.invoke(child, true)
                        isChildVisible = true
                    }
                }
            }
            if (isChildVisible) {
                visibleOriginals.add(child)
            }
        }
        val targetOrder = minOrder - 10

        visibleOriginals.sortBy { (getOrderMethod.invoke(it) as? Int) ?: 0 }
        val firstVisibleOriginal = visibleOriginals.firstOrNull()
        val referenceOriginal = visibleOriginals.getOrNull(1)
        if (firstVisibleOriginal != null && referenceOriginal != null) {
            runCatching {
                val marginTypeField = findFieldUpward(referenceOriginal.javaClass, "mMarginTopType")
                val refMarginType = marginTypeField?.get(referenceOriginal) as? Int
                if (refMarginType != null) {
                    firstVisibleOriginal.javaClass
                        .getMethod("setMarginTopType", Int::class.javaPrimitiveType)
                        .invoke(firstVisibleOriginal, refMarginType)
                }
            }
        }

        if (existingCategory != null) {
            val currentOrder = (getOrderMethod.invoke(existingCategory) as? Int) ?: 0
            if (currentOrder != targetOrder) {
                removePrefMethod.invoke(prefScreen, existingCategory)
                setOrderMethod.invoke(existingCategory, targetOrder)
                addPrefMethod.invoke(prefScreen, existingCategory)
                return true
            }
            return false
        }

        val category = runCatching {
            instantiatePreference(classLoader.loadClass(CLS_SETTINGS_PREF_CATEGORY), context)?.also { cat ->
                runCatching {
                    cat.javaClass.getMethod("setMarginTopType", Int::class.javaPrimitiveType).invoke(cat, 1)
                }
            }
        }.getOrNull()
            ?: runCatching {
                instantiatePreference(classLoader.loadClass(CLS_COUI_PREF_CATEGORY), context)
            }.getOrNull()
            ?: instantiatePreference(classLoader.loadClass(CLS_PREF_CATEGORY), context)
            ?: return false
        prefCls.getMethod("setKey", String::class.java).invoke(category, KEY_MODULE_ENTRY_CATEGORY)
        setOrderMethod.invoke(category, targetOrder)

        val jumpPref = runCatching {
            val jumpCls = classLoader.loadClass(CLS_SETTING_JUMP_PREF)
            instantiatePreference(jumpCls, context)
        }.getOrNull() ?: instantiatePreference(prefCls, context) ?: return false

        prefCls.getMethod("setKey", String::class.java).invoke(jumpPref, KEY_MODULE_ENTRY_PREF)
        prefCls.getMethod("setTitle", CharSequence::class.java).invoke(jumpPref, "ColorTweaks")

        val listenerInterface = classLoader.loadClass(CLS_ON_PREF_CLICK_LISTENER)
        val clickListener = Proxy.newProxyInstance(
            classLoader,
            arrayOf(listenerInterface),
        ) { _, method, _ ->
            if (method.name == "onPreferenceClick") {
                if (!EmbeddedActivityHost.startEmbedded(context)) {
                    runCatching {
                        val launchIntent = context.packageManager.getLaunchIntentForPackage(MODULE_PKG)
                            ?: Intent().setClassName(MODULE_PKG, MODULE_MAIN_ACTIVITY)
                        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        context.startActivity(launchIntent)
                    }
                }
                true
            } else {
                false
            }
        }
        prefCls.getMethod("setOnPreferenceClickListener", listenerInterface)
            .invoke(jumpPref, clickListener)
        EmbeddedActivityHost.prewarm(context)

        addPrefMethod.invoke(prefScreen, category)
        val catAddPrefMethod = findMethodUpward(category.javaClass, "addPreference", prefCls) ?: return false
        catAddPrefMethod.invoke(category, jumpPref)
        return true
    }

    private fun instantiatePreference(clazz: Class<*>, context: Context): Any? {
        runCatching {
            return clazz.getConstructor(Context::class.java).newInstance(context)
        }
        runCatching {
            return clazz.getConstructor(Context::class.java, AttributeSet::class.java).newInstance(context, null)
        }
        return null
    }

    private fun findFieldUpward(startClass: Class<*>, fieldName: String): Field? {
        var cls: Class<*>? = startClass
        while (cls != null && cls != Any::class.java) {
            val field = runCatching { cls.getDeclaredField(fieldName) }.getOrNull()
            if (field != null) {
                field.isAccessible = true
                return field
            }
            cls = cls.superclass
        }
        return null
    }

    private fun findMethodUpward(
        startClass: Class<*>,
        methodName: String,
        vararg parameterTypes: Class<*>,
    ): Method? {
        var cls: Class<*>? = startClass
        while (cls != null && cls != Any::class.java) {
            val method = runCatching { cls.getDeclaredMethod(methodName, *parameterTypes) }.getOrNull()
            if (method != null) {
                method.isAccessible = true
                return method
            }
            cls = cls.superclass
        }
        return null
    }
}
