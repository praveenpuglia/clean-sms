package com.praveenpuglia.cleansms.highlights

import android.content.Context
import com.praveenpuglia.cleansms.SenderBrands

/** A bank or card issuer whose alerts Highlights reads. */
/** [walletOnly]: a wallet company (Paytm, MobiKwik…), whose alerts count only for its own wallet. */
data class Institution(val id: String, val name: String, val walletOnly: Boolean = false)

/**
 * Which senders Highlights trusts for money alerts. The map (assets/money_senders.tsv) is generated
 * from data/brands.json: a header counts only when TRAI's registry lists a bank or card issuer as its
 * owner. Anything else, a 10-digit number claiming to be a bank included, is never read.
 */
object MoneySenders {
    private const val ASSET = "money_senders.tsv"
    @Volatile private var map: Map<String, String>? = null

    /**
     * The institution behind [address] when it is a registered bank header on a service or
     * transactional route, else null. Blocking on first use (reads the asset): call off the main thread.
     */
    fun institutionFor(context: Context, address: String): Institution? {
        val header = SenderBrands.headerOf(address) ?: return null
        if (!readsSuffix(SenderBrands.suffixOf(address))) return null
        val map = load(context)
        val id = map[header] ?: map["~${header.uppercase()}"] ?: return null
        return Institution(id, map["@$id"] ?: id, map.containsKey("!$id"))
    }

    /**
     * The bank or card issuer called [name] in a message ("HDFC BANK", "IDFC First Bank", "ICICI"), if
     * registered: its full name, or the start of it ("ICICI" for ICICI Bank) when only one bank fits.
     */
    fun institutionNamed(context: Context, name: String): Institution? {
        val wanted = name.normalised().takeIf { it.isNotEmpty() } ?: return null
        val names = load(context).filterKeys { it.startsWith("@") }.mapKeys { it.key.drop(1) }
        val id = names.entries.firstOrNull { it.value.normalised() == wanted }?.key
            ?: names.entries.filter { it.value.normalised().startsWith("$wanted ") }.singleOrNull()?.key
            ?: return null
        val map = load(context)
        return Institution(id, names.getValue(id), map.containsKey("!$id"))
    }

    private fun String.normalised() = lowercase().replace(Regex("""[^a-z]+"""), " ").trim()

    /**
     * Transaction alerts come on the service (S) or transactional (T) routes, or with no suffix on older
     * messages. Promotional (P) and government (G) messages are never transactions.
     */
    internal fun readsSuffix(suffix: Char?): Boolean = suffix == null || suffix == 'S' || suffix == 'T'

    @Synchronized
    private fun load(context: Context): Map<String, String> =
        map ?: SenderBrands.read(context, ASSET, required = true).also { map = it }
}
