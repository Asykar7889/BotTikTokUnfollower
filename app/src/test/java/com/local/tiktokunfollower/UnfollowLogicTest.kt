package com.local.tiktokunfollower

import com.local.tiktokunfollower.state.UnfollowState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UnfollowLogicTest {

    @Test
    fun matchesUnfollowButtonsAndRejectsRefollowOrMutualLabels() {
        assertTrue(UnfollowState.isUnfollowButtonLabel("Following"))
        assertTrue(UnfollowState.isUnfollowButtonLabel("  following  "))
        assertTrue(UnfollowState.isUnfollowButtonLabel("Mengikuti"))
        assertFalse(UnfollowState.isUnfollowButtonLabel("Friends"))
        assertFalse(UnfollowState.isUnfollowButtonLabel("Teman"))
        assertFalse(UnfollowState.isUnfollowButtonLabel("Follow"))
        assertFalse(UnfollowState.isUnfollowButtonLabel("Ikuti"))
        assertFalse(UnfollowState.isUnfollowButtonLabel("Follow back"))
        assertFalse(UnfollowState.isUnfollowButtonLabel("Ikuti balik"))
        assertFalse(UnfollowState.isUnfollowButtonLabel("Requested"))
        assertFalse(UnfollowState.isUnfollowButtonLabel("Diminta"))
        // Reject if contentDescription contains a forbidden label even when text looks valid.
        assertFalse(UnfollowState.isUnfollowButtonLabel("Following", "Follow back"))
        assertFalse(UnfollowState.isUnfollowButtonLabel(null, null))
    }

    @Test
    fun buildsStableRowFingerprintExcludingButtonText() {
        val fp1 = UnfollowState.buildRowFingerprint(listOf("Alice", "@alice_tt", "Following"))
        val fp2 = UnfollowState.buildRowFingerprint(listOf("alice", "@alice_tt", "Follow"))
        assertEquals("alice|@alice_tt", fp1)
        assertEquals(fp1, fp2)
    }

    @Test
    fun matchesPrivateAccountConfirmationButtons() {
        assertTrue(UnfollowState.isConfirmationButtonLabel("Unfollow"))
        assertTrue(UnfollowState.isConfirmationButtonLabel("Berhenti mengikuti"))
        assertFalse(UnfollowState.isConfirmationButtonLabel("Cancel"))
    }

    @Test
    fun whitelistIgnoresCaseAndLeadingAt() {
        val whitelist = setOf(
            UnfollowState.normalizeWhitelistEntry("  @BestFriend "),
            UnfollowState.normalizeWhitelistEntry("Alice Smith")
        )
        assertEquals(setOf("bestfriend", "alice smith"), whitelist)
        assertTrue(UnfollowState.isRowWhitelisted(listOf("John", "@bestfriend", "Following"), whitelist))
        assertTrue(UnfollowState.isRowWhitelisted(listOf("ALICE SMITH", "Following"), whitelist))
        assertFalse(UnfollowState.isRowWhitelisted(listOf("@random_user", "Following"), whitelist))
    }

    @Test
    fun detectsRateLimitWarnings() {
        assertNotNull(UnfollowState.findRateLimitKeyword(listOf("You're tapping too fast.")))
        assertNotNull(UnfollowState.findRateLimitKeyword(listOf("Anda terlalu cepat, coba lagi nanti")))
        assertNull(UnfollowState.findRateLimitKeyword(listOf("Following", "@user123")))
    }
}
