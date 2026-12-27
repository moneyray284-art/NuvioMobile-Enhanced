package com.nuvio.app.core.sync

import com.nuvio.app.core.auth.AuthState
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class UnsyncedChangesTrackerTest {
    private var payload: String? = null
    private var auth: AuthState = account("one")

    @Test
    fun changesBeforeTheFirstSyncNeverCountAsUnsynced() {
        val tracker = tracker()

        tracker.markChanged(SyncedData.ProfileSettings, 1)

        assertFalse(tracker.hasPending(SyncedData.ProfileSettings, 1))
    }

    @Test
    fun changeStaysPendingAcrossARestartUntilItIsSynced() {
        tracker().run {
            markSynced(SyncedData.ProfileSettings, 1, revision(SyncedData.ProfileSettings, 1))
            markChanged(SyncedData.ProfileSettings, 1)
        }

        val restarted = tracker()
        assertTrue(restarted.hasPending(SyncedData.ProfileSettings, 1))
        assertFalse(restarted.hasPending(SyncedData.ProfileSettings, 2))
        assertFalse(restarted.hasPending(SyncedData.Collections, 1))

        restarted.markSynced(SyncedData.ProfileSettings, 1, restarted.revision(SyncedData.ProfileSettings, 1))
        assertFalse(tracker().hasPending(SyncedData.ProfileSettings, 1))
    }

    @Test
    fun changeMadeDuringAnUploadStaysPending() {
        val tracker = tracker()
        tracker.markSynced(SyncedData.Collections, 1, tracker.revision(SyncedData.Collections, 1))
        tracker.markChanged(SyncedData.Collections, 1)
        val uploaded = tracker.revision(SyncedData.Collections, 1)
        tracker.markChanged(SyncedData.Collections, 1)

        tracker.markSynced(SyncedData.Collections, 1, uploaded)

        assertTrue(tracker.hasPending(SyncedData.Collections, 1))
    }

    @Test
    fun changeMadeBeforeTheSessionIsRestoredIsRemembered() {
        tracker().run { markSynced(SyncedData.Collections, 1, revision(SyncedData.Collections, 1)) }
        auth = AuthState.Loading

        tracker().markChanged(SyncedData.Collections, 1)

        auth = account("one")
        assertTrue(tracker().hasPending(SyncedData.Collections, 1))
    }

    @Test
    fun anotherAccountNeverInheritsPendingChanges() {
        val tracker = tracker()
        tracker.markSynced(SyncedData.HomeCatalogs, 1, tracker.revision(SyncedData.HomeCatalogs, 1))
        tracker.markChanged(SyncedData.HomeCatalogs, 1)

        auth = account("two")
        assertFalse(tracker.hasPending(SyncedData.HomeCatalogs, 1))
        auth = account("one", anonymous = true)
        assertFalse(tracker.hasPending(SyncedData.HomeCatalogs, 1))
    }

    @Test
    fun signingOutAndDeletingAProfileForgetPendingChanges() {
        val tracker = tracker()
        for (profile in 1..2) {
            tracker.markSynced(SyncedData.Collections, profile, tracker.revision(SyncedData.Collections, profile))
            tracker.markChanged(SyncedData.Collections, profile)
        }

        tracker.forgetProfile(2)
        assertTrue(tracker.hasPending(SyncedData.Collections, 1))
        assertFalse(tracker.hasPending(SyncedData.Collections, 2))

        tracker.clear()
        assertFalse(tracker.hasPending(SyncedData.Collections, 1))
        tracker.markChanged(SyncedData.Collections, 1)
        assertFalse(tracker().hasPending(SyncedData.Collections, 1))
    }

    private fun tracker() = UnsyncedChangesTracker(
        loadPayload = { payload },
        savePayload = { payload = it },
        authState = { auth },
    )

    private fun account(id: String, anonymous: Boolean = false) =
        AuthState.Authenticated(userId = id, email = null, isAnonymous = anonymous)
}
