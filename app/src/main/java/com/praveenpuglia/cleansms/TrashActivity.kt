package com.praveenpuglia.cleansms

import android.app.Application
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.praveenpuglia.cleansms.ui.WithBackgroundAccessBanner
import com.praveenpuglia.cleansms.ui.theme.CleanSmsTheme
import com.praveenpuglia.cleansms.ui.trash.OpenedTrash
import com.praveenpuglia.cleansms.ui.trash.TrashItem
import com.praveenpuglia.cleansms.ui.trash.TrashScreen
import com.praveenpuglia.cleansms.ui.useSlideTransitions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Deleted messages and conversations, to restore or delete for good. */
class TrashActivity : AppCompatActivity() {
    private val trash: TrashViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        FontThemeHelper.apply(this)
        AppCompatDelegate.setDefaultNightMode(AppSettings.getThemeMode(this))
        super.onCreate(savedInstanceState)
        useSlideTransitions()
        setContent {
            CleanSmsTheme {
                WithBackgroundAccessBanner {
                    TrashScreen(
                        items = trash.items,
                        opened = trash.opened,
                        onOpen = trash::open,
                        onClose = { trash.opened = null },
                        onBack = ::finish,
                        onRestore = trash::restore,
                        onDeleteForever = trash::deleteForever,
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        trash.reload()
    }
}

class TrashViewModel(private val app: Application) : AndroidViewModel(app) {
    /** Null until loaded. */
    var items by mutableStateOf<List<TrashItem>?>(null); private set

    var opened by mutableStateOf<OpenedTrash?>(null)

    fun open(item: TrashItem) {
        viewModelScope.launch {
            val (messages, starred) = withContext(Dispatchers.IO) { Trash.messages(app, item.entry.id) }
            opened = OpenedTrash(item, messages, starred)
        }
    }

    fun reload() {
        viewModelScope.launch { items = withContext(Dispatchers.IO) { load() } }
    }

    fun restore(ids: Set<Long>) {
        opened = null
        viewModelScope.launch {
            val restored = withContext(Dispatchers.IO) { Trash.restore(app, ids) }
            Toast.makeText(app, if (restored > 0) R.string.trash_restored else R.string.trash_restore_failed, Toast.LENGTH_SHORT).show()
            reload()
        }
    }

    fun deleteForever(ids: Set<Long>) {
        opened = null
        viewModelScope.launch {
            withContext(Dispatchers.IO) { Trash.deleteForever(app, ids) }
            reload()
        }
    }

    private fun load(): List<TrashItem> {
        val now = System.currentTimeMillis()
        return Trash.entries(app).map { entry ->
            val contact = ContactDirectory.resolve(app, entry.address)?.takeIf(ContactInfo::hasAny)
            TrashItem(
                entry = entry,
                name = contact?.name ?: entry.address,
                photoUri = if (contact != null) contact.photoUri else SenderBrands.logoUri(app, entry.address),
                daysLeft = entry.daysLeft(now),
            )
        }
    }
}
