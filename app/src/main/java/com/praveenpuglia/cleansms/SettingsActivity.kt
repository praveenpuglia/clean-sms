package com.praveenpuglia.cleansms

import com.praveenpuglia.cleansms.ui.WithBackgroundAccessBanner
import com.praveenpuglia.cleansms.ui.useSlideTransitions
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.Image
import androidx.compose.ui.draw.clip
import android.content.ClipboardManager
import android.content.ClipData
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.rotate
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.foundation.layout.heightIn
import androidx.compose.animation.AnimatedVisibility
import com.praveenpuglia.cleansms.ui.NewDot
import androidx.compose.ui.platform.LocalContext
import android.content.ActivityNotFoundException
import androidx.core.net.toUri
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.activity.compose.setContent
import com.praveenpuglia.cleansms.ui.settings.BackupSection
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily as ComposeFontFamily
import com.praveenpuglia.cleansms.ui.theme.GoogleSansCode
import com.praveenpuglia.cleansms.ui.theme.GoogleSansFlex
import com.praveenpuglia.cleansms.ui.ConnectedChoiceRow
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.ui.unit.dp
import com.praveenpuglia.cleansms.ui.theme.CleanSmsTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours

/** Settings' own screens, in the order the main one lists them. */
enum class SettingsSection(@param:StringRes val title: Int, @param:DrawableRes val icon: Int) {
    APPEARANCE(R.string.settings_appearance, R.drawable.ic_palette),
    INBOX(R.string.settings_inbox, R.drawable.ic_inbox),
    NOTIFICATIONS(R.string.settings_notifications, R.drawable.ic_notifications),
    EXPERIMENTAL(R.string.highlights_experimental, R.drawable.ic_science),
    BACKUP(R.string.settings_backup, R.drawable.ic_backup_restore),
    ABOUT(R.string.settings_about, R.drawable.ic_info),
}

/** The list of settings sections, or one of them when opened with [intent]. */
class SettingsActivity : AppCompatActivity() {
    /** Goes up on every return here, to re-read what another settings screen may have changed. */
    internal var resumes by mutableIntStateOf(0)
    private var appliedFont: AppSettings.FontFamily? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        FontThemeHelper.apply(this)
        super.onCreate(savedInstanceState)
        useSlideTransitions()
        WhatsNew.load(this)
        appliedFont = AppSettings.getFontFamily(this)
        showSettingsContent(SettingsSection.entries.find { it.name == intent.getStringExtra(EXTRA_SECTION) })
    }

    override fun onResume() {
        super.onResume()
        if (AppSettings.getFontFamily(this) != appliedFont) recreate() else resumes++
    }

    internal fun openUrl(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
        } catch (_: ActivityNotFoundException) {
            // A browser is not guaranteed on managed or test devices.
        }
    }

    companion object {
        private const val EXTRA_SECTION = "section"

        fun intent(context: Context, section: SettingsSection): Intent =
            Intent(context, SettingsActivity::class.java).putExtra(EXTRA_SECTION, section.name)
    }
}

private fun SettingsActivity.showSettingsContent(section: SettingsSection?) {
    setContent {
        var themeMode by remember(resumes) { mutableIntStateOf(AppSettings.getThemeMode(this)) }
        var fontFamily by remember(resumes) { mutableStateOf(AppSettings.getFontFamily(this)) }
        var defaultTab by remember(resumes) { mutableStateOf(AppSettings.getDefaultTab(this)) }
        var allTabEnabled by remember(resumes) { mutableStateOf(AppSettings.getAllTabEnabled(this)) }
        var promoNotificationsEnabled by remember(resumes) {
            mutableStateOf(AppSettings.getPromoNotificationsEnabled(this))
        }
        var groupSenders by remember(resumes) { mutableStateOf(AppSettings.getGroupSenders(this)) }
        var showSenderLogos by remember(resumes) { mutableStateOf(AppSettings.getShowSenderLogos(this)) }
        var deliveryReports by remember(resumes) { mutableStateOf(AppSettings.getDeliveryReportsEnabled(this)) }
        val features = remember(resumes) {
            ExperimentalFeature.entries.map { it to AppSettings.isFeatureEnabled(this, it) }.toMutableStateMap()
        }
        var otpAutoDeleteAfter by remember(resumes) { mutableStateOf(AppSettings.getOtpAutoDeleteAfter(this)) }

        CleanSmsTheme {
            WithBackgroundAccessBanner {
                SettingsScreen(
                    section = section,
                    onOpenSection = { startActivity(SettingsActivity.intent(this, it)) },
                    themeMode = themeMode,
                    fontFamily = fontFamily,
                    defaultTab = defaultTab,
                    allTabEnabled = allTabEnabled,
                    groupSenders = groupSenders,
                    promoNotificationsEnabled = promoNotificationsEnabled,
                    showSenderLogos = showSenderLogos,
                    deliveryReports = deliveryReports,
                    otpAutoDeleteAfter = otpAutoDeleteAfter,
                    features = features,
                    versionName = BuildConfig.VERSION_NAME,
                    onBack = ::finish,
                    onThemeSelected = { selected ->
                        themeMode = selected
                        AppSettings.setThemeMode(this, selected)
                        AppCompatDelegate.setDefaultNightMode(selected)
                    },
                    onFontSelected = { selected ->
                        if (selected != fontFamily) {
                            fontFamily = selected
                            AppSettings.setFontFamily(this, selected)
                            recreate()
                        }
                    },
                    onDefaultTabSelected = { selected ->
                        defaultTab = selected
                        AppSettings.setDefaultTab(this, selected)
                    },
                    onAllTabChanged = { enabled ->
                        allTabEnabled = enabled
                        AppSettings.setAllTabEnabled(this, enabled)
                        if (!enabled && defaultTab == AppSettings.DefaultTab.ALL) {
                            defaultTab = AppSettings.DefaultTab.OTP
                            AppSettings.setDefaultTab(this, AppSettings.DefaultTab.OTP)
                        }
                    },
                    onGroupSendersChanged = { enabled ->
                        groupSenders = enabled
                        AppSettings.setGroupSenders(this, enabled)
                    },
                    onPromoNotificationsChanged = { enabled ->
                        promoNotificationsEnabled = enabled
                        AppSettings.setPromoNotificationsEnabled(this, enabled)
                    },
                    onShowSenderLogosChanged = { enabled ->
                        showSenderLogos = enabled
                        AppSettings.setShowSenderLogos(this, enabled)
                    },
                    onDeliveryReportsChanged = { enabled ->
                        deliveryReports = enabled
                        AppSettings.setDeliveryReportsEnabled(this, enabled)
                    },
                    onFeatureChanged = { feature, enabled ->
                        features[feature] = enabled
                        AppSettings.setFeatureEnabled(this, feature, enabled)
                    },
                    countOtpsDeletedNow = { after, includeExisting ->
                        val on = AppSettings.getOtpAutoDeleteAfter(this).isPositive()
                        when {
                            on -> OtpCleanupReceiver.countDue(this, after, since = AppSettings.getOtpCleanupWatermark(this))
                            includeExisting -> OtpCleanupReceiver.countDue(this, after, since = 0L)
                            else -> 0
                        }
                    },
                    onOtpAutoDeleteSaved = { after, includeExisting ->
                        otpAutoDeleteAfter = after
                        AppSettings.setOtpAutoDeleteAfter(this, after, includeExisting)
                        OtpCleanupReceiver.request(this)
                    },
                    onTermsClick = { openUrl("https://clean-sms.praveenpuglia.com/tnc") },
                    onPrivacyClick = { openUrl("https://clean-sms.praveenpuglia.com/privacy-policy") },
                )
            }
        }
    }
}

object SettingsTestTags {
    const val DEFAULT_TAB = "settings_default_tab"
    const val ALL_TAB = "settings_all_tab"
    const val GROUP_SENDERS = "settings_group_senders"
    const val PROMO_NOTIFICATIONS = "settings_promo_notifications"
    const val SENDER_LOGOS = "settings_sender_logos"
    fun section(section: SettingsSection) = "settings_section_${section.name}"
    fun feature(feature: ExperimentalFeature) = "settings_feature_${feature.key}"
    const val DELIVERY_REPORTS = "settings_delivery_reports"
    const val OTP_AUTO_DELETE = "settings_otp_auto_delete"
    const val OTP_AUTO_DELETE_DIALOG = "settings_otp_auto_delete_dialog"
    const val OTP_AUTO_DELETE_SLIDER = "settings_otp_auto_delete_slider"
    const val OTP_AUTO_DELETE_EXISTING = "settings_otp_auto_delete_existing"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsScreen(
    section: SettingsSection?,
    onOpenSection: (SettingsSection) -> Unit,
    themeMode: Int,
    fontFamily: AppSettings.FontFamily,
    defaultTab: AppSettings.DefaultTab,
    allTabEnabled: Boolean,
    groupSenders: Boolean,
    promoNotificationsEnabled: Boolean,
    showSenderLogos: Boolean,
    deliveryReports: Boolean,
    otpAutoDeleteAfter: Duration,
    features: Map<ExperimentalFeature, Boolean>,
    versionName: String,
    onBack: () -> Unit,
    onThemeSelected: (Int) -> Unit,
    onFontSelected: (AppSettings.FontFamily) -> Unit,
    onDefaultTabSelected: (AppSettings.DefaultTab) -> Unit,
    onAllTabChanged: (Boolean) -> Unit,
    onGroupSendersChanged: (Boolean) -> Unit,
    onPromoNotificationsChanged: (Boolean) -> Unit,
    onShowSenderLogosChanged: (Boolean) -> Unit,
    onDeliveryReportsChanged: (Boolean) -> Unit,
    onFeatureChanged: (ExperimentalFeature, Boolean) -> Unit,
    countOtpsDeletedNow: (after: Duration, includeExisting: Boolean) -> Int,
    onOtpAutoDeleteSaved: (after: Duration, includeExisting: Boolean) -> Unit,
    onTermsClick: () -> Unit,
    onPrivacyClick: () -> Unit,
) {
    Surface(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.systemBarsPadding()) {
            SettingsHeader(stringResource(section?.title ?: R.string.settings_title), onBack) {
                when (section) {
                    null -> WhatsNewButton(versionName)
                    SettingsSection.BACKUP -> SettingInfo(stringResource(R.string.settings_backup), stringArrayResource(R.array.settings_backup_info).toList())
                    else -> Unit
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = if (section == null) 0.dp else 16.dp, vertical = 8.dp),
            ) {
                when (section) {
                    null -> {
                        SettingsSection.entries.forEach { entry ->
                            if (entry == SettingsSection.ABOUT) DonateRow()
                            SettingsMenuRow(
                                icon = entry.icon,
                                title = stringResource(entry.title),
                                summary = when (entry) {
                                    SettingsSection.APPEARANCE -> stringResource(
                                        if (showSenderLogos) R.string.settings_summary_logos_on else R.string.settings_summary_logos_off,
                                        stringResource(themeOptions.first { it.mode == themeMode }.label),
                                    )
                                    SettingsSection.INBOX -> stringResource(R.string.settings_summary_opens_on, stringResource(defaultTab.labelResource()))
                                    SettingsSection.NOTIFICATIONS -> stringResource(
                                        if (promoNotificationsEnabled) R.string.settings_summary_promos_on else R.string.settings_summary_promos_off,
                                    )
                                    SettingsSection.EXPERIMENTAL -> stringResource(R.string.settings_summary_features, features.values.count { it }, features.size)
                                    SettingsSection.BACKUP -> stringResource(R.string.settings_summary_backup)
                                    SettingsSection.ABOUT -> stringResource(R.string.settings_summary_version, versionName)
                                },
                                modifier = Modifier.testTag(SettingsTestTags.section(entry)).clickable { onOpenSection(entry) },
                            )
                        }
                        Column(Modifier.padding(horizontal = 16.dp)) { DebugSettings.Content() }
                    }
                    SettingsSection.APPEARANCE -> {
                        SettingsLabel(stringResource(R.string.settings_theme_label), topPadding = 8.dp)
                        ThemeSelector(themeMode, onThemeSelected)
                        SettingsLabel(stringResource(R.string.settings_font_label), topPadding = 16.dp)
                        FontSelector(fontFamily, onFontSelected)
                        SettingsSwitchRow(
                            title = stringResource(R.string.settings_sender_logos_title),
                            subtitle = stringResource(R.string.settings_sender_logos_subtitle),
                            checked = showSenderLogos,
                            testTag = SettingsTestTags.SENDER_LOGOS,
                            onCheckedChange = onShowSenderLogosChanged,
                        )
                    }
                    SettingsSection.INBOX -> {
                        DefaultTabRow(defaultTab, allTabEnabled, onDefaultTabSelected)
                        SettingsSwitchRow(
                            title = stringResource(R.string.settings_all_tab_title),
                            subtitle = stringResource(R.string.settings_all_tab_subtitle),
                            checked = allTabEnabled,
                            testTag = SettingsTestTags.ALL_TAB,
                            onCheckedChange = onAllTabChanged,
                        )
                        SettingsSwitchRow(
                            title = stringResource(R.string.settings_group_senders_title),
                            subtitle = stringResource(R.string.settings_group_senders_subtitle),
                            checked = groupSenders,
                            testTag = SettingsTestTags.GROUP_SENDERS,
                            onCheckedChange = onGroupSendersChanged,
                            info = stringArrayResource(R.array.settings_group_senders_info).toList(),
                        )
                        OtpAutoDeleteRow(otpAutoDeleteAfter, countOtpsDeletedNow, onOtpAutoDeleteSaved)
                    }
                    SettingsSection.NOTIFICATIONS -> {
                        SettingsSwitchRow(
                            title = stringResource(R.string.settings_promo_notifications_title),
                            subtitle = stringResource(R.string.settings_promo_notifications_subtitle),
                            checked = promoNotificationsEnabled,
                            testTag = SettingsTestTags.PROMO_NOTIFICATIONS,
                            onCheckedChange = onPromoNotificationsChanged,
                        )
                        SettingsSwitchRow(
                            title = stringResource(R.string.settings_delivery_reports_title),
                            subtitle = stringResource(R.string.settings_delivery_reports_subtitle),
                            checked = deliveryReports,
                            testTag = SettingsTestTags.DELIVERY_REPORTS,
                            onCheckedChange = onDeliveryReportsChanged,
                        )
                    }
                    SettingsSection.EXPERIMENTAL -> ExperimentalFeature.entries.forEach { feature ->
                        SettingsSwitchRow(
                            title = stringResource(feature.title),
                            subtitle = stringResource(feature.description),
                            checked = features.getValue(feature),
                            testTag = SettingsTestTags.feature(feature),
                            onCheckedChange = { onFeatureChanged(feature, it) },
                        )
                    }
                    SettingsSection.BACKUP -> Column(Modifier.padding(top = 8.dp)) { BackupSection() }
                    SettingsSection.ABOUT -> {
                        Column(modifier = Modifier.padding(vertical = 8.dp)) {
                            Text(stringResource(R.string.settings_version), style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = versionName,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                        SettingsDivider()
                        SettingsLink(stringResource(R.string.settings_terms), onTermsClick)
                        SettingsDivider()
                        SettingsLink(stringResource(R.string.settings_privacy), onPrivacyClick)
                        Text(
                            stringResource(R.string.settings_trademark_notice),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(top = 16.dp),
                        )
                    }
                }
            }
        }
    }
}

/** A row on the main settings screen: what it leads to, and how that's set now. */
@Composable
private fun SettingsMenuRow(@DrawableRes icon: Int, title: String, summary: String, modifier: Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxWidth().then(modifier).heightIn(min = 72.dp).padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                summary,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

@Composable
private fun SettingsHeader(title: String, onBack: () -> Unit, action: @Composable () -> Unit) {
    Surface {
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 72.dp) // the same with and without an action
                    .padding(start = 4.dp, end = 20.dp, top = 12.dp, bottom = 12.dp),
            ) {
                IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                    Icon(
                        painter = painterResource(R.drawable.ic_arrow_back),
                        contentDescription = stringResource(R.string.settings_back),
                    )
                }
                Text(
                    text = title,
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.headlineMediumEmphasized,
                    modifier = Modifier.weight(1f).padding(start = 8.dp),
                )
                action()
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

/** Every version's notes, newest first, one open at a time or more: the installed version starts open (or the newest). */
@Composable
private fun Releases(currentVersion: String) {
    val resources = LocalContext.current.resources
    val releases = remember {
        resources.obtainTypedArray(R.array.whats_new).use { versions ->
            (0 until versions.length()).map { resources.getStringArray(versions.getResourceId(it, 0)) }
        }.filter { it.size > 1 } // the upcoming release stays out until it has notes
    }
    val open = remember {
        mutableStateListOf(releases.firstOrNull { it.first() == currentVersion }?.first() ?: releases.first().first())
    }
    Column(Modifier.verticalScroll(rememberScrollState())) {
        releases.forEachIndexed { index, release ->
            val version = release.first()
            val expanded = version in open
            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable { if (expanded) open.remove(version) else open.add(version) }
                    .semantics { if (expanded) collapse { open.remove(version) } else expand { open.add(version) } },
            ) {
                Text(version, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                if (version == currentVersion) {
                    Text(stringResource(R.string.whats_new_this_version), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
                Icon(
                    painterResource(R.drawable.ic_expand_more),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.rotate(if (expanded) 180f else 0f),
                )
            }
            AnimatedVisibility(expanded) {
                BulletList(release.drop(1), Modifier.padding(bottom = 16.dp))
            }
        }
    }
}

@Composable
private fun BulletList(points: List<String>, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        points.forEach { point ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("•", modifier = Modifier.clearAndSetSemantics {}) // TalkBack reads the point, not "bullet"
                Text(point)
            }
        }
    }
}

private const val UPI_ID = "cleansms@axl"

/**
 * Support Clean SMS: a tap shows a UPI QR code and the UPI ID to copy; a long press copies the ID directly.
 * UPI apps block upi://pay links opened from other apps for person-to-person payments, but they accept the
 * same link from a scanned QR code (a screenshot picked in their scanner works on this phone) or a pasted ID.
 */
@Composable
private fun DonateRow() {
    val context = LocalContext.current
    var showQr by remember { mutableStateOf(false) }
    // Android 13+ shows its own "copied" confirmation, so there's no toast
    fun copyId() {
        context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("UPI ID", UPI_ID))
    }
    SettingsMenuRow(
        icon = R.drawable.ic_favorite,
        title = stringResource(R.string.settings_donate_title),
        summary = stringResource(R.string.settings_donate_subtitle, UPI_ID),
        modifier = Modifier.combinedClickable(
            onClickLabel = stringResource(R.string.settings_donate_action),
            onLongClickLabel = stringResource(R.string.settings_donate_copy_action),
            onLongClick = ::copyId,
            onClick = { showQr = true },
        ),
    )
    if (showQr) {
        AlertDialog(
            onDismissRequest = { showQr = false },
            title = { Text(stringResource(R.string.settings_donate_title)) },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    // Fixed black on white in both themes: scanners need the contrast
                    Image(
                        painterResource(R.drawable.upi_qr),
                        contentDescription = stringResource(R.string.settings_donate_qr_description, UPI_ID),
                        modifier = Modifier.size(220.dp).clip(MaterialTheme.shapes.medium),
                    )
                    Text(stringResource(R.string.settings_donate_qr_hint, UPI_ID), style = MaterialTheme.typography.bodyMedium)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    copyId()
                    showQr = false
                }) { Text(stringResource(R.string.settings_donate_copy)) }
            },
            dismissButton = {
                TextButton(onClick = { showQr = false }) { Text(stringResource(R.string.settings_donate_close)) }
            },
        )
    }
}

/** The header's What's new: this version's changes. Opening it clears the dots that led here after an update. */
@Composable
private fun WhatsNewButton(versionName: String) {
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    IconButton(onClick = {
        open = true
        WhatsNew.markSeen(context)
    }) {
        BadgedBox(badge = { if (WhatsNew.unseen) NewDot() }) {
            Icon(painterResource(R.drawable.ic_new_releases), contentDescription = stringResource(R.string.whats_new))
        }
    }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(stringResource(R.string.whats_new)) },
            text = { Releases(currentVersion = versionName.substringBefore('-')) },
            confirmButton = { TextButton(onClick = { open = false }) { Text(stringResource(android.R.string.ok)) } },
        )
    }
}

/** The ? in a screen's header or a setting's row, for explanations too long to show there: opens them in a dialog. */
@Composable
private fun SettingInfo(title: String, points: List<String>, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    IconButton(onClick = { open = true }, modifier = modifier) {
        Icon(
            painterResource(R.drawable.ic_help_filled),
            contentDescription = stringResource(R.string.settings_help, title),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(title) },
            text = { BulletList(points) },
            confirmButton = { TextButton(onClick = { open = false }) { Text(stringResource(android.R.string.ok)) } },
        )
    }
}

@Composable
private fun SettingsLabel(text: String, topPadding: androidx.compose.ui.unit.Dp) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(top = topPadding, bottom = 8.dp),
    )
}

private data class ThemeOption(
    val mode: Int,
    @param:StringRes val label: Int,
    @param:DrawableRes val icon: Int,
)

private val themeOptions = listOf(
    ThemeOption(AppSettings.THEME_LIGHT, R.string.settings_theme_light, R.drawable.ic_sun),
    ThemeOption(AppSettings.THEME_DARK, R.string.settings_theme_dark, R.drawable.ic_moon),
    ThemeOption(AppSettings.THEME_SYSTEM, R.string.settings_theme_system, R.drawable.ic_brightness_auto),
)

@Composable
private fun ThemeSelector(selectedMode: Int, onSelected: (Int) -> Unit) {
    ConnectedChoiceRow(themeOptions, themeOptions.first { it.mode == selectedMode }, { onSelected(it.mode) }) { option, _ ->
        Icon(painterResource(option.icon), contentDescription = null, modifier = Modifier.size(ToggleButtonDefaults.IconSize))
        Spacer(Modifier.size(ToggleButtonDefaults.IconSpacing))
        Text(stringResource(option.label), maxLines = 1)
    }
}

@Composable
private fun FontSelector(
    selectedFont: AppSettings.FontFamily,
    onSelected: (AppSettings.FontFamily) -> Unit,
) {
    ConnectedChoiceRow(AppSettings.FontFamily.entries, selectedFont, onSelected) { font, _ ->
        Text(
            text = stringResource(R.string.settings_font_sample),
            fontFamily = when (font) {
                AppSettings.FontFamily.SANS_SERIF -> GoogleSansFlex
                AppSettings.FontFamily.MONOSPACE -> GoogleSansCode
                AppSettings.FontFamily.SYSTEM -> ComposeFontFamily.SansSerif
            },
            maxLines = 1,
        )
    }
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun DefaultTabRow(
    selectedTab: AppSettings.DefaultTab,
    allTabEnabled: Boolean,
    onSelected: (AppSettings.DefaultTab) -> Unit,
) {
    SettingsDropdownRow(
        title = stringResource(R.string.settings_default_tab),
        subtitle = null,
        selectedLabel = stringResource(selectedTab.labelResource()),
        options = (listOf(AppSettings.DefaultTab.ALL) + AppSettings.DefaultTab.entries.filterNot { it == AppSettings.DefaultTab.ALL })
            .filter { it != AppSettings.DefaultTab.ALL || allTabEnabled }
            .map { it to stringResource(it.labelResource()) },
        testTag = SettingsTestTags.DEFAULT_TAB,
        onSelected = onSelected,
    )
}

/** Slider stops: short enough for one-off codes, long enough to look one up again. */
private val OTP_KEEP_STOPS = listOf(1.hours, 2.hours, 3.hours, 6.hours, 12.hours, 1.days, 2.days, 3.days, 5.days, 7.days, 14.days, 30.days)

@Composable
private fun OtpAutoDeleteRow(
    after: Duration,
    countDeletedNow: (after: Duration, includeExisting: Boolean) -> Int,
    onSave: (after: Duration, includeExisting: Boolean) -> Unit,
) {
    var editing by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(SettingsTestTags.OTP_AUTO_DELETE)
            .clickable(role = Role.Button) { editing = true }
            .padding(vertical = 8.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.settings_otp_auto_delete_title), style = MaterialTheme.typography.titleMedium)
            Text(
                text = stringResource(R.string.settings_otp_auto_delete_subtitle),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        Text(
            text = if (after.isPositive()) stringResource(R.string.settings_otp_auto_delete_after, durationLabel(after))
            else stringResource(R.string.settings_otp_auto_delete_never),
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(start = 16.dp),
        )
    }
    if (editing) {
        OtpAutoDeleteDialog(
            current = after,
            countDeletedNow = countDeletedNow,
            onSave = { newAfter, includeExisting -> onSave(newAfter, includeExisting); editing = false },
            onDismiss = { editing = false },
        )
    }
}

@Composable
private fun OtpAutoDeleteDialog(
    current: Duration,
    countDeletedNow: (after: Duration, includeExisting: Boolean) -> Int,
    onSave: (after: Duration, includeExisting: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val isOn = current.isPositive()
    var stop by remember {
        mutableIntStateOf(if (isOn) OTP_KEEP_STOPS.indexOfFirst { it >= current }.takeIf { it >= 0 } ?: OTP_KEEP_STOPS.lastIndex
        else OTP_KEEP_STOPS.indexOf(1.days))
    }
    // Turning it on asks whether OTPs already on the phone count too; changing it later keeps that choice.
    var includeExisting by remember { mutableStateOf(false) }
    val after = OTP_KEEP_STOPS[stop]
    val deletedNow by produceState<Int?>(null, after, includeExisting) {
        value = null
        value = withContext(Dispatchers.IO) { countDeletedNow(after, includeExisting) }
    }
    val afterLabel = durationLabel(after)
    AlertDialog(
        modifier = Modifier.testTag(SettingsTestTags.OTP_AUTO_DELETE_DIALOG),
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_otp_auto_delete_title)) },
        text = {
            Column {
                Text(
                    stringResource(R.string.settings_otp_auto_delete_after, afterLabel),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                Slider(
                    value = stop.toFloat(),
                    onValueChange = { stop = it.roundToInt() },
                    valueRange = 0f..OTP_KEEP_STOPS.lastIndex.toFloat(),
                    steps = OTP_KEEP_STOPS.size - 2,
                    modifier = Modifier.testTag(SettingsTestTags.OTP_AUTO_DELETE_SLIDER),
                )
                Row {
                    Text(durationLabel(OTP_KEEP_STOPS.first()), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    Text(durationLabel(OTP_KEEP_STOPS.last()), style = MaterialTheme.typography.bodySmall)
                }
                if (!isOn) {
                    Text(
                        stringResource(R.string.settings_otp_auto_delete_scope),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(top = 16.dp, bottom = 4.dp),
                    )
                    ScopeOption(
                        selected = !includeExisting,
                        title = stringResource(R.string.settings_otp_auto_delete_new_only),
                        detail = stringResource(R.string.settings_otp_auto_delete_new_only_detail),
                        onClick = { includeExisting = false },
                    )
                    ScopeOption(
                        selected = includeExisting,
                        title = stringResource(R.string.settings_otp_auto_delete_existing),
                        detail = deletedNowText(deletedNow, afterLabel, explainNone = true),
                        testTag = SettingsTestTags.OTP_AUTO_DELETE_EXISTING,
                        onClick = { includeExisting = true },
                    )
                } else {
                    deletedNow?.takeIf { it > 0 }?.let {
                        Text(
                            deletedNowText(it, afterLabel, explainNone = false),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(top = 16.dp),
                        )
                    }
                }
                Text(
                    stringResource(R.string.settings_otp_auto_delete_subtitle),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 16.dp),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(after, includeExisting) }) {
                Text(stringResource(if (isOn) R.string.settings_otp_auto_delete_save else R.string.settings_otp_auto_delete_confirm))
            }
        },
        dismissButton = {
            Row {
                if (isOn) {
                    TextButton(onClick = { onSave(Duration.ZERO, false) }) { Text(stringResource(R.string.settings_otp_auto_delete_turn_off)) }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.dialog_delete_negative)) }
            }
        },
    )
}

@Composable
private fun ScopeOption(selected: Boolean, title: String, detail: String, onClick: () -> Unit, testTag: String = "") {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 4.dp),
    ) {
        RadioButton(selected = selected, onClick = null)
        Column(modifier = Modifier.padding(start = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(detail, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun deletedNowText(count: Int?, afterLabel: String, explainNone: Boolean): String = when {
    count == null -> stringResource(R.string.settings_otp_auto_delete_counting)
    count == 0 && explainNone -> stringResource(R.string.settings_otp_auto_delete_none_now, afterLabel)
    else -> pluralStringResource(R.plurals.settings_otp_auto_delete_deleted_now, count, count, afterLabel)
}

@Composable
private fun durationLabel(duration: Duration): String {
    val days = duration.inWholeDays.toInt()
    val hours = duration.inWholeHours.toInt()
    return if (days >= 1 && duration == days.days) pluralStringResource(R.plurals.duration_days, days, days)
    else pluralStringResource(R.plurals.duration_hours, hours, hours)
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun <T> SettingsDropdownRow(
    title: String,
    subtitle: String?,
    selectedLabel: String,
    options: List<Pair<T, String>>,
    testTag: String,
    onSelected: (T) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = it },
        ) {
            TextButton(
                onClick = { expanded = true },
                modifier = Modifier
                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                    .testTag(testTag),
            ) {
                Text(selectedLabel)
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_drop_down),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
            }
            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = Modifier.width(168.dp),
            ) {
                options.forEach { (value, label) ->
                    DropdownMenuItem(
                        text = { Text(label) },
                        onClick = {
                            onSelected(value)
                            expanded = false
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit,
    info: List<String>? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .padding(vertical = 8.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = subtitle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2, // anything longer belongs behind the ?
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        if (info != null) SettingInfo(title, info)
        Switch(
            checked = checked,
            onCheckedChange = null,
            modifier = Modifier.padding(start = if (info != null) 4.dp else 16.dp),
        )
    }
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant,
        modifier = Modifier.padding(vertical = 4.dp),
    )
}

@Composable
private fun SettingsLink(text: String, onClick: () -> Unit) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 16.dp),
    )
}

@StringRes
private fun AppSettings.DefaultTab.labelResource(): Int = when (this) {
    AppSettings.DefaultTab.ALL -> R.string.tab_all
    AppSettings.DefaultTab.OTP -> R.string.tab_otp
    AppSettings.DefaultTab.PERSONAL -> R.string.category_personal
    AppSettings.DefaultTab.TRANSACTIONAL -> R.string.category_transactions
    AppSettings.DefaultTab.SERVICE -> R.string.category_service
    AppSettings.DefaultTab.PROMOTIONAL -> R.string.category_promotions
    AppSettings.DefaultTab.GOVERNMENT -> R.string.category_government
}

