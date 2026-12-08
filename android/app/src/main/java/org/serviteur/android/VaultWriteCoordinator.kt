package org.serviteur.android

import java.util.concurrent.atomic.AtomicLong

/**
 * Separates instantaneous owner permission changes from slow SAF provider I/O.
 *
 * A commit is authorized under permissionGate, then performs its entire write,
 * verification and best-effort recovery under providerGate without holding the
 * owner's gate. Revoking a grant is always immediate even if a provider hangs.
 *
 * Work that crossed the commit boundary before a revocation is already in
 * flight and must finish its write/recovery rather than abandon a truncated file.
 * Work that enters afterwards is rejected. No new commit may enter on an old
 * generation after a revocation.
 */
internal class VaultWriteCoordinator {
    private val permissionGate = Any()
    private val providerGate = Any()
    private val generation = AtomicLong()

    fun revoke(change: () -> Unit) {
        synchronized(permissionGate) {
            change()
            generation.incrementAndGet()
        }
    }

    /** Execute a brief operation under the same gate as all share changes. */
    fun <T> withPermissionGate(action: () -> T): T =
        synchronized(permissionGate) { action() }

    /**
     * Final-send linearization: if a user revokes sharing first, the response is
     * discarded. If the socket enqueue obtains the gate first, it is authorized
     * before the revocation returns. Never hold this gate during provider I/O.
     */
    fun sendIfAuthorized(epoch: Long, allowed: () -> Boolean, send: () -> Unit): Boolean =
        synchronized(permissionGate) {
            if (generation.get() != epoch || !allowed()) false
            else { send(); true }
        }

    fun snapshot(): Long = generation.get()

    fun requireGrant(epoch: Long, allowed: () -> Boolean) {
        synchronized(permissionGate) {
            check(generation.get() == epoch && allowed()) {
                "Vault sharing changed or ended"
            }
        }
    }

    fun <T> commit(authorize: () -> Unit, operation: () -> T): T =
        synchronized(providerGate) {
            // The authorized commit begins here, before provider operations.
            synchronized(permissionGate) { authorize() }
            operation()
        }
}
