package com.photonpulse.core.sleep

/**
 * 7.1 launcher uykusu: oyun açıkken ana launcher sürecinin ne zaman tamamen kapanacağına karar verir (Android'den
 * bağımsız, birim testli). Her [POLL_MS]'de bir [step] çağrılır.
 *
 * Kurallar:
 *  - Oyun süreci art arda [STABLE_POLLS] yoklamada öndeyse, launcher görünür değilse ve iş yoksa: [Decision.SLEEP].
 *  - İş (indirme, kurulum, güncelleme) sürerken beklenir; sayaç sıfırlanır.
 *  - Oyun süreci [START_TIMEOUT_MS] içinde hiç görünmezse ya da göründükten sonra kaybolursa: [Decision.GIVE_UP].
 *  - Launcher yeniden görünür olduysa (kullanıcı geri döndü): [Decision.GIVE_UP].
 *  - Toplam [MAX_WAIT_MS]'den sonra (çok uzun bir indirme): [Decision.GIVE_UP].
 */
class SleepPolicy {
    enum class Decision { WAIT, SLEEP, GIVE_UP }

    private var stable = 0
    private var gameSeen = false

    fun step(elapsedMs: Long, gameAlive: Boolean, gameForeground: Boolean, launcherVisible: Boolean, busy: Boolean): Decision {
        if (gameAlive) gameSeen = true
        if (!gameAlive) return if (gameSeen || elapsedMs >= START_TIMEOUT_MS) Decision.GIVE_UP else Decision.WAIT
        if (launcherVisible && gameSeen && stable > 0) return Decision.GIVE_UP
        if (elapsedMs >= MAX_WAIT_MS) return Decision.GIVE_UP
        if (!gameForeground || launcherVisible || busy) {
            stable = 0
            return Decision.WAIT
        }
        return if (++stable >= STABLE_POLLS) Decision.SLEEP else Decision.WAIT
    }

    companion object {
        const val POLL_MS = 2_000L
        const val STABLE_POLLS = 3
        const val START_TIMEOUT_MS = 90_000L
        const val MAX_WAIT_MS = 30 * 60_000L
    }
}
