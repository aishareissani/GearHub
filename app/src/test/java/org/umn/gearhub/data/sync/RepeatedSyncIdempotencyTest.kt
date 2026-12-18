package org.umn.gearhub.data.sync

import org.junit.Assert.assertEquals
import org.junit.Test
import org.umn.gearhub.data.model.SyncState

/**
 * Replays the SyncWorker push/pull contract against in-memory stores: the server is keyed by
 * `client_id` (Supabase `onConflict = "client_id"`) and Room is keyed by `clientId`. Running sync
 * repeatedly, including after a lost acknowledgement, must never create duplicate rows.
 */
class RepeatedSyncIdempotencyTest {

    private data class Row(val clientId: String, val title: String, val updatedAt: Long, val state: SyncState)

    private val server = mutableMapOf<String, Row>()
    private val local = mutableMapOf<String, Row>()

    private fun push(ackLost: Boolean = false) {
        local.values.toList().forEach { row ->
            if (SyncConflictResolver.planPush(row.state, serverId = null, deleted = false) != PushOperation.UPSERT) return@forEach
            server[row.clientId] = row.copy(state = SyncState.SYNCED)
            if (!ackLost) local[row.clientId] = row.copy(state = SyncState.SYNCED)
        }
    }

    private fun pull() {
        server.values.forEach { remote ->
            val existing = local[remote.clientId]
            val winner = existing?.let {
                SyncConflictResolver.resolveLww(it.updatedAt, remote.updatedAt, it.state)
            } ?: MergeWinner.REMOTE
            if (winner == MergeWinner.REMOTE) local[remote.clientId] = remote
        }
    }

    @Test
    fun repeatedSyncAfterLostAckKeepsOneRowPerClientId() {
        local["a"] = Row("a", "Kamera", updatedAt = 1L, state = SyncState.PENDING_UPSERT)
        local["b"] = Row("b", "Tenda", updatedAt = 1L, state = SyncState.PENDING_UPSERT)

        push(ackLost = true)
        repeat(3) { push(); pull() }

        assertEquals(setOf("a", "b"), server.keys)
        assertEquals(setOf("a", "b"), local.keys)
        assertEquals(listOf(SyncState.SYNCED, SyncState.SYNCED), local.values.map { it.state })
    }

    @Test
    fun offlineEditSyncedTwiceUpdatesInPlace() {
        server["a"] = Row("a", "Kamera", updatedAt = 1L, state = SyncState.SYNCED)
        pull()
        local["a"] = local.getValue("a").copy(title = "Kamera Mirrorless", updatedAt = 2L, state = SyncState.PENDING_UPSERT)

        repeat(2) { push(); pull() }

        assertEquals(1, server.size)
        assertEquals("Kamera Mirrorless", server.getValue("a").title)
        assertEquals("Kamera Mirrorless", local.getValue("a").title)
    }

    @Test
    fun fallbackClientIdIsStableAcrossSyncs() {
        assertEquals(
            SyncConflictResolver.fallbackClientId("rental", 42),
            SyncConflictResolver.fallbackClientId("rental", 42)
        )
    }
}
