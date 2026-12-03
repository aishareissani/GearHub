package org.umn.gearhub.data.model

enum class SyncState {
    SYNCED,
    PENDING_UPSERT,
    PENDING_DELETE;

    companion object {
        fun fromString(value: String?): SyncState =
            entries.firstOrNull { it.name == value } ?: SYNCED
    }
}
