package com.praveenpuglia.cleansms.ui.highlights

import com.praveenpuglia.cleansms.WhatsNew
import com.praveenpuglia.cleansms.ui.NewDot
import android.text.format.DateFormat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.background
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.Role
import com.praveenpuglia.cleansms.ui.ContactAvatar
import kotlinx.coroutines.launch
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LoadingIndicator
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.animation.core.Animatable
import com.praveenpuglia.cleansms.ui.EmptyStateShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.google.android.material.color.MaterialColors
import com.praveenpuglia.cleansms.R
import com.praveenpuglia.cleansms.TripActions
import com.praveenpuglia.cleansms.TripAction
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.AlertDialog
import com.praveenpuglia.cleansms.highlights.AccountBalance
import com.praveenpuglia.cleansms.highlights.BillEntry
import com.praveenpuglia.cleansms.highlights.BillKind
import com.praveenpuglia.cleansms.highlights.BillStatus
import androidx.compose.foundation.layout.Spacer
import com.praveenpuglia.cleansms.highlights.TrainTrip
import com.praveenpuglia.cleansms.highlights.TripMessage
import com.praveenpuglia.cleansms.highlights.TripStatus
import com.praveenpuglia.cleansms.highlights.TrainUpdateKind
import com.praveenpuglia.cleansms.highlights.TravelBook
import com.praveenpuglia.cleansms.highlights.Channel
import com.praveenpuglia.cleansms.highlights.Direction
import com.praveenpuglia.cleansms.highlights.Instrument
import com.praveenpuglia.cleansms.highlights.MoneyEntry
import com.praveenpuglia.cleansms.highlights.MoneyLedger
import com.praveenpuglia.cleansms.highlights.AmountPrivacy
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The Highlights tab: what the parser read from this phone's messages, marked experimental throughout. */
@Composable
fun HighlightsScreen(
    entries: List<MoneyEntry>?,
    bills: List<BillEntry>?,
    loadFailed: Boolean,
    onOpenMoney: () -> Unit,
    onOpenEntry: (MoneyEntry) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenBill: (BillEntry) -> Unit,
    onOpenBills: () -> Unit,
    trips: List<TrainTrip>?,
    onOpenTravel: () -> Unit,
    onOpenTripMessage: (TripMessage) -> Unit,
    onTripAction: (TripAction, TrainTrip) -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.background) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().systemBarsPadding(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item { Header(onOpenSettings) }
            item {
                when {
                    loadFailed -> Text(stringResource(R.string.highlights_load_failed), style = MaterialTheme.typography.bodyMedium)
                    entries == null -> Loading()
                    else -> MoneyCard(entries, onOpenMoney, onOpenEntry)
                }
            }
            if (!loadFailed && bills != null) {
                item { BillsCard(bills, onOpenBill, onOpenEntry, onOpenBills) }
            }
            if (!loadFailed && trips != null) {
                item { TravelCard(TravelBook.upcoming(trips, LocalDate.now()), onOpenTravel, onOpenTripMessage, onTripAction) }
            }
        }
    }
}

@Composable
private fun Header(onOpenSettings: () -> Unit) {
    // Lined up with the Messages header: title 28dp and icons 20dp from the screen edges (16dp list padding + 4dp)
    Column(Modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.highlights_title),
                style = MaterialTheme.typography.headlineMediumEmphasized,
                modifier = Modifier.padding(start = 8.dp),
            )
            Box(Modifier.weight(1f).padding(start = 8.dp)) { ExperimentalLabel() }
            HideAmountsButton()
            MoreMenu(onOpenSettings)
        }
        Text(
            stringResource(R.string.highlights_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 8.dp, end = 12.dp),
        )
    }
}

/** Privacy mode's switch: shows or hides every amount on the Highlights screens. */
@Composable
private fun HideAmountsButton() {
    val context = LocalContext.current
    val hidden = AmountPrivacy.hidden
    IconButton(onClick = { AmountPrivacy.toggle(context) }) {
        Icon(
            painterResource(if (hidden) R.drawable.ic_visibility_off else R.drawable.ic_visibility),
            contentDescription = stringResource(if (hidden) R.string.highlights_show_amounts else R.string.highlights_hide_amounts),
        )
    }
}

/** Highlights' overflow menu: Settings for now, Highlights shortcuts later. */
@Composable
private fun MoreMenu(onOpenSettings: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            BadgedBox(badge = { if (WhatsNew.unseen) NewDot() }) {
                Icon(painterResource(R.drawable.ic_more_vert), contentDescription = stringResource(R.string.main_more_options))
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.settings_title)) },
                onClick = {
                    expanded = false
                    onOpenSettings()
                },
                trailingIcon = { if (WhatsNew.unseen) NewDot() },
            )
        }
    }
}

/** A masked amount reads as "Amount hidden" to TalkBack, not as a row of bullets. */
@Composable
private fun Modifier.hiddenAmount(): Modifier {
    if (!AmountPrivacy.hidden) return this
    val description = stringResource(R.string.highlights_amount_hidden)
    return semantics { contentDescription = description }
}

@Composable
private fun ExperimentalLabel() {
    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        shape = MaterialTheme.shapes.small,
    ) {
        Text(stringResource(R.string.highlights_experimental), style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
    }
}

/** The cards' shapes, pulsing, while the first read of the messages runs. */
@Composable
private fun Loading() {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        LoadingIndicator(Modifier.size(36.dp))
        Text(stringResource(R.string.highlights_loading), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun MoneyCard(entries: List<MoneyEntry>, onOpenMoney: () -> Unit, onOpenEntry: (MoneyEntry) -> Unit) {
    val month = YearMonth.now()
    val (spent, received) = remember(entries, month) { MoneyLedger.totals(entries, month.startMillis(), month.plusMonths(1).startMillis()) }
    val balances = remember(entries) { MoneyLedger.balances(entries).take(MAX_BALANCES) }
    OutlinedCard(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.highlights_money), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            if (entries.isNotEmpty()) TextButton(onClick = onOpenMoney) { Text(stringResource(R.string.highlights_see_all)) }
        }
        if (entries.isEmpty()) {
            Text(
                stringResource(R.string.highlights_money_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
            return@OutlinedCard
        }
        Text(
            stringResource(R.string.highlights_month_so_far, month.format(DateTimeFormatter.ofPattern("LLLL", locale()))),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        Totals(spent, received, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        balances.forEach { BalanceRow(it) }
        HorizontalDivider(Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
        Text(
            stringResource(R.string.highlights_latest),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp),
        )
        entries.take(MAX_RECENT).forEach { MoneyRow(it, timeOnly = false, showAccount = true, onClick = { onOpenEntry(it) }) }
    }
}

@Composable
private fun Totals(spentPaise: Long, receivedPaise: Long, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth()) {
        Figure(stringResource(R.string.money_spent), spentPaise, MaterialTheme.colorScheme.error, Modifier.weight(1f))
        Figure(stringResource(R.string.money_received), receivedPaise, creditColor(), Modifier.weight(1f))
    }
}

@Composable
private fun Figure(label: String, paise: Long, color: Color, modifier: Modifier) {
    // Counts up to the total when it first shows (and glides when it changes), then settles on the exact value
    val counter = remember { Animatable(0f) }
    val spec = MaterialTheme.motionScheme.slowEffectsSpec<Float>()
    LaunchedEffect(paise) { counter.animateTo(paise.toFloat(), spec) }
    val shown = if (counter.isRunning) counter.value.toLong() else paise
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(AmountPrivacy.rupees(shown), style = MaterialTheme.typography.headlineSmallEmphasized, color = color, modifier = Modifier.hiddenAmount())
    }
}

@Composable
private fun BalanceRow(balance: AccountBalance) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(sourceLabel(balance.institution.name, balance.instrument, balance.accountTail), style = MaterialTheme.typography.bodyLarge)
            Text(
                stringResource(R.string.money_balance_as_of, whenLabel(balance.asOf, withTime = true)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(AmountPrivacy.rupees(balance.balancePaise), style = MaterialTheme.typography.titleMedium, modifier = Modifier.hiddenAmount())
    }
}

/** One transaction; tapping it opens the SMS it was read from. */
@Composable
private fun MoneyRow(entry: MoneyEntry, timeOnly: Boolean, showAccount: Boolean, onClick: () -> Unit) {
    val txn = entry.txn
    val credit = txn.direction == Direction.CREDIT
    val amountColor = when {
        entry.ownTransfer -> MaterialTheme.colorScheme.onSurfaceVariant
        credit -> creditColor()
        else -> MaterialTheme.colorScheme.error
    }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            contentColor = amountColor,
            modifier = Modifier.size(40.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                val icon = when {
                    entry.ownTransfer -> R.drawable.ic_sync_alt
                    credit -> R.drawable.ic_south_west
                    else -> R.drawable.ic_north_east
                }
                Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(20.dp))
            }
        }
        Column(Modifier.weight(1f)) {
            Text(title(entry), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(
                    if (showAccount) accountLabel(entry) else null,
                    channelLabel(txn.channel),
                    if (timeOnly) timeFormat.format(entry.date.toLocalTime()) else whenLabel(entry.date, withTime = true),
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (entry.ownTransfer) {
                Text(stringResource(R.string.money_own_transfer), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        val amount = AmountPrivacy.rupees(txn.amountPaise)
        Text(
            stringResource(if (credit) R.string.money_credit else R.string.money_debit, amount),
            style = MaterialTheme.typography.titleMedium,
            color = amountColor,
            modifier = Modifier.hiddenAmount(),
        )
    }
}

@Composable
private fun title(entry: MoneyEntry): String = when {
    entry.txn.cardBillPayment -> stringResource(R.string.money_card_bill_payment)
    entry.txn.topUp && entry.txn.instrument == Instrument.FASTAG -> stringResource(R.string.money_fastag_recharge)
    entry.txn.topUp && (entry.txn.instrument == Instrument.WALLET || entry.txn.counterparty == null) -> stringResource(R.string.money_wallet_top_up)
    entry.txn.counterparty != null -> entry.txn.counterparty
    entry.txn.channel == Channel.ATM -> stringResource(R.string.money_atm_withdrawal)
    entry.txn.direction == Direction.CREDIT -> stringResource(R.string.money_credited)
    else -> stringResource(R.string.money_debited)
}

@Composable
private fun accountLabel(entry: MoneyEntry): String = sourceLabel(entry.institution.name, entry.txn.instrument, entry.txn.accountTail)

/** "HDFC Bank ••4521", "HDFC Bank card ••4521", "ICICI Bank FASTag ••1234", "Paytm wallet". */
@Composable
private fun sourceLabel(name: String, instrument: Instrument, tail: String): String = when {
    instrument == Instrument.CARD && tail.isEmpty() -> stringResource(R.string.bill_card_unnamed, name)
    instrument == Instrument.CARD -> stringResource(R.string.money_card, name, tail)
    instrument == Instrument.FASTAG && tail.isNotEmpty() -> stringResource(R.string.money_fastag, name, tail)
    instrument == Instrument.FASTAG -> stringResource(R.string.money_fastag_untagged, name)
    instrument == Instrument.WALLET -> stringResource(R.string.money_wallet, name)
    else -> stringResource(R.string.money_account, name, tail)
}

@Composable
private fun channelLabel(channel: Channel?): String? = when (channel) {
    null, Channel.CARD -> null // the account label already says "card"
    Channel.AUTO_DEBIT -> stringResource(R.string.money_channel_auto_debit)
    else -> channel.name
}

/** "9:12 AM" (or "Today" without [withTime]), "Yesterday", "Thu, 27 Nov". */
@Composable
private fun whenLabel(millis: Long, withTime: Boolean): String {
    val day = millis.toLocalDate()
    val today = LocalDate.now()
    val time = timeFormat.format(millis.toLocalTime())
    return when (day) {
        today -> if (withTime) time else stringResource(R.string.money_today)
        today.minusDays(1) -> stringResource(R.string.money_yesterday)
        else -> dayFormat(locale()).format(day)
    }
}

@Composable
private fun dayLabel(day: LocalDate): String = when (day) {
    LocalDate.now() -> stringResource(R.string.money_today)
    LocalDate.now().minusDays(1) -> stringResource(R.string.money_yesterday)
    else -> dayFormat(locale()).format(day)
}

private fun dayFormat(locale: Locale): DateTimeFormatter =
    DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "EEEdMMM"), locale)

@Composable
private fun locale(): Locale = LocalConfiguration.current.locales[0]

private fun Long.toLocalDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()).toLocalDate()

private fun Long.toLocalTime(): LocalTime = Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()).toLocalTime()

/** "9:12 AM", as the inbox and threads show times. */
private val timeFormat = DateTimeFormatter.ofPattern("h:mm a", Locale.US)

/**
 * Material has no green role, so credits use a fixed green harmonised toward the wallpaper's primary
 * (M3's custom-colour approach), light or dark to match the scheme. Debits use the scheme's error red.
 */
@Composable
private fun creditColor(): Color {
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.surface.luminance() < 0.5f
    return remember(scheme.primary, dark) {
        Color(MaterialColors.harmonize(if (dark) CREDIT_GREEN_DARK else CREDIT_GREEN_LIGHT, scheme.primary.toArgb()))
    }
}

private const val CREDIT_GREEN_LIGHT = 0xFF146C2E.toInt()
private const val CREDIT_GREEN_DARK = 0xFF7DDA8F.toInt()

private fun YearMonth.startMillis(): Long = atDay(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

private const val MAX_BALANCES = 3
private const val MAX_RECENT = 3

@Composable
private fun BillsCard(bills: List<BillEntry>, onOpenBill: (BillEntry) -> Unit, onOpenPayment: (MoneyEntry) -> Unit, onOpenBills: () -> Unit) {
    var shown by remember { mutableStateOf<BillEntry?>(null) }
    shown?.let { bill ->
        // The list refreshes underneath; show the current version of the same bill
        val current = bills.firstOrNull { it.messageId == bill.messageId } ?: bill
        BillDetailsSheet(current, onOpenBill = { onOpenBill(current) }, onOpenPayment = onOpenPayment, onDismiss = { shown = null })
    }
    OutlinedCard(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.bills_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = onOpenBills) { Text(stringResource(R.string.highlights_see_all)) }
        }
        if (bills.isEmpty()) {
            Text(
                stringResource(R.string.bills_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            )
            return@OutlinedCard
        }
        bills.forEach { bill -> BillRow(bill, onClick = { shown = bill }) }
        Spacer(Modifier.height(8.dp))
    }
}

/** A bill's details and the messages behind it: the bill itself and every payment that counted toward it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BillDetailsSheet(entry: BillEntry, onOpenBill: () -> Unit, onOpenPayment: (MoneyEntry) -> Unit, onDismiss: () -> Unit) {
    val bill = entry.bill
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            Row(
                Modifier.padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                ContactAvatar(
                    label = entry.sourceName,
                    photoUri = entry.logo,
                    size = 40.dp,
                    background = MaterialTheme.colorScheme.surfaceContainerHighest,
                    foreground = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Column(Modifier.weight(1f)) {
                    Text(billLabel(entry), style = MaterialTheme.typography.titleLarge)
                    Text(
                        billStatus(entry),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (entry.status == BillStatus.OVERDUE) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Fact(stringResource(R.string.bill_details_total), AmountPrivacy.rupees(bill.totalPaise))
                bill.minimumPaise?.let { Fact(stringResource(R.string.bill_details_minimum), AmountPrivacy.rupees(it)) }
                Fact(stringResource(R.string.bill_details_due), longDate(bill.dueDate))
            }
            SheetHeading(stringResource(R.string.bill_details_bill))
            MessageLine(stringResource(R.string.bill_details_bill_message, longDate(entry.date.toLocalDate())), onOpenBill)
            SheetHeading(stringResource(R.string.bill_details_payments))
            if (entry.payments.isEmpty()) {
                Text(
                    stringResource(if (bill.kind == BillKind.PHONE) R.string.bill_details_no_check else R.string.bill_details_no_payments),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 24.dp),
                )
            }
            entry.payments.forEach { payment ->
                MessageLine(
                    stringResource(R.string.bill_payment, AmountPrivacy.rupees(payment.txn.amountPaise), longDate(payment.date.toLocalDate())),
                    onClick = { onOpenPayment(payment) },
                )
            }
            Text(
                stringResource(R.string.bills_disclaimer),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp),
            )
        }
    }
}

@Composable
private fun Fact(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}

/** A message behind the bill; tapping it opens that SMS. */
@Composable
private fun MessageLine(text: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
        Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null, tint = MaterialTheme.colorScheme.primary)
    }
}

/** "30 Nov 2026" in the phone's language. */
@Composable
private fun longDate(day: LocalDate): String =
    DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale(), "dMMMyyyy"), locale()).format(day)


/** One card, loan or connection's latest bill; tapping it opens the SMS it came from. */
@Composable
private fun BillRow(entry: BillEntry, onClick: () -> Unit) {
    val bill = entry.bill
    val urgent = entry.status == BillStatus.OVERDUE
    val muted = entry.status == BillStatus.PAID || entry.status == BillStatus.PASSED
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        ContactAvatar(
            label = entry.sourceName,
            photoUri = entry.logo,
            size = 40.dp,
            background = MaterialTheme.colorScheme.surfaceContainerHighest,
            foreground = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(Modifier.weight(1f)) {
            Text(billLabel(entry), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                billStatus(entry),
                style = MaterialTheme.typography.bodyMedium,
                color = if (urgent) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            AmountPrivacy.rupees(bill.totalPaise),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.hiddenAmount(),
            color = when {
                urgent -> MaterialTheme.colorScheme.error
                muted -> MaterialTheme.colorScheme.onSurfaceVariant
                else -> MaterialTheme.colorScheme.onSurface
            },
        )
    }
}

@Composable
private fun billLabel(entry: BillEntry): String = when (entry.bill.kind) {
    BillKind.CARD if entry.bill.tail.isEmpty() -> stringResource(R.string.bill_card_unnamed, entry.sourceName)
    BillKind.CARD -> stringResource(R.string.money_card, entry.sourceName, entry.bill.tail)
    BillKind.LOAN -> stringResource(R.string.bill_loan, entry.sourceName, entry.bill.tail)
    BillKind.PHONE -> entry.bill.plan ?: stringResource(R.string.money_account, entry.sourceName, entry.bill.tail)
}

/** "Due in 5 days · 12 Dec · Min ₹620", "Overdue by 2 days", "Paid", "Partly paid · ₹4,000 left". */
@Composable
private fun billStatus(entry: BillEntry): String {
    val bill = entry.bill
    val days = (bill.dueDate.toEpochDay() - LocalDate.now().toEpochDay()).toInt()
    val dueOn = DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale(), "dMMM"), locale()).format(bill.dueDate)
    val main = when (entry.status) {
        BillStatus.PAID -> stringResource(R.string.bill_paid)
        BillStatus.PARTLY_PAID -> stringResource(R.string.bill_partly_paid, AmountPrivacy.rupees(bill.totalPaise - entry.paidPaise))
        BillStatus.PASSED -> stringResource(R.string.bill_passed, dueOn)
        // Long past: maybe paid in a way no message shows, so don't claim "overdue by 200 days"
        BillStatus.OVERDUE if -days > 30 -> stringResource(R.string.bill_no_payment_found)
        BillStatus.OVERDUE -> pluralStringResource(R.plurals.bill_overdue, -days, -days)
        BillStatus.DUE -> if (days == 0) stringResource(R.string.bill_due_today) else pluralStringResource(R.plurals.bill_due_in, days, days)
    }
    val extra = if (entry.status == BillStatus.DUE || (entry.status == BillStatus.OVERDUE && -days <= 30)) {
        listOfNotNull(dueOn, bill.minimumPaise?.let { stringResource(R.string.bill_minimum, AmountPrivacy.rupees(it)) })
    } else {
        emptyList()
    }
    return (listOf(main) + extra).joinToString(" · ")
}

@Composable
private fun TravelCard(upcoming: List<TrainTrip>, onOpenTravel: () -> Unit, onOpenMessage: (TripMessage) -> Unit, onAction: (TripAction, TrainTrip) -> Unit) {
    var shown by remember { mutableStateOf<TrainTrip?>(null) }
    shown?.let { trip ->
        val current = upcoming.firstOrNull { it.pnr == trip.pnr } ?: trip
        TripDetailsSheet(current, onOpenMessage, onAction, onDismiss = { shown = null })
    }
    OutlinedCard(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.travel_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = onOpenTravel) { Text(stringResource(R.string.highlights_see_all)) }
        }
        if (upcoming.isEmpty()) {
            Text(
                stringResource(R.string.travel_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            )
            return@OutlinedCard
        }
        upcoming.forEach { trip -> TripRow(trip, onClick = { shown = trip }) }
        Spacer(Modifier.height(8.dp))
    }
}

/** One train ticket: route and train, then when, class and seats, or what's changed (waitlisted, late, cancelled). */
@Composable
private fun TripRow(trip: TrainTrip, onClick: () -> Unit) {
    val alert = trip.status == TripStatus.CANCELLED || trip.lateBy != null
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHighest, modifier = Modifier.size(40.dp)) {
            Box(contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ic_train), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
            }
        }
        Column(Modifier.weight(1f)) {
            Text(tripTitle(trip), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                tripSummary(trip),
                style = MaterialTheme.typography.bodyMedium,
                color = if (alert) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** "SBC → MAS · 12951" */
@Composable
private fun tripTitle(trip: TrainTrip): String {
    val route = if (trip.from != null && trip.to != null) stringResource(R.string.trip_route, trip.from, trip.to) else stringResource(R.string.trip_pnr, trip.pnr)
    return listOfNotNull(route, trip.trainNumber).joinToString(" · ")
}

/** "Thu, 12 Dec · 06:40 · 3A · B4 32, B4 33", led by what needs attention: "Cancelled", "Running 1:20 late", "Waitlisted". */
@Composable
private fun tripSummary(trip: TrainTrip): String {
    val status = when {
        trip.status == TripStatus.CANCELLED -> stringResource(R.string.trip_cancelled)
        trip.lateBy != null && trip.date == LocalDate.now() -> stringResource(R.string.trip_late, trip.lateBy)
        trip.status == TripStatus.WAITLISTED -> stringResource(R.string.trip_waitlisted)
        trip.status == TripStatus.RAC -> stringResource(R.string.trip_rac)
        else -> null
    }
    return listOfNotNull(
        status,
        dayLabel(trip.date),
        trip.departure?.let { timeFormat.format(it) },
        trip.travelClass,
        trip.seats.takeIf { it.isNotEmpty() && trip.status != TripStatus.CANCELLED }?.joinToString(", "),
    ).joinToString(" · ")
}

/** A trip's details and every message it was put together from. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TripDetailsSheet(trip: TrainTrip, onOpenMessage: (TripMessage) -> Unit, onAction: (TripAction, TrainTrip) -> Unit, onDismiss: () -> Unit) {
    var confirmPnr by remember { mutableStateOf(false) }
    if (confirmPnr) {
        AlertDialog(
            onDismissRequest = { confirmPnr = false },
            title = { Text(stringResource(R.string.trip_pnr_confirm_title)) },
            text = { Text(stringResource(R.string.trip_pnr_confirm_body, TripActions.pnrQuery(trip))) },
            confirmButton = {
                TextButton(onClick = {
                    confirmPnr = false
                    onAction(TripAction.PNR_STATUS, trip)
                }) { Text(stringResource(R.string.trip_pnr_confirm_send)) }
            },
            dismissButton = { TextButton(onClick = { confirmPnr = false }) { Text(stringResource(R.string.trai_report_cancel)) } },
        )
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            Column(Modifier.padding(horizontal = 24.dp)) {
                Text(tripTitle(trip), style = MaterialTheme.typography.titleLarge)
                Text(
                    tripSummary(trip),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (trip.status == TripStatus.CANCELLED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Fact(stringResource(R.string.trip_details_pnr), trip.pnr)
                trip.trainNumber?.let { Fact(stringResource(R.string.trip_details_train), it) }
                Fact(stringResource(R.string.trip_details_date), longDate(trip.date))
                trip.departure?.let { Fact(stringResource(R.string.trip_details_departure), timeFormat.format(it)) }
                trip.travelClass?.let { Fact(stringResource(R.string.trip_details_class), it) }
                if (trip.seats.isNotEmpty()) Fact(stringResource(R.string.trip_details_seats), trip.seats.joinToString("\n"))
                trip.farePaise?.let { Fact(stringResource(R.string.trip_details_fare), AmountPrivacy.rupees(it)) }
                Fact(stringResource(R.string.trip_details_chart), stringResource(if (trip.chartPrepared) R.string.trip_chart_prepared else R.string.trip_chart_not_yet))
            }
            if (trip.date >= LocalDate.now() && trip.status != TripStatus.CANCELLED) {
                SheetHeading(stringResource(R.string.trip_before_you_travel))
                Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    TripActionButton(stringResource(R.string.trip_action_pnr), stringResource(R.string.trip_action_pnr_hint)) { confirmPnr = true }
                    if (trip.trainNumber != null) {
                        TripActionButton(stringResource(R.string.trip_action_running), stringResource(R.string.trip_action_train_copied)) {
                            onAction(TripAction.RUNNING_STATUS, trip)
                        }
                        TripActionButton(stringResource(R.string.trip_action_chart), stringResource(R.string.trip_action_chart_hint)) {
                            onAction(TripAction.CHART_VACANCY, trip)
                        }
                    }
                    TripActionButton(stringResource(R.string.trip_action_food), stringResource(R.string.trip_action_pnr_copied)) {
                        onAction(TripAction.FOOD, trip)
                    }
                }
            }
            SheetHeading(stringResource(R.string.trip_details_messages))
            trip.messages.asReversed().forEach { message ->
                MessageLine(stringResource(R.string.trip_message, stringResource(tripMessageLabel(message.kind)), longDate(message.date.toLocalDate()))) {
                    onOpenMessage(message)
                }
            }
            Text(
                stringResource(R.string.travel_disclaimer),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp),
            )
        }
    }
}

/** A full-width button with a line under it saying what it does: "Copies the train number to paste there". */
@Composable
private fun TripActionButton(label: String, hint: String, onClick: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) { Text(label) }
        Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun tripMessageLabel(kind: TrainUpdateKind): Int = when (kind) {
    TrainUpdateKind.BOOKED -> R.string.trip_message_booked
    TrainUpdateKind.CHART -> R.string.trip_message_chart
    TrainUpdateKind.STATUS -> R.string.trip_message_status
    TrainUpdateKind.BOARDING -> R.string.trip_message_boarding
    TrainUpdateKind.LATE -> R.string.trip_message_late
    TrainUpdateKind.CANCELLED -> R.string.trip_message_cancelled
}

/** Every train trip, latest journey first, by month; tapping one shows its details and messages. */
@Composable
fun TravelScreen(
    trips: List<TrainTrip>?,
    loadFailed: Boolean,
    onBack: () -> Unit,
    onOpenMessage: (TripMessage) -> Unit,
    onAction: (TripAction, TrainTrip) -> Unit,
) {
    var shown by remember { mutableStateOf<TrainTrip?>(null) }
    shown?.let { trip ->
        val current = trips?.firstOrNull { it.pnr == trip.pnr } ?: trip
        TripDetailsSheet(current, onOpenMessage, onAction, onDismiss = { shown = null })
    }
    Surface(color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().systemBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.settings_back))
                }
                Text(stringResource(R.string.travel_title), style = MaterialTheme.typography.headlineMediumEmphasized, modifier = Modifier.padding(start = 8.dp))
                Box(Modifier.padding(start = 8.dp).weight(1f)) { ExperimentalLabel() }
            }
            when {
                loadFailed -> Text(stringResource(R.string.highlights_load_failed), Modifier.padding(16.dp))
                trips == null -> Box(Modifier.padding(16.dp)) { Loading() }
                trips.isEmpty() -> Text(
                    stringResource(R.string.travel_none),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
                else -> {
                    val months = remember(trips) { trips.groupBy { YearMonth.from(it.date) }.toList() }
                    val monthFormat = DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale(), "LLLLyyyy"), locale())
                    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                        months.forEach { (month, inMonth) ->
                            item(key = "month-$month") {
                                Text(
                                    month.format(monthFormat),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
                                )
                            }
                            items(inMonth, key = { it.pnr }) { trip -> TripRow(trip, onClick = { shown = trip }) }
                        }
                        item {
                            Text(
                                stringResource(R.string.travel_disclaimer),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Every bill found, newest due date first, by month; tapping one shows its details and messages. */
@Composable
fun BillsScreen(
    bills: List<BillEntry>?,
    loadFailed: Boolean,
    onBack: () -> Unit,
    onOpenBill: (BillEntry) -> Unit,
    onOpenPayment: (MoneyEntry) -> Unit,
) {
    var shown by remember { mutableStateOf<BillEntry?>(null) }
    shown?.let { bill ->
        val current = bills?.firstOrNull { it.messageId == bill.messageId } ?: bill
        BillDetailsSheet(current, onOpenBill = { onOpenBill(current) }, onOpenPayment = onOpenPayment, onDismiss = { shown = null })
    }
    Surface(color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().systemBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.settings_back))
                }
                Text(stringResource(R.string.bills_title), style = MaterialTheme.typography.headlineMediumEmphasized, modifier = Modifier.padding(start = 8.dp))
                Box(Modifier.padding(start = 8.dp).weight(1f)) { ExperimentalLabel() }
                HideAmountsButton()
            }
            when {
                loadFailed -> Text(stringResource(R.string.highlights_load_failed), Modifier.padding(16.dp))
                bills == null -> Box(Modifier.padding(16.dp)) { Loading() }
                bills.isEmpty() -> Text(
                    stringResource(R.string.bills_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
                else -> {
                    val months = remember(bills) { bills.groupBy { YearMonth.from(it.bill.dueDate) }.toList() }
                    val monthFormat = DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale(), "LLLLyyyy"), locale())
                    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                        months.forEach { (month, inMonth) ->
                            item(key = "month-$month") {
                                Text(
                                    stringResource(R.string.bills_due_in_month, month.format(monthFormat)),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
                                )
                            }
                            items(inMonth, key = { it.messageId }) { bill -> BillRow(bill, onClick = { shown = bill }) }
                        }
                        item {
                            Text(
                                stringResource(R.string.bills_disclaimer),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Every transaction, a month at a time, filterable by account and direction. */
@Composable
fun MoneyScreen(
    entries: List<MoneyEntry>?,
    loadFailed: Boolean,
    onBack: () -> Unit,
    onOpenEntry: (MoneyEntry) -> Unit,
) {
    var month by rememberSaveable { mutableStateOf(YearMonth.now()) }
    var accounts by rememberSaveable { mutableStateOf(emptySet<String>()) }
    var direction by rememberSaveable { mutableStateOf<Direction?>(null) }
    var filtering by rememberSaveable { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val monthEntries = remember(entries, month) { entries.orEmpty().filter { YearMonth.from(it.date.toLocalDate()) == month } }
    val choices = remember(monthEntries) { monthEntries.groupBy(::accountKey).map { (key, list) -> AccountChoice(key, list.first(), list.size) } }
    // Only accounts with transactions this month can be picked; picking none shows them all
    val picked = accounts.filter { key -> choices.any { it.key == key } }.toSet()
    val filtered = picked.isNotEmpty() || direction != null
    LaunchedEffect(month, picked, direction) { listState.scrollToItem(0) }

    Surface(color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().systemBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.settings_back))
                }
                Text(stringResource(R.string.highlights_money), style = MaterialTheme.typography.headlineMediumEmphasized, modifier = Modifier.padding(start = 8.dp))
                Box(Modifier.padding(start = 8.dp).weight(1f)) { ExperimentalLabel() }
                HideAmountsButton()
                if (entries != null) {
                    IconButton(onClick = { filtering = true }) {
                        BadgedBox(badge = { if (filtered) Badge() }) {
                            Icon(painterResource(R.drawable.ic_filter_list), contentDescription = stringResource(R.string.money_filter))
                        }
                    }
                }
            }
            when {
                loadFailed -> Text(stringResource(R.string.highlights_load_failed), Modifier.padding(16.dp))
                entries == null -> Box(Modifier.padding(16.dp)) { Loading() }
                else -> {
                    MonthBar(month) { month = it }
                    val inAccounts = if (picked.isEmpty()) monthEntries else monthEntries.filter { accountKey(it) in picked }
                    val (spent, received) = remember(inAccounts) { MoneyLedger.totals(inAccounts, Long.MIN_VALUE, Long.MAX_VALUE) }
                    Totals(spent, received, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                    if (filtered) {
                        FilterSummary(picked.size, direction) {
                            accounts = emptySet()
                            direction = null
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    MoneyList(
                        shown = inAccounts.filter { direction == null || it.txn.direction == direction },
                        showAccount = picked.size != 1,
                        listState = listState,
                        onOpenEntry = onOpenEntry,
                    )
                }
            }
        }
    }
    if (filtering) {
        FilterSheet(
            choices = choices,
            picked = picked,
            direction = direction,
            onToggle = { key -> accounts = if (key in picked) picked - key else picked + key },
            onDirection = { direction = it },
            onClear = {
                accounts = emptySet()
                direction = null
            },
            onDismiss = { filtering = false },
        )
    }
}

/** An account that has transactions in the month shown: [newest] gives its name and logo. */
private class AccountChoice(val key: String, val newest: MoneyEntry, val count: Int)

private fun accountKey(entry: MoneyEntry) = "${entry.institution.id}|${entry.txn.instrument}|${entry.txn.accountTail}"

@Composable
private fun MonthBar(month: YearMonth, onMonthChange: (YearMonth) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { onMonthChange(month.minusMonths(1)) }) {
            Icon(painterResource(R.drawable.ic_chevron_left), contentDescription = stringResource(R.string.money_previous_month))
        }
        Text(
            month.format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale(), "LLLLyyyy"))),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = { onMonthChange(month.plusMonths(1)) }, enabled = month < YearMonth.now()) {
            Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = stringResource(R.string.money_next_month))
        }
    }
}

@Composable
private fun FilterSummary(accounts: Int, direction: Direction?, onClear: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            listOfNotNull(
                if (accounts == 0) stringResource(R.string.money_all_accounts) else pluralStringResource(R.plurals.money_accounts_picked, accounts, accounts),
                direction?.let { stringResource(if (it == Direction.DEBIT) R.string.money_spent else R.string.money_received) },
            ).joinToString(" · "),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onClear) { Text(stringResource(R.string.money_filter_clear)) }
    }
}

@Composable
private fun MoneyList(shown: List<MoneyEntry>, showAccount: Boolean, listState: LazyListState, onOpenEntry: (MoneyEntry) -> Unit) {
    val days = remember(shown) { shown.groupBy { it.date.toLocalDate() }.toList() }
    val scope = rememberCoroutineScope()
    val scrolled by remember { derivedStateOf { listState.firstVisibleItemIndex > 2 } }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = 88.dp)) {
            if (days.isEmpty()) {
                item {
                    Column(Modifier.fillParentMaxWidth().padding(top = 64.dp, start = 32.dp, end = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        EmptyStateShape(R.drawable.ic_sync_alt)
                        Text(
                            stringResource(R.string.money_month_empty),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 20.dp),
                        )
                    }
                }
            }
            days.forEach { (day, dayEntries) ->
                item(key = "day-$day") {
                    Text(
                        dayLabel(day),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
                    )
                }
                items(dayEntries, key = { it.messageId }) {
                    Box(Modifier.animateItem()) { MoneyRow(it, timeOnly = true, showAccount = showAccount, onClick = { onOpenEntry(it) }) }
                }
            }
            if (days.isNotEmpty()) {
                item {
                    Text(
                        stringResource(R.string.money_tap_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                    )
                }
            }
        }
        AnimatedVisibility(
            scrolled,
            Modifier.align(Alignment.BottomEnd).padding(16.dp),
            enter = fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()) + scaleIn(MaterialTheme.motionScheme.fastSpatialSpec()),
            exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) + scaleOut(MaterialTheme.motionScheme.fastSpatialSpec()),
        ) {
            SmallFloatingActionButton(onClick = { scope.launch { listState.animateScrollToItem(0) } }) {
                Icon(painterResource(R.drawable.ic_arrow_upward), contentDescription = stringResource(R.string.money_scroll_to_top))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FilterSheet(
    choices: List<AccountChoice>,
    picked: Set<String>,
    direction: Direction?,
    onToggle: (String) -> Unit,
    onDirection: (Direction?) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
            item {
                Text(stringResource(R.string.money_filter), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 24.dp))
            }
            item { SheetHeading(stringResource(R.string.money_filter_type)) }
            item {
                Row(Modifier.padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(null to R.string.money_filter_all, Direction.DEBIT to R.string.money_spent, Direction.CREDIT to R.string.money_received).forEach { (value, label) ->
                        FilterChip(selected = direction == value, onClick = { onDirection(value) }, label = { Text(stringResource(label)) })
                    }
                }
            }
            item { SheetHeading(stringResource(R.string.money_filter_accounts), stringResource(R.string.money_filter_accounts_hint)) }
            items(choices, key = { it.key }) { choice ->
                val name = choice.newest.institution.name
                Row(
                    Modifier
                        .fillMaxWidth()
                        .toggleable(value = choice.key in picked, role = Role.Checkbox, onValueChange = { onToggle(choice.key) })
                        .padding(horizontal = 24.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    ContactAvatar(
                        label = name,
                        photoUri = choice.newest.logo,
                        size = 40.dp,
                        background = MaterialTheme.colorScheme.surfaceContainerHighest,
                        foreground = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Column(Modifier.weight(1f)) {
                        Text(accountLabel(choice.newest), style = MaterialTheme.typography.bodyLarge)
                        Text(
                            pluralStringResource(R.plurals.money_transactions, choice.count, choice.count),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Checkbox(checked = choice.key in picked, onCheckedChange = null)
                }
            }
            item {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 24.dp, top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onClear) { Text(stringResource(R.string.money_filter_clear)) }
                    Box(Modifier.weight(1f))
                    Button(onClick = { scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() } }) {
                        Text(stringResource(R.string.money_filter_done))
                    }
                }
            }
        }
    }
}

@Composable
private fun SheetHeading(text: String, hint: String? = null) {
    Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 8.dp)) {
        Text(text, style = MaterialTheme.typography.titleSmall)
        hint?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}
