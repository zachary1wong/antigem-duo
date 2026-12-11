package ai.antigem.ui.dual

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableStateOf

/**
 * Duo: the workbench's own little settings.
 *
 * Two things survive a restart because the PRD asks for them: whether the conversation column is collapsed, and which
 * commands sit in the "/" panel's "common" section. Deliberately a plain SharedPreferences file of its own instead of
 * going through the app's Datastore preferences: nothing on the upper screen reads them, and a Duo-only file keeps the
 * upstream settings untouched.
 */
object DualPrefs {
    private const val FILE = "duo_workbench"
    private const val KEY_LIST_COLLAPSED = "list_collapsed"
    private const val KEY_FAVORITE_COMMANDS = "favorite_commands"

    /** The PRD's first ten "common" commands, by name (the leading "/" is not stored). */
    val DEFAULT_FAVORITES: List<String> =
        listOf("model", "settings", "new", "clear", "compact", "help", "stop", "files", "terminal", "history")

    private var prefs: SharedPreferences? = null

    /** The conversation column is collapsed into a 48dp strip. */
    val listCollapsed = mutableStateOf(false)

    /** Command names (without "/") shown first in the command panel, in this order. */
    val favoriteCommands = mutableStateOf(DEFAULT_FAVORITES)

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        prefs = p
        listCollapsed.value = p.getBoolean(KEY_LIST_COLLAPSED, false)
        favoriteCommands.value = p.getString(KEY_FAVORITE_COMMANDS, null)
            ?.split(",")
            ?.map { it.trim().removePrefix("/") }
            ?.filter { it.isNotEmpty() }
            ?.takeIf { it.isNotEmpty() }
            ?: DEFAULT_FAVORITES
    }

    fun setListCollapsed(collapsed: Boolean) {
        listCollapsed.value = collapsed
        prefs?.edit()?.putBoolean(KEY_LIST_COLLAPSED, collapsed)?.apply()
    }

    /** Adds or removes one command from the common section (the panel's star button). */
    fun toggleFavorite(name: String) {
        val key = name.removePrefix("/")
        if (key.isBlank()) return
        val next = favoriteCommands.value.toMutableList()
        if (next.remove(key)) {
            // never leave the section empty: an empty "common" list is more confusing than one long-pressed entry
            if (next.isEmpty()) next += key
        } else {
            next += key
        }
        favoriteCommands.value = next
        prefs?.edit()?.putString(KEY_FAVORITE_COMMANDS, next.joinToString(","))?.apply()
    }

    fun isFavorite(name: String): Boolean = name.removePrefix("/") in favoriteCommands.value
}
