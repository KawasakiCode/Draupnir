package app.financetracker

import app.financetracker.security.AppLock
import app.financetracker.security.LockTimeout
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLockTest {
    private var now = 1_000_000L
    private val lock = AppLock { now }

    private fun away(millis: Long, timeout: LockTimeout = LockTimeout.IMMEDIATELY) {
        lock.onLeave()
        now += millis
        lock.onReturn(timeout)
    }

    @Test
    fun startsLocked() {
        assertTrue(lock.locked.value)
        lock.unlock()
        assertFalse(lock.locked.value)
    }

    @Test
    fun immediatelyLocksOnAnyReturn() {
        lock.unlock()
        away(0)
        assertTrue(lock.locked.value)
    }

    @Test
    fun staysUnlockedWithinTimeout() {
        lock.unlock()
        away(29_999, LockTimeout.SECONDS_30)
        assertFalse(lock.locked.value)
        away(30_000, LockTimeout.SECONDS_30)
        assertTrue(lock.locked.value)
    }

    @Test
    fun returnWithoutLeaveDoesNothing() {
        // First start of the activity, or a restart after rotation.
        lock.unlock()
        lock.onReturn(LockTimeout.IMMEDIATELY)
        assertFalse(lock.locked.value)
    }

    @Test
    fun filePickerReturnIsExcusedOnce() {
        lock.unlock()
        lock.expectReturn()
        away(60_000)
        assertFalse(lock.locked.value)
        away(60_000)
        assertTrue(lock.locked.value)
    }

    @Test
    fun filePickerExcuseRunsOut() {
        lock.unlock()
        lock.expectReturn()
        away(AppLock.EXCUSE_MILLIS + 1)
        assertTrue(lock.locked.value)
    }

    @Test
    fun leavingForThePinScreenDoesNotLock() {
        lock.unlock()
        lock.authenticationStarted()
        away(10_000)
        assertFalse(lock.locked.value)
        lock.authenticationEnded()
        away(10_000)
        assertTrue(lock.locked.value)
    }
}
