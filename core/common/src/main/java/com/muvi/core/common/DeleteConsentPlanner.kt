package com.muvi.core.common

/** How one item in a delete batch can be removed. */
enum class DeleteItemKind {
    /** MediaStore row owned by this app: deletes directly, no consent. */
    OWNED,

    /** MediaStore row owned by another app (or owner unknown): needs system consent. */
    NEEDS_CONSENT,

    /** MediaStore row already gone (e.g. the system deleted it after consent). */
    ALREADY_GONE,

    /** file:// path, stream row, or non-MediaStore uri: handled directly. */
    DIRECT,
}

data class DeletePlanItem(
    val id: String,
    val kind: DeleteItemKind,
    /** MediaStore volume name; consent requests must not mix volumes. */
    val volume: String = "external",
)

/**
 * Decides the consent step for a batch delete BEFORE anything is deleted.
 *
 * Android 11+ (API 30): deleting media this app does not own throws a plain
 * SecurityException, so consent must be requested up front with
 * MediaStore.createDeleteRequest for the whole non-owned batch (one volume
 * per request). Deleting the owned files first and asking afterwards leaves
 * a half-deleted folder when consent cannot be built or is denied.
 *
 * Returns the ids to include in the next consent request, or null when the
 * batch may proceed to delete directly.
 */
fun nextDeleteConsentGroup(items: List<DeletePlanItem>, sdkInt: Int): List<String>? {
    if (sdkInt < 30) return null
    val pending = items.filter { it.kind == DeleteItemKind.NEEDS_CONSENT }
    if (pending.isEmpty()) return null
    val firstVolume = pending.first().volume
    return pending.filter { it.volume == firstVolume }.map { it.id }
}
