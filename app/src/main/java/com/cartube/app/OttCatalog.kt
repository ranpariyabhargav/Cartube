package com.cartube.app

/**
 * Catalogue of OTT streaming services popular in India that CarTube can open.
 * Each entry opens in the same full-screen WebView player as YouTube.
 *
 * NOTE on DRM: services marked drm=true use Widevine DRM for paid content.
 * Playback of paid/subscription streams inside a WebView may be blocked by
 * the service; free/promo content generally works. YouTube works fully.
 */
data class OttService(
    val id: String,
    val name: String,
    val url: String,
    val colorHex: String,
    val usesDrm: Boolean = false
)

object OttCatalog {

    val services: List<OttService> = listOf(
        OttService(
            id = "youtube",
            name = "YouTube",
            url = "https://m.youtube.com",
            colorHex = "#FF0000"
        ),
        OttService(
            id = "hotstar",
            name = "JioHotstar",
            url = "https://www.hotstar.com/in",
            colorHex = "#1F80E0"
        ),
        OttService(
            id = "primevideo",
            name = "Prime Video",
            url = "https://www.primevideo.com",
            colorHex = "#00A8E1",
            usesDrm = true
        ),
        OttService(
            id = "netflix",
            name = "Netflix",
            url = "https://www.netflix.com/in",
            colorHex = "#E50914",
            usesDrm = true
        ),
        OttService(
            id = "jiocinema",
            name = "JioCinema",
            url = "https://www.jiocinema.com",
            colorHex = "#8B2332",
            usesDrm = true
        ),
        OttService(
            id = "sonyliv",
            name = "SonyLIV",
            url = "https://www.sonyliv.com",
            colorHex = "#F5A623",
            usesDrm = true
        ),
        OttService(
            id = "zee5",
            name = "ZEE5",
            url = "https://www.zee5.com",
            colorHex = "#8230C6",
            usesDrm = true
        ),
        OttService(
            id = "jiotv",
            name = "JioTV",
            url = "https://www.jiocinema.com/live-tv",
            colorHex = "#0F3CC9"
        ),
        OttService(
            id = "mxplayer",
            name = "MX Player",
            url = "https://www.mxplayer.in",
            colorHex = "#2A2A72"
        ),
        OttService(
            id = "airtelxstream",
            name = "Airtel Xstream",
            url = "https://www.airtelxstream.in",
            colorHex = "#E40000"
        ),
        OttService(
            id = "sunnxt",
            name = "Sun NXT",
            url = "https://www.sunnxt.com",
            colorHex = "#F7941D",
            usesDrm = true
        ),
        OttService(
            id = "erosnow",
            name = "Eros Now",
            url = "https://erosnow.com",
            colorHex = "#9A275C",
            usesDrm = true
        )
    )
}
