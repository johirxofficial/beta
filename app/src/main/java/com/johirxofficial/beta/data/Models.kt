package com.johirxofficial.beta.data

import androidx.compose.runtime.Immutable

/** A single playable stream. */
@Immutable
data class Channel(
    val name: String,
    val url: String,
    val logo: String? = null,
    val group: String? = null,
    /** Extra HTTP headers required by the stream server (Referer, User-Agent, Cookie...). */
    val headers: Map<String, String> = emptyMap(),
) {
    val isLive: Boolean
        get() = url.lowercase().let { it.contains(".m3u8") || it.contains("/live") || it.contains(".ts") }

    /** Parses "(1080p)" style quality tags that IPTV playlists put in channel names. */
    val quality: String?
        get() = QUALITY_REGEX.find(name)?.groupValues?.getOrNull(1)

    companion object {
        private val QUALITY_REGEX = Regex("""\((\d{3,4}p)\)""", RegexOption.IGNORE_CASE)
    }
}

/** A category shown on the home screen. */
@Immutable
data class Category(
    val id: String,
    val name: String,
    val logo: String? = null,
    /** When set, channels are downloaded and parsed from this M3U/JSON playlist. */
    val playlistUrl: String? = null,
    /** When set, channels are already inside the categories JSON. */
    val inlineChannels: List<Channel> = emptyList(),
    /** Optional number from the API so the home screen can show a count before loading. */
    val channelCountHint: Int? = null,
    /** "country", "genre"... free form label from the API. */
    val type: String? = null,
)

/** Everything the API returns for the home screen. */
@Immutable
data class Catalog(
    val categories: List<Category> = emptyList(),
    val notices: List<String> = emptyList(),
    val update: AppUpdate? = null,
    /** Optional support handle supplied by the API, e.g. "@your_handle". */
    val supportTelegram: String? = null,
)

/** "App update" block from the JSON catalog or the GitHub releases API. */
@Immutable
data class AppUpdate(
    val latestVersion: String? = null,
    val versionCode: Int? = null,
    val apkUrl: String? = null,
    val message: String? = null,
    val sizeMb: Double? = null,
    val releaseUrl: String? = null,
) {
    fun isNewerThan(currentCode: Int): Boolean = versionCode?.let { it > currentCode } ?: false

    fun isNewerThanVersion(currentVersion: String): Boolean {
        val latest = latestVersion?.trim()?.removePrefix("v")?.removePrefix("V") ?: return false
        return compareVersions(latest, currentVersion.trim().removePrefix("v").removePrefix("V")) > 0
    }
}

/** Compares dotted numeric versions without pulling in a dependency. */
fun compareVersions(left: String, right: String): Int {
    fun parts(value: String): List<Int> =
        value.split('.', '-', '+')
            .mapNotNull { part ->
                part.dropWhile { char -> !char.isDigit() }
                    .takeWhile { char -> char.isDigit() }
                    .toIntOrNull()
            }
            .ifEmpty { listOf(0) }

    val a = parts(left)
    val b = parts(right)
    val size = maxOf(a.size, b.size)
    for (index in 0 until size) {
        val first = a.getOrElse(index) { 0 }
        val second = b.getOrElse(index) { 0 }
        if (first != second) return first.compareTo(second)
    }
    return 0
}

