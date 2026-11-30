package com.praveenpuglia.cleansms

import android.content.Context
import android.util.Log
import java.io.IOException

/**
 * Bundled brand logos for DLT sender headers. The map (assets/sender_brands.tsv) is generated from
 * data/brands.json: a header maps to a brand only when TRAI's registry lists that brand as its
 * owner, so look-alike headers never get a brand's logo. Lookups are case-sensitive (INDIGO is the
 * airline, Indigo is a paint company), with a case-insensitive fallback only where unambiguous.
 * Everything stays on the device.
 */
object SenderBrands {
    private const val TAG = "SenderBrands"
    /** Fictional brands for store screenshots; only the debug build ships this file. */
    private const val DEMO_MAP = "sender_brands_demo.tsv"
    // "JD-HDFCBK-T": operator/circle, the registered header, then the TRAI suffix (P promotional,
    // S service, T transactional, G government; older messages have none)
    private val traiAddress = Regex("^[A-Za-z]{2}-([A-Za-z0-9]{1,6})(?:-([A-Za-z]))?$")
    @Volatile private var brandByHeader: Map<String, String>? = null

    /**
     * Avatar image URI for [address] (e.g. "JD-HDFCBK-T"), or null when it isn't a known brand or
     * logos are turned off. Blocking on first use (reads the asset): call off the main thread.
     */
    fun logoUri(context: Context, address: String): String? {
        if (!AppSettings.getShowSenderLogos(context)) return null
        val brand = brandFor(context, address) ?: return null
        return "android.resource://${context.packageName}/drawable/brand_$brand"
    }

    /**
     * Exact header first. Networks sometimes deliver a different case than registered ("Airtel" for
     * AIRTEL), so fall back to a case-insensitive "~UPPER" key, which the generator only emits when
     * every case variant of the header belongs to the same company.
     */
    fun brandFor(context: Context, address: String): String? {
        val header = headerOf(address) ?: return null
        val map = load(context)
        return map[header] ?: map["~${header.uppercase()}"]
    }

    /** Middle part of a TRAI address, case preserved: "VM-IndiGo-S" -> "IndiGo". */
    fun headerOf(address: String): String? = traiAddress.matchEntire(address.trim())?.groupValues?.get(1)

    /** The TRAI suffix of [address] in upper case ('S' for "VM-IndiGo-S"), or null when it has none. */
    fun suffixOf(address: String): Char? =
        traiAddress.matchEntire(address.trim())?.groupValues?.get(2)?.firstOrNull()?.uppercaseChar()

    @Synchronized
    private fun load(context: Context): Map<String, String> {
        brandByHeader?.let { return it }
        val map = read(context, "sender_brands.tsv", required = true) + read(context, DEMO_MAP, required = false)
        brandByHeader = map
        return map
    }

    /** A generated two-column asset (`key<TAB>value`, `#` comments) as a map. */
    internal fun read(context: Context, name: String, required: Boolean): Map<String, String> = try {
        context.assets.open(name).bufferedReader().useLines { lines ->
            lines.filter { it.isNotBlank() && !it.startsWith("#") }
                .mapNotNull { line -> line.split('\t').takeIf { it.size == 2 }?.let { it[0] to it[1] } }
                .toMap()
        }
    } catch (e: IOException) {
        if (required) Log.w(TAG, "Brand map unavailable: ${e.javaClass.simpleName}")
        emptyMap()
    }
}
