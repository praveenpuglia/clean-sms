package com.praveenpuglia.cleansms

import android.os.Bundle
import android.provider.Telephony
import android.util.Log
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.praveenpuglia.cleansms.highlights.Institution
import com.praveenpuglia.cleansms.highlights.MoneyParse
import com.praveenpuglia.cleansms.highlights.MoneyParser
import com.praveenpuglia.cleansms.highlights.MoneySenders
import com.praveenpuglia.cleansms.highlights.formatRupees
import com.praveenpuglia.cleansms.highlights.sourceMessageIntent
import com.praveenpuglia.cleansms.ui.theme.CleanSmsTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

/**
 * Debug builds only: runs the Highlights money parser over every bank alert on this phone and shows
 * what it made of each, so misreads can be found on real messages. Nothing leaves the phone; tapping
 * an entry opens the message itself.
 */
class HighlightsCheckActivity : AppCompatActivity() {
    private data class Checked(
        val messageId: Long,
        val threadId: Long,
        val address: String,
        val institution: Institution,
        val body: String,
        val date: Long,
        val result: MoneyParse,
    )

    private enum class Filter {
        UNRECOGNISED, TRANSACTIONS, IGNORED;

        fun matches(result: MoneyParse): Boolean = when (this) {
            UNRECOGNISED -> result is MoneyParse.Unrecognised
            TRANSACTIONS -> result is MoneyParse.Transaction
            IGNORED -> result is MoneyParse.Ignored
        }
    }

    private var checked by mutableStateOf<List<Checked>?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { CleanSmsTheme { Screen() } }
        lifecycleScope.launch {
            checked = try {
                withContext(Dispatchers.IO) { load() }
            } catch (e: SecurityException) {
                Log.w(TAG, "No SMS permission")
                emptyList()
            }
        }
    }

    private fun load(): List<Checked> {
        val out = mutableListOf<Checked>()
        contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI,
            arrayOf(Telephony.Sms._ID, Telephony.Sms.THREAD_ID, Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE),
            null, null, "${Telephony.Sms.DATE} DESC",
        )?.use { c ->
            val id = c.getColumnIndexOrThrow(Telephony.Sms._ID)
            val thread = c.getColumnIndexOrThrow(Telephony.Sms.THREAD_ID)
            val address = c.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
            val body = c.getColumnIndexOrThrow(Telephony.Sms.BODY)
            val date = c.getColumnIndexOrThrow(Telephony.Sms.DATE)
            while (c.moveToNext()) {
                val from = c.getString(address) ?: continue
                val institution = MoneySenders.institutionFor(this, from) ?: continue
                val text = c.getString(body) ?: continue
                out += Checked(c.getLong(id), c.getLong(thread), from, institution, text, c.getLong(date), MoneyParser.parse(text))
            }
        }
        return out
    }

    @Composable
    private fun Screen() {
        val items = checked
        var filter by rememberSaveable { mutableStateOf(Filter.UNRECOGNISED) }
        Surface(Modifier.fillMaxSize()) {
            if (items == null) {
                Text(stringResource(R.string.highlights_check_loading), Modifier.systemBarsPadding().padding(24.dp))
                return@Surface
            }
            val shown = items.filter { filter.matches(it.result) }
            LazyColumn(Modifier.fillMaxSize().systemBarsPadding()) {
                item { Summary(items) }
                item {
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Filter.entries.forEach { f ->
                            val count = items.count { f.matches(it.result) }
                            FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text("${label(f)} ($count)") })
                        }
                    }
                }
                items(shown, key = { it.messageId }) { item ->
                    Row(item)
                    HorizontalDivider()
                }
            }
        }
    }

    @Composable
    private fun label(filter: Filter): String = stringResource(
        when (filter) {
            Filter.UNRECOGNISED -> R.string.highlights_check_unrecognised
            Filter.TRANSACTIONS -> R.string.highlights_check_transactions
            Filter.IGNORED -> R.string.highlights_check_ignored
        },
    )

    @Composable
    private fun Summary(items: List<Checked>) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.highlights_check_title), style = MaterialTheme.typography.titleLarge)
            Text(
                stringResource(R.string.highlights_check_read, items.size, items.map { it.institution.id }.distinct().size),
                style = MaterialTheme.typography.bodyMedium,
            )
            val reasons = items.mapNotNull {
                when (val r = it.result) {
                    is MoneyParse.Ignored -> r.reason
                    is MoneyParse.Unrecognised -> r.reason
                    is MoneyParse.Transaction -> null
                }
            }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }
            Text(reasons.joinToString(" · ") { "${it.key.name.lowercase()} ${it.value}" }, style = MaterialTheme.typography.bodySmall)
            items.groupBy { it.institution.name }.entries.sortedByDescending { it.value.size }.forEach { (bank, list) ->
                Text(
                    "$bank: ${list.count { it.result is MoneyParse.Transaction }} / ${list.count { it.result is MoneyParse.Unrecognised }} / ${list.count { it.result is MoneyParse.Ignored }}",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                )
            }
            Text(stringResource(R.string.highlights_check_legend), style = MaterialTheme.typography.labelSmall)
        }
    }

    @Composable
    private fun Row(item: Checked) {
        Column(
            Modifier
                .fillMaxWidth()
                .clickable { open(item) }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                "${item.institution.name} · ${item.address} · ${DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(item.date))}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(describe(item.result), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            Text(item.body, style = MaterialTheme.typography.bodySmall, maxLines = 6, overflow = TextOverflow.Ellipsis)
        }
    }

    private fun describe(result: MoneyParse): String = when (result) {
        is MoneyParse.Transaction -> with(result.txn) {
            listOfNotNull(
                "$direction ${formatRupees(amountPaise)}",
                "$instrument ••$accountTail",
                counterparty,
                balancePaise?.let { "bal ${formatRupees(it)}" },
                channel?.name,
                reference?.let { "ref $it" },
            ).joinToString(" · ")
        }
        is MoneyParse.Ignored -> "ignored: ${result.reason.name.lowercase()}"
        is MoneyParse.Unrecognised -> "unrecognised: ${result.reason.name.lowercase()}"
    }

    private fun open(item: Checked) {
        lifecycleScope.launch {
            startActivity(withContext(Dispatchers.IO) { sourceMessageIntent(this@HighlightsCheckActivity, item.threadId, item.address, item.messageId) })
        }
    }

    private companion object {
        const val TAG = "HighlightsCheck"
    }
}
