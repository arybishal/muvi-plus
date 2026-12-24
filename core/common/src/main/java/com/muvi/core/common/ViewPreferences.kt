package com.muvi.core.common

import android.content.Context

/**
 * Durable List/Grid/Compact view choice.
 *
 * Folder contents remember their own view (keyed by folder name/bucket),
 * other video tabs share one global choice. Unseen folders/tabs default
 * to List. commit() so the choice survives an immediate app close.
 */
object ViewPreferences {
    private const val PREFS_NAME = "muvi_view"
    private const val KEY_GLOBAL = "view_global"
    private const val KEY_FOLDER_PREFIX = "view_folder_"

    val VALID = setOf("LIST", "GRID", "COMPACT")
    const val DEFAULT = "LIST"

    /** Pure mapping helper (unit-testable). */
    fun resolve(saved: String?): String = saved?.takeIf { it in VALID } ?: DEFAULT

    /** Pure key helper (unit-testable): stable per folder name. */
    fun folderKey(folder: String): String =
        KEY_FOLDER_PREFIX + folder.trim().lowercase().hashCode().toUInt().toString(16)

    fun loadGlobal(context: Context): String = load(context, KEY_GLOBAL)

    fun saveGlobal(context: Context, value: String) = save(context, KEY_GLOBAL, value)

    fun loadForFolder(context: Context, folder: String): String =
        load(context, folderKey(folder))

    fun saveForFolder(context: Context, folder: String, value: String) =
        save(context, folderKey(folder), value)

    private fun load(context: Context, key: String): String =
        runCatching {
            resolve(
                context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .getString(key, null)
            )
        }.getOrDefault(DEFAULT)

    private fun save(context: Context, key: String, value: String) {
        runCatching {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putString(key, resolve(value)).commit()
        }
    }
}
