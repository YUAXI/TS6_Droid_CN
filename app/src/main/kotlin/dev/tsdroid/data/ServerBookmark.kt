package dev.tsdroid.data

data class ServerBookmark(
    val name: String,
    val address: String,
    val nickname: String,
    val password: String? = null,
    val channel: String? = null,
    val serverName: String? = null,
    val iconId: Long = 0,
    val emblem: String? = null,
)

/** Match a new connection by the address the user typed, never its resolved IP.
 * An explicit edit targets the selected row, including in older lists with duplicates. */
internal fun List<ServerBookmark>.withBookmark(bookmark: ServerBookmark, editingIndex: Int): List<ServerBookmark> {
    val index = if (editingIndex >= 0) editingIndex else indexOfFirst { it.address == bookmark.address }
    if (index == -1) return this + bookmark
    val old = getOrNull(index) ?: return this
    val sameServer = old.address == bookmark.address
    return toMutableList().apply {
        this[index] = bookmark.copy(
            name = if (sameServer) old.name else bookmark.name,
            serverName = if (sameServer) old.serverName else null,
            iconId = if (sameServer) old.iconId else 0L,
            emblem = old.emblem,
        )
    }
}
