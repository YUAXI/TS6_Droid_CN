package dev.tsdroid.bridge

import dev.tslib.Event
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChannelJoinTest {
    @Test fun onlyChannelAndFamilyCapacityErrorsAreFull() {
        fun command(code: Number) = Event("command_error", mapOf("error_id" to code))
        assertTrue(command(0x0309).isChannelFull())
        assertTrue(command(0x030aL).isChannelFull())
        assertFalse(command(0x030d).isChannelFull())
        assertFalse(command(0x0a08).isChannelFull())
        assertFalse(Event("channel_password_required", emptyMap()).isChannelFull())
    }
}
