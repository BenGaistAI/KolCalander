package com.ben.kolcalendar.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.ben.kolcalendar.KolApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * DEBUG BUILDS ONLY (src/debug). Exercises speech recognition from adb without touching the
 * phone; the app must be in the foreground (microphone rule).
 *
 *   adb shell am broadcast -n com.ben.kolcalendar/.debug.DebugListenReceiver [--el max 10000] [--ei times 2]
 *
 * Results are logged under the tag "DebugListen".
 */
class DebugListenReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val listener = (context.applicationContext as KolApp).container.listener
        val max = intent.getLongExtra("max", 10_000L)
        val times = intent.getIntExtra("times", 1)
        val pending = goAsync()
        CoroutineScope(Dispatchers.Main).launch {
            try {
                repeat(times) { i ->
                    val start = System.currentTimeMillis()
                    val result = listener.listen(max)
                    Log.i("DebugListen", "#${i + 1} after ${System.currentTimeMillis() - start} ms -> $result")
                }
            } finally {
                pending.finish()
            }
        }
    }
}
