package com.photonpulse.launcher

import android.app.ActivityManager
import android.app.ActivityManager.RunningAppProcessInfo
import android.content.Context
import android.os.Process
import android.os.SystemClock
import android.util.Log
import com.movtery.zalithlauncher.coroutine.TaskSystem
import com.movtery.zalithlauncher.keepalive.TaskKeepAlive
import com.photonpulse.core.sleep.SleepPolicy

/**
 * 7.1: oyun açıkken launcher uykusu (masaüstündeki "oyun açıkken launcher döngüsü durur"un Android karşılığı).
 *
 * Oyun kendi `:game` sürecinde çalışır; Zalith launcher'ı (ana süreç) oyun başlarken kapatır ama süreç bellekte
 * kalır: Compose, görsel önbellekleri, koroutin havuzları ve JVM yığını telefonda yüzlerce MB tutar. Oyun bittiğinde
 * VMActivity launcher'ı zaten sıfırdan başlatır (ProcessPhoenix.triggerRebirth), yani ana sürecin bellekteki hiçbir
 * durumu oyun sonrasında kullanılmaz. Bu yüzden oyun öne geçip kararlı hale gelince ana süreç kendini tamamen kapatır:
 * işlemci uyanması sıfır, belleğin tamamı oyuna (ve Android'in düşük bellek katiline karşı oyunun sürecine) kalır.
 *
 * Güvenlik: indirme/kurulum görevi (TaskSystem, TaskKeepAlive) ya da uygulama güncellemesi sürerken kapanmaz,
 * bitmesini bekler. Oyun süreci öne hiç geçmezse (başlatma hatası) hiçbir şey yapılmaz; launcher açık kalır.
 * Karar mantığı saf Kotlin'dedir ve birim testlidir ([SleepPolicy]).
 */
object PplGameSleep {
    private const val TAG = "PPL/Uyku"
    @Volatile private var armed = false

    /** Oyun başlatılırken ana süreçten çağrılır (GameLaunchFlow, runGame'den hemen önce). */
    fun arm(context: Context) {
        val app = context.applicationContext
        if (!PplPrefs(app).launcherSleep || armed) return
        armed = true
        Thread({
            try {
                watch(app)
            } catch (t: Throwable) {
                Log.w(TAG, "uyku izleyicisi", t)
            } finally {
                armed = false
            }
        }, "ppl-uyku").apply {
            isDaemon = true
            priority = Thread.MIN_PRIORITY
        }.start()
    }

    private fun watch(app: Context) {
        val am = app.getSystemService(ActivityManager::class.java) ?: return
        val me = Process.myPid()
        val gameName = app.packageName + ":game"
        val policy = SleepPolicy()
        val start = SystemClock.elapsedRealtime()
        while (true) {
            SystemClock.sleep(SleepPolicy.POLL_MS)
            val procs = am.runningAppProcesses.orEmpty()
            val game = procs.firstOrNull { it.processName == gameName }
            val self = procs.firstOrNull { it.pid == me }
            val busy = TaskSystem.tasksFlow.value.isNotEmpty() || TaskKeepAlive.count > 0 || PplUpdater.busy
            val d = policy.step(
                elapsedMs = SystemClock.elapsedRealtime() - start,
                gameAlive = game != null,
                gameForeground = game != null && game.importance <= RunningAppProcessInfo.IMPORTANCE_FOREGROUND,
                launcherVisible = self != null && self.importance <= RunningAppProcessInfo.IMPORTANCE_VISIBLE,
                busy = busy,
            )
            when (d) {
                SleepPolicy.Decision.WAIT -> Unit
                SleepPolicy.Decision.GIVE_UP -> {
                    Log.i(TAG, "oyun öne geçmedi ya da launcher yeniden açıldı: uyku iptal")
                    return
                }
                SleepPolicy.Decision.SLEEP -> {
                    Log.i(TAG, "oyun öne geçti, iş yok: launcher süreci kapanıyor (oyun bitince yeniden açılır)")
                    Process.killProcess(me)
                    return
                }
            }
        }
    }
}
