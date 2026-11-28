package com.choomhub.app.data.place

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import com.choomhub.app.domain.model.MeetupRules
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.async
import java.net.URLEncoder
import java.net.URL
import java.net.HttpURLConnection
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

/**
 * A spot on the map: [name] is what to call it (the outlet's own name, not what was typed to find
 * it), [address] tells it apart from others with the same name.
 */
data class FoundPlace(val lat: Double, val lon: Double, val name: String?, val address: String? = null)

/**
 * Turns place names into map pins and back, and finds where you are with the phone's location
 * (only after you allow it). Free, no API key: name searches ask two places at once, Photon
 * (OpenStreetMap's shops and places, by name) and the phone's own Geocoder (addresses), and put
 * what both found together. Searches are kept to Delhi.
 */
@Singleton
class PlaceFinder @Inject constructor(@ApplicationContext private val context: Context) {

    fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /**
     * Every spot in Delhi matching [typed] (up to [PlaceRules.MAX_RESULTS], duplicates merged),
     * each with its own name and an address line. [near] puts the ones close to it first (the
     * phone's last known spot is used when there's none and location is allowed).
     */
    suspend fun searchAll(typed: String, near: Pair<Double, Double>? = null): List<FoundPlace> = withContext(Dispatchers.IO) {
        val text = typed.trim()
        if (text.isBlank()) return@withContext emptyList()
        val bias = near ?: lastKnown()
        coroutineScope {
            val photon = async { runCatching { photon(text, bias) }.getOrDefault(emptyList()) }
            val phone = async { runCatching { geocoder(text) }.getOrDefault(emptyList()) }
            PlaceRules.merge(phone.await(), photon.await(), text)
        }
    }

    private fun photon(text: String, near: Pair<Double, Double>?): List<FoundPlace> {
        val q = URLEncoder.encode(text, "UTF-8")
        val bias = near?.let { "&lat=${it.first}&lon=${it.second}" }.orEmpty()
        val url = "https://photon.komoot.io/api/?q=$q&limit=${PlaceRules.MAX_RESULTS + 6}&lang=en&bbox=$WEST,$SOUTH,$EAST,$NORTH$bias"
        val connection = URL(url).openConnection() as HttpURLConnection
        return try {
            connection.connectTimeout = 8_000
            connection.readTimeout = 8_000
            connection.setRequestProperty("User-Agent", "ChoomHub/1 (private Android app)")
            if (connection.responseCode !in 200..299) return emptyList()
            val body = connection.inputStream.use { it.readBytes().decodeToString() }
            PlaceRules.photon(body).filter { it.lat in SOUTH..NORTH && it.lon in WEST..EAST }
        } finally {
            connection.disconnect()
        }
    }

    @Suppress("DEPRECATION")
    private suspend fun geocoder(text: String): List<FoundPlace> = coroutineScope {
        if (!Geocoder.isPresent()) return@coroutineScope emptyList()
        val geocoder = Geocoder(context, Locale.getDefault())
        // The whole city, then each quarter of it: the phone only gives five at a time, and a
        // smaller box turns up outlets the big one leaves out.
        val midLat = (SOUTH + NORTH) / 2
        val midLon = (WEST + EAST) / 2
        val boxes = listOf(
            doubleArrayOf(SOUTH, WEST, NORTH, EAST),
            doubleArrayOf(midLat, WEST, NORTH, midLon), doubleArrayOf(midLat, midLon, NORTH, EAST),
            doubleArrayOf(SOUTH, WEST, midLat, midLon), doubleArrayOf(SOUTH, midLon, midLat, EAST),
        )
        // As it always asked first (what found Vishal Mall in Rajouri Garden): the name with
        // Delhi, with New Delhi, and on its own; then each quarter for more of a chain's outlets.
        val first = listOf("$text, Delhi", "$text, New Delhi", text).map { q ->
            async { runCatching { geocoder.getFromLocationName(q, 5, SOUTH, WEST, NORTH, EAST).orEmpty() }.getOrDefault(emptyList()) }
        }
        val quarters = boxes.drop(1).map { b ->
            async { runCatching { geocoder.getFromLocationName(text, 5, b[0], b[1], b[2], b[3]).orEmpty() }.getOrDefault(emptyList()) }
        }
        val hits = (first + quarters).awaitAll().flatten()
            .ifEmpty { runCatching { geocoder.getFromLocationName("$text, Delhi", 5).orEmpty() }.getOrDefault(emptyList()) }
        hits.filter { it.latitude in SOUTH..NORTH && it.longitude in WEST..EAST }.map { a ->
            val address = (0..a.maxAddressLineIndex).mapNotNull { a.getAddressLine(it) }.joinToString(", ").ifBlank { null }
            FoundPlace(a.latitude, a.longitude, PlaceRules.title(text, a.featureName, address), address)
        }
    }

    /**
     * What a pasted Google Maps link points at: a short share link is followed to the long one
     * first (no key needed, it's an ordinary redirect). Null if it isn't a Google Maps link.
     */
    suspend fun readLink(text: String): LinkedPlace? = withContext(Dispatchers.IO) {
        val link = MapsLink.find(text) ?: return@withContext null
        if (!MapsLink.isMaps(link)) return@withContext null
        val resolved = if (MapsLink.isShort(link)) runCatching { follow(link) }.getOrNull() ?: link else link
        // Keep the long link when it fits: it has the place's name and Google's id for it, which
        // a tap needs for its Google search (a short link would have to be followed again).
        val keep = resolved.takeIf { it != link && it.length <= MeetupRules.MAX_LINK && MapsLink.isMaps(it) } ?: link
        val place = MapsLink.parse(link, resolved, keep)
        // No address in the link: ask the phone what's at its spot.
        if (place.address == null && place.hasPin) place.copy(address = addressOf(place.lat!!, place.lon!!)) else place
    }

    /**
     * What tapping a place opens: a Google search for exactly it.
     * - With a pasted Maps link: the place the link is to (see [PlaceRules.searchFromLink]),
     *   following a short link first to read the place from it; a link with nothing to search
     *   for opens as it was pasted.
     * - Otherwise its name with the address it was found at, looked up from its pin when it was
     *   logged before addresses were kept.
     */
    suspend fun searchUrl(name: String, address: String?, lat: Double?, lon: Double?, link: String? = null): String = withContext(Dispatchers.IO) {
        if (link != null) {
            val full = if (MapsLink.isShort(link)) runCatching { follow(link) }.getOrNull() ?: link else link
            val url = PlaceRules.searchFromLink(full)
            return@withContext if (url == full) link else url
        }
        val known = address ?: if (lat != null && lon != null) addressOf(lat, lon) else null
        PlaceRules.googleSearch(name, known, lat, lon)
    }

    /** Follows redirects by hand (up to five), to see where a short link really goes. */
    private fun follow(start: String): String {
        var url = start
        repeat(5) {
            val connection = URL(url).openConnection() as HttpURLConnection
            try {
                connection.instanceFollowRedirects = false
                connection.connectTimeout = 8_000
                connection.readTimeout = 8_000
                connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Android) ChoomHub")
                val code = connection.responseCode
                val next = connection.getHeaderField("Location")
                if (code !in 300..399 || next.isNullOrBlank()) return url
                url = URL(URL(url), next).toString()
            } finally {
                connection.disconnect()
            }
        }
        return url
    }

    /** The full address of a spot, for a Google search of a place logged before addresses were kept. */
    @Suppress("DEPRECATION")
    suspend fun addressOf(lat: Double, lon: Double): String? = withContext(Dispatchers.IO) {
        if (!Geocoder.isPresent()) return@withContext null
        runCatching {
            val a = Geocoder(context, Locale.getDefault()).getFromLocation(lat, lon, 1)?.firstOrNull() ?: return@runCatching null
            (0..a.maxAddressLineIndex).mapNotNull { a.getAddressLine(it) }.joinToString(", ").ifBlank { null }
        }.getOrNull()
    }

    @SuppressLint("MissingPermission")
    private fun lastKnown(): Pair<Double, Double>? {
        if (!hasLocationPermission()) return null
        val manager = context.getSystemService(LocationManager::class.java) ?: return null
        return listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
            .mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time }
            ?.takeIf { it.latitude in SOUTH..NORTH && it.longitude in WEST..EAST }
            ?.let { it.latitude to it.longitude }
    }

    /** A short name for a spot ("Hauz Khas Village"), or null. */
    @Suppress("DEPRECATION")
    suspend fun nameOf(lat: Double, lon: Double): String? = withContext(Dispatchers.IO) {
        if (!Geocoder.isPresent()) return@withContext null
        runCatching {
            val a = Geocoder(context, Locale.getDefault()).getFromLocation(lat, lon, 1)?.firstOrNull() ?: return@runCatching null
            listOfNotNull(a.featureName?.takeUnless { it.any(Char::isDigit) }, a.subLocality, a.locality).firstOrNull()
        }.getOrNull()
    }

    /** Where this phone is now (or was very recently), with its name; null without permission or a fix. */
    @SuppressLint("MissingPermission")
    suspend fun here(): FoundPlace? {
        if (!hasLocationPermission()) return null
        val manager = context.getSystemService(LocationManager::class.java) ?: return null
        val fix = current(manager) ?: listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
            .mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time }
        return fix?.let { FoundPlace(it.latitude, it.longitude, nameOf(it.latitude, it.longitude)) }
    }

    @SuppressLint("MissingPermission")
    private suspend fun current(manager: LocationManager): Location? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val provider = listOf(LocationManager.FUSED_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)
            .firstOrNull { runCatching { manager.isProviderEnabled(it) }.getOrDefault(false) } ?: return null
        return withTimeoutOrNull(8_000) {
            suspendCancellableCoroutine { cont ->
                val cancel = android.os.CancellationSignal()
                cont.invokeOnCancellation { cancel.cancel() }
                runCatching {
                    manager.getCurrentLocation(provider, cancel, context.mainExecutor) { cont.resume(it) }
                }.onFailure { cont.resume(null) }
            }
        }
    }

    private companion object {
        // Delhi (with a margin), to keep name searches local.
        const val SOUTH = 28.35
        const val WEST = 76.75
        const val NORTH = 28.95
        const val EAST = 77.45
    }
}

object PlaceRules {
    const val MAX_RESULTS = 12

    /** Results within about 150 m of an earlier one are the same place. */
    fun distinct(found: List<FoundPlace>): List<FoundPlace> = found.fold(emptyList()) { kept, p ->
        if (kept.any { kotlin.math.abs(it.lat - p.lat) < 0.0015 && kotlin.math.abs(it.lon - p.lon) < 0.0015 }) kept else kept + p
    }

    /**
     * Both searches together: the phone's first, in its own order (it knows Delhi best), then
     * OpenStreetMap's, but only the ones that really are what was typed ([matches]). The same spot
     * once.
     */
    fun merge(phone: List<FoundPlace>, photon: List<FoundPlace>, typed: String): List<FoundPlace> =
        distinct(phone + photon.filter { matches(typed, it) }).take(MAX_RESULTS)

    /**
     * A name search result that's really what was typed: every word typed is in its name, apart
     * from words that are in its address (the area: "vishal mall, rajouri garden" matches Vishal
     * Mall in Rajouri Garden, but never Vishal Enclave or a Wave in Rajouri Garden).
     */
    fun matches(typed: String, place: FoundPlace): Boolean {
        val name = words(place.name.orEmpty()).toSet()
        val address = words(place.address.orEmpty()).toSet()
        val asked = words(typed).filterNot { it in filler }
        if (asked.isEmpty() || asked.none { it in name }) return false
        return asked.all { it in name || it in address }
    }

    /**
     * What tapping a place with a pasted Maps link opens: a Google search for the place the link
     * is to (Google's own name and address for it, so the info panel and photos come up, pinned
     * to that exact business with its id when the link has one). A link to a bare spot, with no
     * name to search, opens as it is.
     */
    fun searchFromLink(link: String): String {
        val p = MapsLink.parse(link)
        val name = p.name ?: return link
        val query = listOfNotNull(name, p.address).joinToString(", ")
        val cid = MapsLink.cid(link)?.let { "&ludocid=$it" }.orEmpty()
        return "https://www.google.com/search?q=" + URLEncoder.encode(query, "UTF-8") + cid
    }

    /** Photon's answer (GeoJSON) as places: each with its own name and an address made of the rest. */
    fun photon(json: String): List<FoundPlace> {
        val features = org.json.JSONObject(json).optJSONArray("features") ?: return emptyList()
        return (0 until features.length()).mapNotNull { i ->
            val f = features.optJSONObject(i) ?: return@mapNotNull null
            val coords = f.optJSONObject("geometry")?.optJSONArray("coordinates") ?: return@mapNotNull null
            val p = f.optJSONObject("properties") ?: return@mapNotNull null
            val name = p.optString("name").ifBlank { null } ?: return@mapNotNull null
            val parts = listOf("street", "locality", "district", "city", "postcode")
                .mapNotNull { k -> p.optString(k).ifBlank { null } }
                .filterNot { it.equals(name, ignoreCase = true) }
                .distinct()
            FoundPlace(coords.optDouble(1), coords.optDouble(0), name, parts.joinToString(", ").ifBlank { null })
        }
    }

    private val filler = setOf("in", "near", "at", "delhi", "new", "ncr", "india")

    private val NotLetters = Regex("[^\\p{L}\\p{N}]+")
    private val Spaces = Regex("\\s+")
    private val PinCode = Regex("^\\d{6}$")
    private val DelhiPinCode = Regex("^(new )?delhi \\d{6}$")

    private fun words(text: String) = text.lowercase().split(NotLetters).filter { it.isNotEmpty() }

    /**
     * What to call a spot the phone's Geocoder found from [typed]: its own name if that's what
     * was typed ("California Burrito"), otherwise what was typed without the area words added to
     * find it ("california burrito rohini" -> "California Burrito", when Rohini is in the address).
     */
    fun title(typed: String, featureName: String?, address: String?): String {
        val typedWords = words(typed).toSet()
        val feature = featureName?.trim()?.takeIf { f -> f.isNotEmpty() && f.none(Char::isDigit) && words(f).let { it.isNotEmpty() && typedWords.containsAll(it) } }
        if (feature != null) return feature
        // The address after its first part (often the place's own name): the area words.
        val area = address?.split(",")?.drop(1)?.flatMap(::words)?.toSet().orEmpty()
        val kept = typed.trim().split(Spaces).toMutableList()
        while (kept.size > 1) {
            val last = words(kept.last())
            if (last.isEmpty() || last.all { it in area || it in filler }) kept.removeAt(kept.lastIndex) else break
        }
        val out = kept.joinToString(" ").trim().trimEnd(',', ' ').ifBlank { typed.trim() }
        // All in small letters: give it capitals ("california burrito" -> "California Burrito").
        return if (out == out.lowercase()) out.split(" ").joinToString(" ") { w -> w.replaceFirstChar { it.titlecase(Locale.ENGLISH) } } else out
    }

    /** The bit of an address that tells it apart at a glance: "Sector 7, Rohini". */
    fun shortAddress(address: String?, name: String? = null): String? {
        val skip = setOf("delhi", "new delhi", "india", "ncr")
        return address?.split(",")?.map { it.trim() }
            ?.filter { part ->
                part.isNotEmpty() && !part.equals(name?.trim(), ignoreCase = true) && part.lowercase() !in skip &&
                    !part.matches(PinCode) && !part.lowercase().matches(DelhiPinCode)
            }
            ?.take(2)?.joinToString(", ")?.ifBlank { null }
    }

    /**
     * A Google search for exactly this spot: its name with its full address ("California Burrito,
     * Sector 7, Rohini, Delhi 110085"). Without an address, its map spot.
     */
    fun googleSearch(name: String, address: String?, lat: Double? = null, lon: Double? = null): String {
        val label = name.trim()
        val query = when {
            address != null -> listOf(label, address).filter { it.isNotBlank() }.joinToString(", ")
            lat != null && lon != null -> listOf(label, "%.5f, %.5f".format(Locale.ENGLISH, lat, lon)).filter { it.isNotBlank() }.joinToString(" ")
            else -> "$label, Delhi"
        }
        return "https://www.google.com/search?q=" + URLEncoder.encode(query, "UTF-8")
    }
}
