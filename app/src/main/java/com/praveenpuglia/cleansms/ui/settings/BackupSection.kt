package com.praveenpuglia.cleansms.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.praveenpuglia.cleansms.R
import com.praveenpuglia.cleansms.SmsBackupRunner
import com.praveenpuglia.cleansms.SmsBackupRunner.Outcome
import java.time.LocalDate

/** Settings › Backup: export every SMS to a file, or import them back, in SMS Backup & Restore's XML format. */
@Composable
fun BackupSection() {
    val context = LocalContext.current
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/xml")) { uri ->
        uri?.let { SmsBackupRunner.export(context, it) }
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { SmsBackupRunner.import(context, it) }
    }
    val progress = SmsBackupRunner.progress
    Column(Modifier.padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            stringResource(R.string.settings_backup_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = { export.launch("sms-backup-${LocalDate.now()}.xml") }, enabled = progress == null, shapes = ButtonDefaults.shapes(), modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.settings_backup_export))
            }
            OutlinedButton(
                onClick = { import.launch(arrayOf("text/xml", "application/xml", "application/octet-stream")) },
                enabled = progress == null,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.weight(1f),
            ) {
                Text(stringResource(R.string.settings_backup_import))
            }
        }
        if (progress != null) {
            if (progress.total > 0) {
                LinearWavyProgressIndicator(progress = { progress.done.toFloat() / progress.total }, modifier = Modifier.fillMaxWidth())
            } else {
                LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            Text(
                stringResource(
                    if (progress.importing) R.string.settings_backup_importing else R.string.settings_backup_exporting,
                    progress.done, progress.total,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        SmsBackupRunner.outcome?.let { outcome ->
            Text(
                when (outcome) {
                    is Outcome.Exported -> pluralStringResource(R.plurals.settings_backup_exported, outcome.messages, outcome.messages)
                    is Outcome.Imported -> listOfNotNull(
                        pluralStringResource(R.plurals.settings_backup_imported, outcome.result.imported, outcome.result.imported),
                        outcome.result.alreadyThere.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.settings_backup_already_there, it, it) },
                        outcome.result.skippedMms.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.settings_backup_skipped_mms, it, it) },
                        outcome.result.unreadable.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.settings_backup_unreadable, it, it) },
                    ).joinToString(" ")
                    Outcome.NotDefaultSmsApp -> stringResource(R.string.settings_backup_not_default)
                    Outcome.Failed -> stringResource(R.string.settings_backup_failed)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = if (outcome == Outcome.Failed || outcome == Outcome.NotDefaultSmsApp) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            )
        }
    }
}
