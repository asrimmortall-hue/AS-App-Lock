package com.asapplock.core.security

import com.asapplock.data.model.AutoLockMode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLockSessionManagerTest {

    private val ownPkg = "com.asapplock"
    private val ignored = setOf("com.android.systemui", "android", "com.android.launcher")

    @Test
    fun immediateMode_locksOnFirstOpen_staysUnlockedWhileForeground_relocksAfterLeaving() {
        var now = 1_000L
        val mgr = AppLockSessionManager(clock = { now })

        // First open of locked app triggers lock
        assertTrue(mgr.onForegroundPackageChanged("com.whatsapp", true, AutoLockMode.IMMEDIATE, ownPkg, ignored))
        mgr.markAppUnlocked("com.whatsapp")

        // Transient SystemUI overlay must not relock
        assertFalse(mgr.onForegroundPackageChanged("com.android.systemui", false, AutoLockMode.IMMEDIATE, ownPkg, ignored))

        // Returning to WhatsApp stays unlocked
        assertFalse(mgr.onForegroundPackageChanged("com.whatsapp", true, AutoLockMode.IMMEDIATE, ownPkg, ignored))

        // Switching to another app and coming back triggers relock
        assertFalse(mgr.onForegroundPackageChanged("com.android.chrome", false, AutoLockMode.IMMEDIATE, ownPkg, ignored))
        assertTrue(mgr.onForegroundPackageChanged("com.whatsapp", true, AutoLockMode.IMMEDIATE, ownPkg, ignored))
    }

    @Test
    fun gracePeriodMode_staysUnlockedWithinTimeout_relocksAfterTimeout() {
        var now = 10_000L
        val mgr = AppLockSessionManager(clock = { now })

        assertTrue(mgr.onForegroundPackageChanged("com.gallery", true, AutoLockMode.AFTER_1_MIN, ownPkg, ignored))
        mgr.markAppUnlocked("com.gallery")

        // Leave gallery at t = 10s
        mgr.onForegroundPackageChanged("com.android.chrome", false, AutoLockMode.AFTER_1_MIN, ownPkg, ignored)

        // Return 30s later -> still unlocked
        now += 30_000L
        assertFalse(mgr.onForegroundPackageChanged("com.gallery", true, AutoLockMode.AFTER_1_MIN, ownPkg, ignored))

        // Leave again at t = 40s, return 61s later -> relocked
        mgr.onForegroundPackageChanged("com.android.chrome", false, AutoLockMode.AFTER_1_MIN, ownPkg, ignored)
        now += 61_000L
        assertTrue(mgr.onForegroundPackageChanged("com.gallery", true, AutoLockMode.AFTER_1_MIN, ownPkg, ignored))
    }

    @Test
    fun onScreenOff_clearsAllSessionsEvenInScreenOffMode() {
        val mgr = AppLockSessionManager()
        mgr.markAppUnlocked("com.whatsapp")
        mgr.markSelfAppUnlocked(true)
        assertFalse(mgr.onForegroundPackageChanged("com.whatsapp", true, AutoLockMode.ON_SCREEN_OFF, ownPkg, ignored))

        mgr.onScreenOff()
        assertFalse(mgr.isSelfAppUnlocked)
        assertTrue(mgr.onForegroundPackageChanged("com.whatsapp", true, AutoLockMode.ON_SCREEN_OFF, ownPkg, ignored))
    }

    @Test
    fun duplicateGuard_preventsRepeatedLockLaunchesWithinCooldown() {
        var now = 5_000L
        val mgr = AppLockSessionManager(clock = { now })

        assertTrue(mgr.onForegroundPackageChanged("com.bank", true, AutoLockMode.IMMEDIATE, ownPkg, ignored))
        mgr.markLockScreenShowing("com.bank")

        now += 300L
        assertFalse(mgr.onForegroundPackageChanged("com.bank", true, AutoLockMode.IMMEDIATE, ownPkg, ignored))

        now += 2_000L
        assertTrue(mgr.onForegroundPackageChanged("com.bank", true, AutoLockMode.IMMEDIATE, ownPkg, ignored))
    }
}
