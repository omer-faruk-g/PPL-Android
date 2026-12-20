package com.photonpulse.preview

import com.photonpulse.ui.handoff.HandoffActions
import com.photonpulse.ui.handoff.HandoffUi
import com.photonpulse.ui.handoff.HandoffWorldUi
import com.photonpulse.ui.handoff.PplHandoffScreen
import java.io.File

/** 7.4 (Android) Dünya Devri önizlemeleri, gerçek telefon boyutu 851x343 dp. */
private object NoHandoff : HandoffActions {
    override fun back() {}
    override fun scanReceive() {}
    override fun scanSend(folder: String) {}
    override fun manual(folder: String, address: String, code: String) {}
    override fun cancel() {}
}

fun shots74(
    out: File, tr: Map<String, String>, en: Map<String, String>,
    shot: (File, String, Boolean, Map<String, String>, Int, Int, @androidx.compose.runtime.Composable () -> Unit) -> Unit,
) {
    val worlds = listOf(
        HandoffWorldUi("Hayatta Kalma", "148 MB", "bugün 14:02"),
        HandoffWorldUi("Kale Projesi", "62 MB", "dün"),
        HandoffWorldUi("Ada", "9 MB", "12 Ara"),
    )
    val base = HandoffUi(category = "Survival", version = "1.21.8", worlds = worlds)
    shot(out, "38-dunya-devri", true, tr, 851, 343) { PplHandoffScreen(base, NoHandoff) }
    shot(out, "39-dunya-devri-aliniyor", false, tr, 851, 343) {
        PplHandoffScreen(base.copy(phase = "transferring", direction = "receive", worldName = "Hayatta Kalma", done = 61_000_000, total = 148_000_000), NoHandoff)
    }
    shot(out, "40-dunya-devri-elle", true, tr, 851, 600) { PplHandoffScreen(base.copy(manualOpen = true), NoHandoff) }
    shot(out, "41-world-handoff-english", false, en, 851, 343) { PplHandoffScreen(base, NoHandoff) }
}
