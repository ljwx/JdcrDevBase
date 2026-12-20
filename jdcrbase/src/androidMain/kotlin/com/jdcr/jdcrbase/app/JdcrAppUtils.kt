package com.jdcr.jdcrbase.app

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.os.Build
import android.os.Process
import androidx.annotation.MainThread
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.jdcr.jdcrbase.log.JdcrDevBaseLog
import com.jdcr.jdcrbase.page.JdcrActivityUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object JdcrAppUtils {

    private lateinit var applicationContext: Context

    val isAppDebug by lazy { (applicationContext.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0 }

    val appName by lazy {
        try {
            val packageManager = applicationContext.packageManager
            val appInfo = applicationContext.applicationInfo
            packageManager.getApplicationLabel(appInfo).toString()
        } catch (e: Exception) {
            JdcrDevBaseLog.w("获取AppName异常:", e)
            ""
        }
    }

    val versionName: String by lazy {
        try {
            getPackageInfo()?.versionName ?: ""
        } catch (e: Exception) {
            JdcrDevBaseLog.w("获取VersionName异常:", e)
            ""
        }
    }

    val versionCode: Long by lazy {
        try {
            val packageInfo = getPackageInfo()
            if (packageInfo != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    packageInfo.longVersionCode
                } else {
                    @Suppress("DEPRECATION")
                    packageInfo.versionCode.toLong()
                }
            } else {
                0L
            }
        } catch (e: Exception) {
            JdcrDevBaseLog.w("读取版本号失败", e)
            0L
        }
    }

    val packageName: String by lazy { applicationContext.packageName }

    private val _isForeground = MutableStateFlow(false)
    val isForeground: StateFlow<Boolean> = _isForeground.asStateFlow()

    internal fun installContext(context: Context) {
        applicationContext = context.applicationContext
    }

    /** 在 Application.onCreate 按需启用主进程功能。重复调用只会补装，已启用的功能持续到进程退出。 */
    @MainThread
    fun initialize(
        application: Application,
        trackForeground: Boolean = false,
        trackActivities: Boolean = false,
        captureCrashes: Boolean = false
    ) {
        installContext(application)
        if (!trackForeground && !trackActivities && !captureCrashes) return
        if (!isMainProcess()) return
        JdcrDevBaseLog.i("主进程基础功能初始化")
        if (trackForeground) ProcessLifecycleOwner.get().lifecycle.addObserver(foregroundObserver)
        if (trackActivities) JdcrActivityUtils.init(application)
        if (captureCrashes) setupCrashHandler()
    }

    fun getAppContext(): Context = applicationContext

    fun isMainProcess(): Boolean {
        return getProcessName() == applicationContext.packageName
    }

    fun getProcessName(): String? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            Application.getProcessName()
        } else {
            val pid = Process.myPid()
            val am =
                applicationContext.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            am.runningAppProcesses
                ?.firstOrNull { it.pid == pid }
                ?.processName
        }
    }

    private fun getPackageInfo(): PackageInfo? {
        return try {
            applicationContext.packageManager.getPackageInfo(applicationContext.packageName, 0)
        } catch (e: Exception) {
            JdcrDevBaseLog.w("获取PackageInfo异常:", e)
            null
        }
    }

    // Lifecycle 按观察者身份去重，重复初始化复用同一个实例。
    private val foregroundObserver by lazy {
        object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                _isForeground.value = true
                JdcrDevBaseLog.i("app进入前台")
            }

            override fun onStop(owner: LifecycleOwner) {
                _isForeground.value = false
                JdcrDevBaseLog.i("app进入后台")
            }
        }
    }

    fun restartApp() {
        val intent =
            applicationContext.packageManager.getLaunchIntentForPackage(packageName)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            } ?: return
        JdcrDevBaseLog.w("马上重启App")
        applicationContext.startActivity(intent)
        Runtime.getRuntime().exit(0)  // 或 Process.killProcess(Process.myPid())
    }

}
