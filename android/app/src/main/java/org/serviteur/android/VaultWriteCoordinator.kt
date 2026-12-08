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
