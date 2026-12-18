package org.umn.gearhub.util

import org.junit.Assert.assertEquals
import org.junit.Test

class VerificationPolicyTest {
    @Test
    fun serverFlagVerifiesWithoutLocalFlag() {
        assertEquals(true, VerificationPolicy.isVerified(serverVerified = true, localVerified = false))
    }

    @Test
    fun localFlagVerifiesWhenServerFlagMissing() {
        assertEquals(true, VerificationPolicy.isVerified(serverVerified = false, localVerified = true))
    }

    @Test
    fun neitherFlagMeansUnverified() {
        assertEquals(false, VerificationPolicy.isVerified(serverVerified = false, localVerified = false))
    }

    @Test
    fun syncsOnlyWhenLocalVerifiedAndServerNot() {
        assertEquals(true, VerificationPolicy.needsServerSync(serverVerified = false, localVerified = true))
        assertEquals(false, VerificationPolicy.needsServerSync(serverVerified = true, localVerified = true))
        assertEquals(false, VerificationPolicy.needsServerSync(serverVerified = true, localVerified = false))
        assertEquals(false, VerificationPolicy.needsServerSync(serverVerified = false, localVerified = false))
    }
}
