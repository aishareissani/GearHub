package org.umn.gearhub.util

object VerificationPolicy {
    /** Server flag wins across devices; the local flag keeps offline sessions and pre-migration users verified. */
    fun isVerified(serverVerified: Boolean, localVerified: Boolean): Boolean =
        serverVerified || localVerified

    /** Already-verified users on this device whose account has no server flag yet. */
    fun needsServerSync(serverVerified: Boolean, localVerified: Boolean): Boolean =
        localVerified && !serverVerified
}
