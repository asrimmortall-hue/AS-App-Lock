using System.IO;
using System.Text;
using AsAppLock.Windows.Models;
using AsAppLock.Windows.Security;
using AsAppLock.Windows.Services;
using Xunit;

namespace AsAppLock.Windows.Tests;

public class PinCryptoTests
{
    [Fact]
    public void HashAndVerify_ValidFourAndSixDigitPins_Succeed()
    {
        var h4 = PinCrypto.HashSecret("4829");
        Assert.NotEqual("4829", h4.HashBase64);
        Assert.True(PinCrypto.VerifySecret("4829", h4.HashBase64, h4.SaltBase64));
        Assert.False(PinCrypto.VerifySecret("4820", h4.HashBase64, h4.SaltBase64));

        var h6 = PinCrypto.HashSecret("918273");
        Assert.True(PinCrypto.VerifySecret("918273", h6.HashBase64, h6.SaltBase64));
        Assert.False(PinCrypto.VerifySecret("918274", h6.HashBase64, h6.SaltBase64));
    }

    [Fact]
    public void HashSecret_UsesUniqueSaltPerCall()
    {
        var a = PinCrypto.HashSecret("1234");
        var b = PinCrypto.HashSecret("1234");
        Assert.NotEqual(a.SaltBase64, b.SaltBase64);
        Assert.NotEqual(a.HashBase64, b.HashBase64);
    }

    [Fact]
    public void RecoveryCode_FormatAndNormalization_Work()
    {
        var code = PinCrypto.GenerateRecoveryCode();
        Assert.Equal(9, code.Length);
        Assert.Equal('-', code[4]);

        var norm = PinCrypto.NormalizeRecoveryCode($"  {code.ToLowerInvariant()} ");
        Assert.Equal(8, norm.Length);
        var hashed = PinCrypto.HashSecret(norm);
        Assert.True(PinCrypto.VerifySecret(PinCrypto.NormalizeRecoveryCode(code), hashed.HashBase64, hashed.SaltBase64));
    }

    [Fact]
    public void DpapiProtectAndUnprotect_RoundTripsBytesAndFiles()
    {
        var secret = Encoding.UTF8.GetBytes("AS-App-Lock-DPAPI-Secret-Payload");
        var encrypted = DpapiSecureStore.ProtectBytes(secret);
        Assert.NotEqual(secret, encrypted);

        var decrypted = DpapiSecureStore.UnprotectBytes(encrypted);
        Assert.Equal(secret, decrypted);

        var tmpDir = Path.Combine(Path.GetTempPath(), $"asapplock_test_{Guid.NewGuid():N}");
        try
        {
            var svc = new PersistenceService(tmpDir);
            var state = new PersistedState
            {
                IsOnboardingComplete = true,
                IsProtectionEnabled = true,
                AutoLockTiming = "After 5 minutes",
                ProtectedApps = [new PersistedProtectedApp("Notepad", "notepad", @"C:\Windows\notepad.exe", "Microsoft", "Utilities")]
            };
            svc.SaveState(state);

            var loaded = svc.LoadState();
            Assert.True(loaded.IsOnboardingComplete);
            Assert.Equal("After 5 minutes", loaded.AutoLockTiming);
            Assert.Single(loaded.ProtectedApps);
            Assert.Equal("notepad", loaded.ProtectedApps[0].ProcessName);

            svc.SaveActivityHistory([
                new ActivityEntry
                {
                    Title = "Test Event",
                    Detail = "Verified DPAPI activity log",
                    Timestamp = "10:00 PM",
                    Badge = "TEST",
                    AccentHex = "#10B981"
                }
            ]);
            var history = svc.LoadActivityHistory();
            Assert.Single(history);
            Assert.Equal("Test Event", history[0].Title);
        }
        finally
        {
            if (Directory.Exists(tmpDir))
                Directory.Delete(tmpDir, recursive: true);
        }
    }
}

public class SessionManagerTests
{
    [Fact]
    public void ImmediateMode_RelocksAfterSwitchingApps()
    {
        var now = DateTimeOffset.UtcNow;
        var mgr = new SessionManager(() => now);

        Assert.True(mgr.OnForegroundProcessChanged("notepad", true, "Immediately", "AsAppLock.Windows"));
        mgr.MarkAppUnlocked("notepad");

        // Staying in notepad stays unlocked
        Assert.False(mgr.OnForegroundProcessChanged("notepad", true, "Immediately", "AsAppLock.Windows"));

        // Switching to chrome and back triggers relock
        Assert.False(mgr.OnForegroundProcessChanged("chrome", false, "Immediately", "AsAppLock.Windows"));
        Assert.True(mgr.OnForegroundProcessChanged("notepad", true, "Immediately", "AsAppLock.Windows"));
    }

    [Fact]
    public void GracePeriodMode_HonorsTimeout()
    {
        var now = DateTimeOffset.UtcNow;
        var mgr = new SessionManager(() => now);

        Assert.True(mgr.OnForegroundProcessChanged("Discord", true, "After 1 minute", "AsAppLock.Windows"));
        mgr.MarkAppUnlocked("Discord");

        mgr.OnForegroundProcessChanged("chrome", false, "After 1 minute", "AsAppLock.Windows");
        now = now.AddSeconds(30);
        Assert.False(mgr.OnForegroundProcessChanged("Discord", true, "After 1 minute", "AsAppLock.Windows"));

        mgr.OnForegroundProcessChanged("chrome", false, "After 1 minute", "AsAppLock.Windows");
        now = now.AddSeconds(61);
        Assert.True(mgr.OnForegroundProcessChanged("Discord", true, "After 1 minute", "AsAppLock.Windows"));
    }

    [Fact]
    public void WindowsSessionLock_ClearsAllSessions()
    {
        var mgr = new SessionManager();
        mgr.MarkAppUnlocked("notepad");
        mgr.MarkSelfAppUnlocked(true);

        Assert.False(mgr.OnForegroundProcessChanged("notepad", true, "When Windows locks", "AsAppLock.Windows"));

        mgr.OnWindowsSessionLocked();
        Assert.False(mgr.IsSelfAppUnlocked);
        Assert.True(mgr.OnForegroundProcessChanged("notepad", true, "When Windows locks", "AsAppLock.Windows"));
    }

    [Fact]
    public void SecurityQuestionNormalization_MatchesCaseInsensitively()
    {
        Assert.Equal("fluffy dog", PersistenceService.NormalizeSecurityAnswer("  Fluffy   DOG  "));
        var h = PinCrypto.HashSecret(PersistenceService.NormalizeSecurityAnswer("Fluffy Dog"));
        Assert.True(PinCrypto.VerifySecret(PersistenceService.NormalizeSecurityAnswer("fluffy   dog"), h.HashBase64, h.SaltBase64));
        Assert.False(PinCrypto.VerifySecret(PersistenceService.NormalizeSecurityAnswer("other pet"), h.HashBase64, h.SaltBase64));
    }

    [Fact]
    public void ProtectedAppsPersistAcrossSaveBeforeScanAndReload()
    {
        var tmpDir = Path.Combine(Path.GetTempPath(), $"asapplock_persist_{Guid.NewGuid():N}");
        try
        {
            var p1 = new PersistenceService(tmpDir);
            p1.SaveState(new PersistedState
            {
                IsOnboardingComplete = true,
                ProtectedApps = [new PersistedProtectedApp("Notepad", "notepad", @"C:\Windows\notepad.exe", "Microsoft", "Utilities")]
            });

            // Simulate reopening the app and toggling a setting BEFORE LoadInstalledAppsAsync finishes
            var p2 = new PersistenceService(tmpDir);
            var vm = new AsAppLock.Windows.ViewModels.MainViewModel(p2);
            Assert.True(vm.IsProcessProtected("notepad"));
            Assert.True(vm.IsProcessProtected("NOTEPAD.EXE"));
            vm.Settings.IsDarkMode = false;
            vm.SaveSettings();

            // Simulate closing & reopening again — notepad MUST still be locked
            var vmReloaded = new AsAppLock.Windows.ViewModels.MainViewModel(new PersistenceService(tmpDir));
            Assert.True(vmReloaded.IsProcessProtected("notepad"));
            Assert.Equal(1, vmReloaded.ProtectedAppsCount);
        }
        finally
        {
            if (Directory.Exists(tmpDir))
                Directory.Delete(tmpDir, recursive: true);
        }
    }
}
