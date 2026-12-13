package com.photonpulse.launcher

import com.photonpulse.core.catalog.HttpNet
import com.photonpulse.core.engine.Engine

/**
 * Katalog için küçük HTTP istemcisi (v6.2: ppl-core HttpNet). Yalnız https; yönlendirmeler elle izlenir, jar indirmeleri
 * *.modrinth.com dışına çıkamaz, gövdeler sınırlı. Kimlik ya da kişisel bilgi gönderilmez; User-Agent genel uygulama adıdır.
 */
object PplNet : HttpNet("PhotonPulseLauncher/${Engine.VERSION} (Android)")
