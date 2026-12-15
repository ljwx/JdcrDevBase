package com.jdcr.base

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.jdcr.jdcrbase.clipboard.JdcrClipboardHelper
import com.jdcr.jdcrbase.device.JdcrShakeDetector
import com.jdcr.jdcrbase.keyboard.SoftKeyboardMonitor
import com.jdcr.jdcrbase.view.setThrottleClickListener

@Composable
internal fun DeviceLab(back: () -> Unit) {
    val activity = checkNotNull(LocalActivity.current)
    BackHandler(onBack = back)
    var text by remember { mutableStateOf("") }
    var keyboard by remember { mutableStateOf("点击输入框，观察键盘高度，收起后应归零或为空") }
    var shake by remember { mutableStateOf(false) }
    var count by remember { mutableIntStateOf(0) }
    var clicks by remember { mutableIntStateOf(0) }
    var status by remember { mutableStateOf("只在点击后写入示例文字，会覆盖现有剪贴板。") }
    val clipboard = remember(activity) { JdcrClipboardHelper.create(activity) }
    val monitor = remember(activity) { SoftKeyboardMonitor(activity) { keyboard = it.toString() } }
    DisposableEffect(clipboard) { onDispose { clipboard.release() } }
    LifecycleResumeEffect(monitor) {
        monitor.start()
        onPauseOrDispose { monitor.stop() }
    }
    if (shake) LifecycleResumeEffect(activity) {
        val detector = JdcrShakeDetector { activity.runOnUiThread { count++ } }
        if (!detector.start()) { shake = false; status = "设备未提供可用的加速度计" }
        onPauseOrDispose { detector.stop() }
    }
    Scaffold { insets ->
        Column(Modifier.padding(insets).imePadding().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            TextButton(back) { Text("‹  返回自测") }
            Text("设备交互", style = MaterialTheme.typography.headlineMedium)
            Text(keyboard)
            OutlinedTextField(text, { text = it }, label = { Text("测试键盘") })
            TextButton({ monitor.refresh() }) { Text("刷新键盘状态") }
            Button({ shake = !shake }) { Text(if (shake) "停止摇动监听 · $count 次" else "开始摇动监听") }
            AndroidView(factory = { context -> android.widget.Button(context).apply {
                setThrottleClickListener(800) { clicks++ }
            } }, update = { it.text = "800 ms 节流 · 已响应 $clicks 次" })
            Text(status)
            OutlinedButton({
                status = if (clipboard.setText("Jdcr Demo") && clipboard.hasText() &&
                    clipboard.getText()?.toString() == "Jdcr Demo") "示例文字已写入并读回" else "剪贴板读写失败"
            }) { Text("覆盖剪贴板并核对") }
        }
    }
}
