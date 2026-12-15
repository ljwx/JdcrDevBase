package com.jdcr.base

import android.app.Activity
import com.jdcr.jdcrbase.app.JdcrAppUtils
import com.jdcr.jdcrbase.coroutine.*
import com.jdcr.jdcrbase.datastore.JdcrDataStore as Pref
import com.jdcr.jdcrbase.device.*
import com.jdcr.jdcrbase.environment.*
import com.jdcr.jdcrbase.exception.toStackTraceText
import com.jdcr.jdcrbase.network.JdcrNetworkUtils
import com.jdcr.jdcrbase.number.to2Decimal
import com.jdcr.jdcrbase.page.*
import com.jdcr.jdcrbase.time.TimeUtils
import com.jdcr.jdcrbase.view.ClickThrottle
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first

private class Host(override val first: String) : EnvHostData {
    override val second = ""
    override val third = ""
}

private suspend fun preferenceCheck(block: suspend (String) -> String): String {
    val key = "selftest.${System.nanoTime()}"
    return try { block(key) } finally { withContext(NonCancellable) { Pref.remove(key) } }
}

internal fun baseCases(screen: Activity) = listOf(
    DemoCase("应用与设备", "启动与前台", "核对进程、版本、Activity 和前台状态") {
        withContext(Dispatchers.Main) {
            with(JdcrAppUtils) {
                check(packageName == screen.packageName && isMainProcess() && getAppContext() === screen.applicationContext)
                check(screen.toActivity().isAlive() && JdcrActivityUtils.currentActivity() === screen)
                check(screen in JdcrActivityUtils.visibleActivities() && JdcrActivityUtils.topVisibleActivity() === screen)
                check(isForeground.value)
                "$appName $versionName ($versionCode) · ${getProcessName()} · debug=$isAppDebug"
            }
        }
    },
    DemoCase("应用与设备", "硬件与系统", "设备信息、内存、存储和系统版本应可读取") {
        val model = JdcrDeviceInfo()
        val ram = JdcrDeviceUtils.getRAMInfo()
        val disk = JdcrDeviceUtils.getStorageInfo()
        check(ram.totalMem > 0 && model.APIVersion == android.os.Build.VERSION.SDK_INT)
        "${model.Model} · ${JdcrDeviceUtils.getSystemName()} · ${model.RAMTotal} GB · 存储 $disk"
    },
    DemoCase("应用与设备", "网络快照", "订阅首帧后释放监听，对照即时查询") {
        val first = JdcrNetworkUtils.observe().first()
        val now = JdcrNetworkUtils.getCurrentState()
        check(first == now) { "切网中 $first → $now，请重试" }
        now.toString()
    },
    DemoCase("偏好存储", "六种数据类型", "依次写入、读取并核对，最后删除自己的键") {
        preferenceCheck { k ->
            check(Pref.putString(k, "abc") && Pref.getString(k) == "abc")
            check(Pref.putInt(k, 42) && Pref.getInt(k) == 42)
            check(Pref.putLong(k, Long.MAX_VALUE) && Pref.getLong(k) == Long.MAX_VALUE)
            check(Pref.putBoolean(k, true) && Pref.getBoolean(k))
            check(Pref.putFloat(k, 1.5f) && Pref.getFloat(k) == 1.5f)
            check(Pref.putDouble(k, 8.125) && Pref.getDouble(k) == 8.125 && Pref.getString(k) == "8.125")
            check(Pref.put(k, 12) && Pref.get(k, 0) == 12 && Pref.remove(k))
            check(Pref.getInt(k, 7) == 7 && !Pref.put(" ", 5))
            "6 种类型、泛型、默认值及非法键均符合预期"
        }
    },
    DemoCase("偏好存储", "旧同步接口", "只在 I/O 线程调用，核对与异步接口互通") {
        preferenceCheck { k ->
            check(Pref.putStringSync(k, "ok") && Pref.getStringSync(k) == "ok")
            check(Pref.putIntSync(k, 2) && Pref.getIntSync(k) == 2)
            check(Pref.putBooleanSync(k, true) && Pref.getBooleanSync(k))
            check(Pref.putLongSync(k, 7) && Pref.getLongSync(k) == 7L)
            check(Pref.putFloatSync(k, 2f) && Pref.getFloatSync(k) == 2f)
            check(Pref.putDoubleSync(k, 3.25) && Pref.getDoubleSync(k) == 3.25)
            check(Pref.putSync(k, 4) && Pref.getSync(k, 0) == Pref.getInt(k))
            check(Pref.removeSync(k) && Pref.getString(k) == null)
            "同步写、异步读、删除通过"
        }
    },
    DemoCase("调度与工具", "协程与重复回调", "只接收第一次返回，取消子任务后作用域仍可用") {
        JdcrSafeCoroutineScope().use { scope ->
            val first = safeSuspendCancellableCoroutine<Int> { it(1); it(2) }
            val job = scope.async(start = CoroutineStart.LAZY) { 9 }
            scope.cancelChildren()
            check(job.isCancelled && first == 1 && scope.async { 42 }.await() == 42)
            scope.destroy()
            check(!scope.isActive)
            "首次回调 $first，取消与销毁通过"
        }
    },
    DemoCase("调度与工具", "时间、异常、节流", "毫秒时间往返，检查舍入、堆栈与连续点击") {
        val now = 1_700_000_000_123L
        val date = TimeUtils.format(now, true)
        check(TimeUtils.parse(date, true) == now && TimeUtils.parse("非法日期") == null)
        check(1.236f.to2Decimal() == 1.24f && "demo" in Exception("demo").toStackTraceText().orEmpty())
        val click = ClickThrottle(200)
        check(click.tryAcquire() && !click.tryAcquire())
        delay(220)
        check(click.tryAcquire())
        "$date · ${TimeUtils.format(now, "HH:mm")}"
    },
    DemoCase("调度与工具", "环境切换与恢复", "覆盖异步恢复，核对最终环境并还原原有偏好") {
        val old = Pref.getString("jdcr_app_env")
        fun init() = JdcrAppEnvUtils.initInfo(
            JdcrAppEnv.Release(Host("release"), Host("web")),
            JdcrAppEnv.Internal.Staging(Host("staging"), Host("web")),
            JdcrAppEnv.Internal.Test(Host("test"), Host("web")),
            JdcrAppEnv.Internal.Dev(Host("dev"), Host("web")), true
        )
        try {
            init()
            val result = CompletableDeferred<Boolean>()
            JdcrAppEnvUtils.changeEnv(JdcrAppEnv.Type.Dev, null)
            JdcrAppEnvUtils.changeEnv(JdcrAppEnv.Type.Test) { result.complete(it) }
            check(result.await() && JdcrAppEnvUtils.getTypeCache() == JdcrAppEnv.Type.Test)
            JdcrAppEnvUtils.destroy()
            init()
            JdcrAppEnvUtils.env.first { it.type == JdcrAppEnv.Type.Test }
            check(!JdcrAppEnvUtils.isCurrentRelease())
            "重建后恢复到 ${JdcrAppEnvUtils.getCurrent().host.first}"
        } finally {
            JdcrAppEnvUtils.destroy()
            withContext(NonCancellable) { check(Pref.putString("jdcr_app_env", old)) }
        }
    }
)
