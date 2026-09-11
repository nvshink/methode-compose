package dev.methode.collaboration.testkit

import dev.methode.collaboration.core.SyncIds
import dev.methode.collaboration.core.WorkspacePaths
import dev.methode.document.markdown.MarkdownDocumentAdapter
import dev.methode.document.markdown.MarkdownMaterializer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertContentEquals
import kotlin.test.assertFalse
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WorkspaceSyncClientTest {
    @Test
    fun `phase 1 stable ids survive rename and move`() {
        val replica = InMemoryWorkspaceReplica(SyncIds.workspaceId("phase1"))
        val device = WorkspaceSyncClient(deviceId = SyncIds.deviceId("a"), replica = replica)
        val rootId = device.bootstrapRoot()
        val (entryId, documentId) = device.createMarkdownEntry(rootId, "note.md", "Hello\n", nowEpochMs = 1)
        device.flush()
        device.sync()

        val archiveId = SyncIds.entryId("archive")
        device.createDirectory(parentEntryId = rootId, entryId = archiveId, name = "archive", nowEpochMs = 2)
        device.renameEntry(entryId, "renamed.md", nowEpochMs = 3)
        device.moveEntry(entryId, archiveId, nowEpochMs = 4)
        device.flush()
        device.sync()

        val record = device.state().entries.getValue(entryId)
        assertEquals(entryId, record.entryId)
        assertEquals(documentId, record.documentId)
        assertEquals("workspace/archive/renamed.md", WorkspacePaths.relativePath(device.state().entries, entryId))
    }

    @Test
    fun `phase 3 outbox durable until flush`() {
        val replica = InMemoryWorkspaceReplica(SyncIds.workspaceId("phase3"))
        val device = WorkspaceSyncClient(deviceId = SyncIds.deviceId("a"), replica = replica)
        val rootId = device.bootstrapRoot()
        device.createMarkdownEntry(rootId, "note.md", "Hello\n", nowEpochMs = 1)

        assertFalse(device.state().outbox.isEmpty())

        device.flush()

        assertTrue(device.state().outbox.isEmpty())
    }

    @Test
    fun `phase 4 manifest sync propagates tombstone and restore`() {
        val replica = InMemoryWorkspaceReplica(SyncIds.workspaceId("phase4"))
        val a = WorkspaceSyncClient(deviceId = SyncIds.deviceId("a"), replica = replica)
        val b = WorkspaceSyncClient(deviceId = SyncIds.deviceId("b"), replica = replica)
        val rootId = a.bootstrapRoot()
        val (entryId, _) = a.createMarkdownEntry(rootId, "note.md", "Hello\n", nowEpochMs = 1)
        a.flush()
        b.importReplicaSnapshot()

        a.deleteEntry(entryId, nowEpochMs = 2)
        a.flush()
        b.sync()
        assertTrue(b.state().entries.getValue(entryId).isDeleted)

        a.restoreEntry(entryId, nowEpochMs = 3)
        a.flush()
        b.sync()
        assertFalse(b.state().entries.getValue(entryId).isDeleted)
    }

    @Test
    fun `phase 5 document delta sync converges two devices`() {
        val replica = InMemoryWorkspaceReplica(SyncIds.workspaceId("phase5"))
        val a = WorkspaceSyncClient(deviceId = SyncIds.deviceId("a"), replica = replica)
        val b = WorkspaceSyncClient(deviceId = SyncIds.deviceId("b"), replica = replica)
        val rootId = a.bootstrapRoot()
        val (_, documentId) = a.createMarkdownEntry(rootId, "note.md", "Hello\n", nowEpochMs = 1)
        a.flush()
        b.importReplicaSnapshot()

        a.replaceDocument(documentId, "Hello brave world\n", nowEpochMs = 2)
        a.flush()
        b.sync()

        assertEquals("Hello brave world\n", b.state().documents.getValue(documentId).markdown())
        assertEquals(
            a.state().documents.getValue(documentId).document,
            b.state().documents.getValue(documentId).document,
        )
    }

    @Test
    fun `phase 6 offline outbox replays on reconnect`() {
        val replica = InMemoryWorkspaceReplica(SyncIds.workspaceId("phase6"))
        val a = WorkspaceSyncClient(deviceId = SyncIds.deviceId("a"), replica = replica)
        val b = WorkspaceSyncClient(deviceId = SyncIds.deviceId("b"), replica = replica)
        val rootId = a.bootstrapRoot()
        a.grantRole(b.participantId, dev.methode.collaboration.core.WorkspaceRole.Editor, nowEpochMs = 1)
        a.flush()
        b.importReplicaSnapshot()
        val (_, documentId) = a.createMarkdownEntry(rootId, "note.md", "Hello\n", nowEpochMs = 2)
        a.flush()
        b.sync()

        b.disconnect()
        b.replaceDocument(documentId, "Hello offline\n", nowEpochMs = 3)
        assertFalse(b.state().outbox.isEmpty())

        b.reconnect()
        a.sync()

        assertTrue(b.state().outbox.isEmpty())
        assertEquals("Hello offline\n", a.state().documents.getValue(documentId).markdown())
    }

    @Test
    fun `phase 6 bootstrap imports current replica into new device`() {
        val replica = InMemoryWorkspaceReplica(SyncIds.workspaceId("phase6_bootstrap"))
        val owner = WorkspaceSyncClient(deviceId = SyncIds.deviceId("a"), replica = replica)
        val rootId = owner.bootstrapRoot()
        val (entryId, documentId) = owner.createMarkdownEntry(rootId, "note.md", "Hello\n", nowEpochMs = 1)
        owner.flush()

        val newcomer = WorkspaceSyncClient(deviceId = SyncIds.deviceId("c"), replica = replica)
        newcomer.importReplicaSnapshot()

        assertEquals("note.md", newcomer.state().entries.getValue(entryId).name)
        assertEquals("Hello\n", newcomer.state().documents.getValue(documentId).markdown())
    }

    @Test
    fun `phase 7 viewer cannot write`() {
        val replica = InMemoryWorkspaceReplica(SyncIds.workspaceId("phase7"))
        val owner = WorkspaceSyncClient(deviceId = SyncIds.deviceId("a"), replica = replica)
        val viewer = WorkspaceSyncClient(deviceId = SyncIds.deviceId("b"), replica = replica)
        val rootId = owner.bootstrapRoot()
        val (_, documentId) = owner.createMarkdownEntry(rootId, "note.md", "Hello\n", nowEpochMs = 1)
        owner.grantRole(viewer.participantId, dev.methode.collaboration.core.WorkspaceRole.Viewer, nowEpochMs = 2)
        owner.flush()
        viewer.importReplicaSnapshot()

        assertFailsWith<IllegalArgumentException> {
            viewer.replaceDocument(documentId, "Blocked\n", nowEpochMs = 3)
        }
    }

    @Test
    fun `phase 7 revoke editor blocks offline replay`() {
        val replica = InMemoryWorkspaceReplica(SyncIds.workspaceId("phase7_revoke"))
        val owner = WorkspaceSyncClient(deviceId = SyncIds.deviceId("a"), replica = replica)
        val editor = WorkspaceSyncClient(deviceId = SyncIds.deviceId("b"), replica = replica)
        val rootId = owner.bootstrapRoot()
        owner.grantRole(editor.participantId, dev.methode.collaboration.core.WorkspaceRole.Editor, nowEpochMs = 1)
        owner.flush()
        val (_, documentId) = owner.createMarkdownEntry(rootId, "note.md", "Hello\n", nowEpochMs = 2)
        owner.flush()
        editor.importReplicaSnapshot()

        editor.disconnect()
        editor.replaceDocument(documentId, "Offline change\n", nowEpochMs = 3)
        owner.revokeRole(editor.participantId, nowEpochMs = 4)
        owner.flush()

        assertFailsWith<IllegalArgumentException> {
            editor.reconnect()
        }
        assertFalse(editor.state().outbox.isEmpty())
    }

    @Test
    fun `phase 8 attachment sync propagates bytes and delete`() {
        val replica = InMemoryWorkspaceReplica(SyncIds.workspaceId("phase8"))
        val owner = WorkspaceSyncClient(deviceId = SyncIds.deviceId("a"), replica = replica)
        val editor = WorkspaceSyncClient(deviceId = SyncIds.deviceId("b"), replica = replica)
        val rootId = owner.bootstrapRoot()
        owner.grantRole(editor.participantId, dev.methode.collaboration.core.WorkspaceRole.Editor, nowEpochMs = 1)
        val (entryId, _) = owner.createMarkdownEntry(rootId, "note.md", "Hello\n", nowEpochMs = 2)
        owner.flush()
        editor.importReplicaSnapshot()

        val bytes = "png-bytes".encodeToByteArray()
        val assetId = editor.putAttachment(entryId, "image.png", bytes, "image/png", nowEpochMs = 3)
        editor.flush()
        owner.sync()

        val synced = owner.state().attachments.getValue(assetId)
        assertEquals("image.png", synced.name)
        assertContentEquals(bytes, synced.bytes)

        editor.deleteAttachment(assetId, nowEpochMs = 4)
        editor.flush()
        owner.sync()

        assertTrue(owner.state().attachments.getValue(assetId).isDeleted)
    }
}

private fun dev.methode.collaboration.core.DocumentRecord.markdown(): String =
    MarkdownMaterializer.materialize(MarkdownDocumentAdapter.wrap(document))
