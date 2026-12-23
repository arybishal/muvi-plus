package com.muvi.core.common

import android.content.Context

/**
 * Durable sort-choice storage.
 *
 * Sort selections used to live only in Compose `rememberSaveable` state, so
 * they survived rotation but reset to the default whenever the app process
 * was closed/killed. These preferences survive cold launch, process death,
 * library rescans and update installs.
 */
object SortPreferences {
    private const val PREFS_NAME = "muvi_sort"

    const val KEY_VIDEO_SORT = "video_sort"
    const val KEY_LIBRARY_SORT = "library_sort"

    /** Pure mapping helper (unit-testable): unknown/missing values fall back. */
    fun resolve(saved: String?, valid: Set<String>, default: String): String =
        saved?.takeIf { it in valid } ?: default

    fun load(context: Context, key: String, valid: Set<String>, default: String): String =
        runCatching {
            resolve(
                context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(key, null),
                valid,
                default,
            )
        }.getOrDefault(default)

    fun save(context: Context, key: String, value: String) {
        // commit() (not apply()) so the choice is on disk even if the user
        // closes/kills the app immediately after sorting.
        runCatching {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putString(key, value).commit()
        }
    }
}

/**
 * Natural, case-insensitive name order: embedded numbers compare by value,
 * so series episodes sort E1, E2, ... E10 instead of E1, E10, E2.
 */
fun naturalNameCompare(a: String, b: String): Int {
    var i = 0
    var j = 0
    while (i < a.length && j < b.length) {
        val ca = a[i]
        val cb = b[j]
        if (ca.isDigit() && cb.isDigit()) {
            var iEnd = i
            while (iEnd < a.length && a[iEnd].isDigit()) iEnd++
            var jEnd = j
            while (jEnd < b.length && b[jEnd].isDigit()) jEnd++
            val numA = a.substring(i, iEnd).trimStart('0')
            val numB = b.substring(j, jEnd).trimStart('0')
            if (numA.length != numB.length) return numA.length - numB.length
            val byDigits = numA.compareTo(numB)
            if (byDigits != 0) return byDigits
            // Same value: fewer leading zeros first (E2 before E02).
            val zeros = (iEnd - i) - (jEnd - j)
            if (zeros != 0) return zeros
            i = iEnd
            j = jEnd
        } else {
            val byChar = ca.lowercaseChar().compareTo(cb.lowercaseChar())
            if (byChar != 0) return byChar
            i++
            j++
        }
    }
    return (a.length - i) - (b.length - j)
}

fun <T> naturalNameComparator(selector: (T) -> String): Comparator<T> =
    Comparator { x, y -> naturalNameCompare(selector(x), selector(y)) }
