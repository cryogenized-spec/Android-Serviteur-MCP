package org.serviteur.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.concurrent.Callable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class VaultWriteCoordinatorTest {
    @Test
    fun ownerCanRevokeWhileSlowProviderIsBlockedAndOlderQueuedCommitFails() {
        val coordinator = VaultWriteCoordinator()
        var allowed = true
        val gateEntered = CountDownLatch(1)
        val releaseProvider = CountDownLatch(1)
        val executor = Executors.newFixedThreadPool(2)
        try {
            val oldEpoch = coordinator.snapshot()
            val write = executor.submit(Callable {
                coordinator.commit(
                    { coordinator.requireGrant(oldEpoch) { allowed } }
                ) {
                    gateEntered.countDown()
                    check(releaseProvider.await(5, TimeUnit.SECONDS)) { "Test provider timed out" }
                    "committed"
                }
            })
            assertTrue("Write did not begin", gateEntered.await(3, TimeUnit.SECONDS))

            // This is the same short setter path used by Clear shared vault and
            // disconnect. It must complete before the blocked provider is released.
            val revoke = executor.submit(Callable {
                coordinator.revoke { allowed = false }
                "revoked"
            })
            assertEquals("revoked", revoke.get(2, TimeUnit.SECONDS))
            assertFalse("Provider was unexpectedly released", releaseProvider.count == 0L)

            releaseProvider.countDown()
            assertEquals("committed", write.get(3, TimeUnit.SECONDS))

            try {
                coordinator.commit(
                    { coordinator.requireGrant(oldEpoch) { allowed } }
                ) { "unwanted write" }
                fail("A new operation was authorized after revocation")
            } catch (_: IllegalStateException) {
                // Success: only work already committed before revocation can finish.
            }
        } finally {
            releaseProvider.countDown()
            executor.shutdownNow()
        }
    }

    @Test
    fun revokedVaultCannotSendAnAlreadyCompletedReadOrListing() {
        val coordinator = VaultWriteCoordinator()
        var shared = true
        val originalGrant = coordinator.snapshot()
        var disclosures = 0

        coordinator.revoke { shared = false }
        val sent = coordinator.sendIfAuthorized(originalGrant, { shared }) {
            disclosures++
        }
        assertFalse(sent)
        assertEquals(0, disclosures)

        // A later grant must not let the stale result from the old grant escape.
        coordinator.revoke { shared = true }
        assertFalse(coordinator.sendIfAuthorized(originalGrant, { shared }) { disclosures++ })
        assertEquals(0, disclosures)
        assertTrue(coordinator.sendIfAuthorized(coordinator.snapshot(), { shared }) { disclosures++ })
        assertEquals(1, disclosures)
    }

    @Test
    fun revocationAndSocketEnqueueShareAnAtomicBoundary() {
        val coordinator = VaultWriteCoordinator()
        var shared = true
        val originalGrant = coordinator.snapshot()
        val inSend = CountDownLatch(1)
        val releaseSend = CountDownLatch(1)
        val executor = Executors.newFixedThreadPool(2)
        try {
            val send = executor.submit(Callable {
                coordinator.sendIfAuthorized(originalGrant, { shared }) {
                    inSend.countDown()
                    check(releaseSend.await(5, TimeUnit.SECONDS))
                }
            })
            assertTrue(inSend.await(3, TimeUnit.SECONDS))
            val revoke = executor.submit(Callable { coordinator.revoke { shared = false } })
            // A response already enqueued before revocation's lock boundary can
            // finish; the revoke call cannot return until enqueue completes.
            assertFalse(revoke.isDone)
            releaseSend.countDown()
            assertTrue(send.get(3, TimeUnit.SECONDS))
            revoke.get(3, TimeUnit.SECONDS)
            assertFalse(coordinator.sendIfAuthorized(originalGrant, { shared }) { fail("stale disclosure") })
        } finally {
            releaseSend.countDown()
            executor.shutdownNow()
        }
    }

    @Test
    fun aRevokedGrantCannotBeginACommit() {
        val coordinator = VaultWriteCoordinator()
        val oldEpoch = coordinator.snapshot()
        coordinator.revoke { }
        var modified = false
        try {
            coordinator.commit({ coordinator.requireGrant(oldEpoch) { true } }) {
                modified = true
            }
            fail("Expected a revoked operation to be rejected")
        } catch (_: IllegalStateException) {
            assertFalse(modified)
        }
    }
}
