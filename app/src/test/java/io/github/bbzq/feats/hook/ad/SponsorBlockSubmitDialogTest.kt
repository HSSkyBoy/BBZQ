package io.github.bbzq.feats.hook.ad

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SponsorBlockSubmitDialogTest {

    @Test
    fun parsesSecondsMinutesAndHours() {
        assertEquals(90.5, SponsorBlockSubmitDialog.parseTime("90.5")!!, 1e-9)
        assertEquals(83.5, SponsorBlockSubmitDialog.parseTime("1:23.5")!!, 1e-9)
        assertEquals(3723.0, SponsorBlockSubmitDialog.parseTime("1:02:03")!!, 1e-9)
        assertEquals(5.0, SponsorBlockSubmitDialog.parseTime(" 0:05 ")!!, 1e-9)
    }

    @Test
    fun rejectsMalformedInput() {
        assertNull(SponsorBlockSubmitDialog.parseTime(""))
        assertNull(SponsorBlockSubmitDialog.parseTime("1:"))
        assertNull(SponsorBlockSubmitDialog.parseTime("1:60"))
        assertNull(SponsorBlockSubmitDialog.parseTime("-3"))
        assertNull(SponsorBlockSubmitDialog.parseTime("1:2:3:4"))
        assertNull(SponsorBlockSubmitDialog.parseTime("abc"))
    }
}
