package com.praveenpuglia.cleansms.training

import android.os.Bundle
import android.provider.ContactsContract
import android.provider.Telephony
import android.util.Log
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.praveenpuglia.cleansms.R
import com.praveenpuglia.cleansms.highlights.MoneyParser
import com.praveenpuglia.cleansms.highlights.MoneySenders
import com.praveenpuglia.cleansms.ui.theme.CleanSmsTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Debug builds only: finds the templates behind this phone's bank alerts, lets the owner hide any
 * personal word in them, and writes them (fixed text and slot names, never slot values) to a file for
 * training the Highlights model. Nothing is sent anywhere; the file is pulled over adb.
 */
class TrainingExportActivity : AppCompatActivity() {
    private class Loaded(val messages: Int, val templates: List<Template>, val words: List<Pair<String, Int>>)

    private var loaded by mutableStateOf<Loaded?>(null)
    private var hidden by mutableStateOf(emptySet<String>())
    private var savedTo by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { CleanSmsTheme { Screen() } }
        lifecycleScope.launch {
            loaded = withContext(Dispatchers.Default) {
                val samples = try {
                    readSamples()
                } catch (e: SecurityException) {
                    Log.w(TAG, "No SMS permission")
                    emptyList()
                }
                val templates = TemplateMiner.mine(samples)
                Loaded(samples.size, templates, TemplateExport.wordsToReview(templates))
            }
            hidden = withContext(Dispatchers.IO) { ownerNameWords() }
        }
    }

    private fun readSamples(): List<Sample> {
        val out = mutableListOf<Sample>()
        contentResolver.query(Telephony.Sms.Inbox.CONTENT_URI, arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY), null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val institution = MoneySenders.institutionFor(this, c.getString(0) ?: continue) ?: continue
                val body = c.getString(1) ?: continue
                out += Sample(institution.id, body, MoneyParser.parse(body))
            }
        }
        return out
    }

    /** The phone owner's name, hidden up front: the likeliest personal word in a template ("Dear PRIYA"). */
    private fun ownerNameWords(): Set<String> = try {
        contentResolver.query(ContactsContract.Profile.CONTENT_URI, arrayOf(ContactsContract.Profile.DISPLAY_NAME), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    } catch (e: SecurityException) {
        null
    }.orEmpty().lowercase().split(Regex("""[^a-z]+""")).filter { it.length > 1 }.toSet()

    private fun export(data: Loaded) {
        val hiddenNow = hidden
        lifecycleScope.launch {
            savedTo = withContext(Dispatchers.IO) {
                File(getExternalFilesDir(null), FILE_NAME).apply { writeText(TemplateExport.json(data.templates, hiddenNow)) }.path
            }
        }
    }

    @Composable
    private fun Screen() {
        val data = loaded
        Surface(Modifier.fillMaxSize()) {
            if (data == null) {
                Text(stringResource(R.string.training_loading), Modifier.systemBarsPadding().padding(24.dp))
                return@Surface
            }
            LazyColumn(Modifier.fillMaxSize().systemBarsPadding()) {
                item { Intro(data) }
                item { Words(data) }
                item { Export(data) }
                item {
                    Text(
                        stringResource(R.string.training_preview),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 8.dp),
                    )
                }
                items(data.templates) { template ->
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            stringResource(R.string.training_template_meta, template.institution, template.kind, template.messages),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(TemplateExport.preview(template, hidden), style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                    }
                    HorizontalDivider()
                }
            }
        }
    }

    @Composable
    private fun Intro(data: Loaded) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.training_title), style = MaterialTheme.typography.titleLarge)
            Text(
                stringResource(
                    R.string.training_summary,
                    data.messages,
                    data.templates.size,
                    data.templates.count { it.messages < TemplateExport.MIN_MESSAGES },
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }

    @Composable
    private fun Words(data: Loaded) {
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.training_words_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.training_words_help), style = MaterialTheme.typography.bodyMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                data.words.forEach { (word, count) ->
                    val isHidden = word in hidden
                    FilterChip(
                        selected = isHidden,
                        onClick = { hidden = if (isHidden) hidden - word else hidden + word },
                        label = { Text(stringResource(R.string.training_word, word, count)) },
                    )
                }
            }
        }
    }

    @Composable
    private fun Export(data: Loaded) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { export(data) }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.training_export, hidden.size))
            }
            savedTo?.let { Text(stringResource(R.string.training_saved, it), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary) }
        }
    }

    private companion object {
        const val TAG = "TrainingExport"
        const val FILE_NAME = "training-templates.json"
    }
}
