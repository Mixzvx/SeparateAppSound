package com.separatesound.root

import com.separatesound.data.PrivilegeMode
import com.separatesound.data.PrivilegeStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class PrivilegeCheckerTest {
    @Test
    fun autoModePrefersRootAndFallsBackToShizukuStates() {
        assertEquals(
            PrivilegeStatus.ROOT_READY,
            PrivilegeChecker.resolveStatus(
                mode = PrivilegeMode.AUTO,
                rootAvailable = true,
                shizukuInstalled = true,
                shizukuAlive = true,
                shizukuPermGranted = true
            )
        )
        assertEquals(
            PrivilegeStatus.SHIZUKU_READY,
            PrivilegeChecker.resolveStatus(
                mode = PrivilegeMode.AUTO,
                rootAvailable = false,
                shizukuInstalled = true,
                shizukuAlive = true,
                shizukuPermGranted = true
            )
        )
        assertEquals(
            PrivilegeStatus.SHIZUKU_PERMISSION_REQUIRED,
            PrivilegeChecker.resolveStatus(
                mode = PrivilegeMode.AUTO,
                rootAvailable = false,
                shizukuInstalled = true,
                shizukuAlive = true,
                shizukuPermGranted = false
            )
        )
        assertEquals(
            PrivilegeStatus.SHIZUKU_NOT_RUNNING,
            PrivilegeChecker.resolveStatus(
                mode = PrivilegeMode.AUTO,
                rootAvailable = false,
                shizukuInstalled = true,
                shizukuAlive = false,
                shizukuPermGranted = false
            )
        )
        assertEquals(
            PrivilegeStatus.SHIZUKU_NOT_INSTALLED,
            PrivilegeChecker.resolveStatus(
                mode = PrivilegeMode.AUTO,
                rootAvailable = false,
                shizukuInstalled = false,
                shizukuAlive = false,
                shizukuPermGranted = false
            )
        )
    }

    @Test
    fun explicitModesIgnoreOtherBackend() {
        assertEquals(
            PrivilegeStatus.SHIZUKU_READY,
            PrivilegeChecker.resolveStatus(
                mode = PrivilegeMode.SHIZUKU,
                rootAvailable = true,
                shizukuInstalled = true,
                shizukuAlive = true,
                shizukuPermGranted = true
            )
        )
        assertEquals(
            PrivilegeStatus.UNAVAILABLE,
            PrivilegeChecker.resolveStatus(
                mode = PrivilegeMode.ROOT,
                rootAvailable = false,
                shizukuInstalled = true,
                shizukuAlive = true,
                shizukuPermGranted = true
            )
        )
    }
}
