package com.choomhub.app.data.place

import java.net.URI
import java.net.URLDecoder

/** What a Google Maps link says about its place: its spot (when the link carries one), and its name and address. */
data class LinkedPlace(val link: String, val lat: Double?, val lon: Double?, val name: String?, val address: String?) {
    val hasPin: Boolean get() = lat != null && lon != null
}

/**
 * Reads Google Maps links: the long ones (google.com/maps/place/..., maps.google.com/?q=...) as
 * they are, and says which short share links (maps.app.goo.gl/...) need following first.
 */
object MapsLink {

    /** The first link in pasted text (Maps' share sheet often puts the place's name before it). */
    fun find(text: String): String? = LinkInText.find(text.trim())?.value?.trimEnd('.', ',', ')')

    private fun host(url: String): String? = runCatching { URI(url).host?.lowercase() }.getOrNull()

    /** A short share link, which only says where it goes when followed. */
    fun isShort(url: String): Boolean {
        val h = host(url) ?: return false
        return h == "maps.app.goo.gl" || (h == "goo.gl" && url.contains("/maps")) || h == "g.co"
    }

    /** Google Maps, long or short. */
    fun isMaps(url: String): Boolean {
        if (!url.startsWith("https://")) return false
        val h = host(url) ?: return false
        if (isShort(url)) return true
        val google = h == "google.com" || h.endsWith(".google.com") || Regex("^(www\\.|maps\\.)?google\\.[a-z.]{2,6}$").matches(h)
        return google && (h.startsWith("maps.") || runCatching { URI(url).path.orEmpty() }.getOrDefault("").startsWith("/maps"))
    }

    /**
     * Google's own id for the business (its "CID"), when the link carries it: the second half of
     * the 0x...:0x... in the link's data or ftid, or a cid=, as a plain number.
     */
    fun cid(url: String): String? {
        query(url)["cid"]?.takeIf { it.all(Char::isDigit) && it.isNotEmpty() }?.let { return it }
        val hex = Regex("0x[0-9a-fA-F]+:0x([0-9a-fA-F]{1,16})").find(url)?.groupValues?.get(1) ?: return null
        return runCatching { java.lang.Long.toUnsignedString(java.lang.Long.parseUnsignedLong(hex, 16)) }.getOrNull()
    }

    private val LinkInText = Regex("https://\\S+")
    private val PlaceSpot = Regex("!3d(-?\\d+\\.\\d+)!4d(-?\\d+\\.\\d+)")
    private val MapCentre = Regex("@(-?\\d+\\.\\d+),(-?\\d+\\.\\d+)")
    private val coords = Regex("^\\s*(-?\\d{1,2}\\.\\d+)\\s*,\\s*(-?\\d{1,3}\\.\\d+)\\s*$")

    private fun decode(s: String) = runCatching { URLDecoder.decode(s, "UTF-8") }.getOrDefault(s).trim()

    private fun query(url: String): Map<String, String> = runCatching { URI(url).rawQuery }.getOrNull().orEmpty()
        .split("&").mapNotNull { kv -> kv.split("=", limit = 2).takeIf { it.size == 2 }?.let { it[0] to decode(it[1]) } }.toMap()

    /**
     * What a long link says. The place's own spot (!3d..!4d.. in the link's data) comes before the
     * map's centre (@lat,lon), which is only where the map was looking.
     */
    fun parse(original: String, resolved: String = original, keep: String = original): LinkedPlace {
        val url = resolved
        var lat: Double? = null
        var lon: Double? = null
        PlaceSpot.findAll(url).lastOrNull()?.let { lat = it.groupValues[1].toDouble(); lon = it.groupValues[2].toDouble() }
        val params = query(url)
        if (lat == null) {
            listOf("query", "q", "ll", "center", "destination", "daddr").firstNotNullOfOrNull { params[it]?.let(coords::find) }?.let {
                lat = it.groupValues[1].toDouble(); lon = it.groupValues[2].toDouble()
            }
        }
        if (lat == null) {
            MapCentre.find(url)?.let { lat = it.groupValues[1].toDouble(); lon = it.groupValues[2].toDouble() }
        }
        val la = lat
        val lo = lon
        if (la != null && lo != null && (la !in -90.0..90.0 || lo !in -180.0..180.0)) { lat = null; lon = null }
        // The name: /maps/place/Vishal+Mega+Mall/..., or a q= that isn't just numbers ("Name, address").
        val placePart = Regex("/maps/place/([^/@?]+)").find(url)?.groupValues?.get(1)?.let { decode(it.replace('+', ' ')) }
        val q = listOf("q", "query").firstNotNullOfOrNull { k -> params[k]?.takeIf { coords.find(it) == null && it.isNotBlank() } }
        val fromPlace = placePart?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }
        val fromQ = q?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }
        val parts = fromPlace ?: fromQ
        val name = parts?.firstOrNull()?.takeIf { coords.find(it) == null }
        val address = parts?.drop(1)?.joinToString(", ")?.ifBlank { null }
        return LinkedPlace(keep, lat, lon, name, address)
    }
}
