using System.IO;
using System.Text.Json;
using AsAppLock.Windows.Models;
using AsAppLock.Windows.Security;

namespace AsAppLock.Windows.Services;

public sealed record PersistedProtectedApp(string Name, string ProcessName, string ExecutablePath, string Publisher, string Category);

public sealed class PersistedState
{
    public bool IsOnboardingComplete { get; set; }
    public bool IsProtectionEnabled { get; set; } = true;
    public bool IsWindowsHelloEnabled { get; set; } = true;
    public bool IsPasswordFallbackEnabled { get; set; } = true;
    public bool LockOnScreenLock { get; set; } = true;
    public bool LaunchAtStartup { get; set; }
    public bool MinimizeToTray { get; set; } = true;
    public bool IntruderAlertEnabled { get; set; } = true;
    public bool LockNewApps { get; set; }
    public bool IsDarkMode { get; set; } = true;
    public string AutoLockTiming { get; set; } = "Immediately";
    public string LockScreenTheme { get; set; } = "Cosmic Purple";
    public int PinLength { get; set; } = 4;
    public int FailedAttemptLimit { get; set; } = 3;
    public int FailedAttempts { get; set; }
    public long LockoutUntilUnixMs { get; set; }
    public string SecurityQuestion { get; set; } = string.Empty;
    public List<PersistedProtectedApp> ProtectedApps { get; set; } = [];
}

/// <summary>
/// Manages persistent encrypted state using:
/// - Windows DPAPI (CurrentUser) for state.dat and activity.dat under %LOCALAPPDATA%\ASAppLock
/// - Windows Credential Manager for salted PBKDF2 hashes (PIN, Master Password, Recovery Key)
/// </summary>
public sealed class PersistenceService
{
    private const string CredPin = "ASAppLock:PIN_HASH";
    private const string CredPassword = "ASAppLock:PASSWORD_HASH";
    private const string CredRecovery = "ASAppLock:RECOVERY_HASH";
    private const string CredSecurityAnswer = "ASAppLock:SECURITY_ANSWER_HASH";
    private const int MaxActivityEntries = 500;

    private static readonly JsonSerializerOptions JsonOpts = new() { WriteIndented = false };

    public string DataDirectory { get; }
    private string StatePath => Path.Combine(DataDirectory, "state.dat");
    private string ActivityPath => Path.Combine(DataDirectory, "activity.dat");

    public PersistenceService(string? customDirectory = null)
    {
        DataDirectory = customDirectory ?? Path.Combine(
            Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),
            "ASAppLock");
        Directory.CreateDirectory(DataDirectory);
    }

    public PersistedState LoadState()
    {
        var json = DpapiSecureStore.ReadProtectedFile(StatePath);
        if (string.IsNullOrWhiteSpace(json))
            return new PersistedState();

        try
        {
            return JsonSerializer.Deserialize<PersistedState>(json, JsonOpts) ?? new PersistedState();
        }
        catch
        {
            return new PersistedState();
        }
    }

    public void SaveState(PersistedState state)
    {
        var json = JsonSerializer.Serialize(state, JsonOpts);
        DpapiSecureStore.WriteProtectedFile(StatePath, json);
    }

    public List<ActivityEntry> LoadActivityHistory()
    {
        var json = DpapiSecureStore.ReadProtectedFile(ActivityPath);
        if (string.IsNullOrWhiteSpace(json))
            return [];

        try
        {
            return JsonSerializer.Deserialize<List<ActivityEntry>>(json, JsonOpts) ?? [];
        }
        catch
        {
            return [];
        }
    }

    public void SaveActivityHistory(IEnumerable<ActivityEntry> entries)
    {
        var trimmed = entries.Take(MaxActivityEntries).ToList();
        var json = JsonSerializer.Serialize(trimmed, JsonOpts);
        DpapiSecureStore.WriteProtectedFile(ActivityPath, json);
    }

    // ─── Credential Manager helpers (salted PBKDF2 hashes only) ───

    public bool HasPinConfigured() => !string.IsNullOrEmpty(DpapiSecureStore.ReadCredential(CredPin));
    public bool HasPasswordConfigured() => !string.IsNullOrEmpty(DpapiSecureStore.ReadCredential(CredPassword));
    public bool HasRecoveryCodeConfigured() => !string.IsNullOrEmpty(DpapiSecureStore.ReadCredential(CredRecovery));
    public bool HasSecurityAnswerConfigured() => !string.IsNullOrEmpty(DpapiSecureStore.ReadCredential(CredSecurityAnswer));

    public void SaveSecurityAnswer(string answer)
    {
        var normalized = NormalizeSecurityAnswer(answer);
        var hashed = PinCrypto.HashSecret(normalized);
        SaveHashedCredential(CredSecurityAnswer, hashed);
    }

    public bool VerifySecurityAnswer(string answer)
    {
        var normalized = NormalizeSecurityAnswer(answer);
        if (string.IsNullOrEmpty(normalized)) return false;
        return VerifyHashedCredential(CredSecurityAnswer, normalized);
    }

    public static string NormalizeSecurityAnswer(string input)
    {
        var parts = input.Trim().ToLowerInvariant().Split((char[]?)null, StringSplitOptions.RemoveEmptyEntries);
        return string.Join(" ", parts);
    }

    public void SavePin(string pin)
    {
        var hashed = PinCrypto.HashSecret(pin);
        SaveHashedCredential(CredPin, hashed);
    }

    public bool VerifyPin(string pin) => VerifyHashedCredential(CredPin, pin);

    public void SavePassword(string password)
    {
        var hashed = PinCrypto.HashSecret(password);
        SaveHashedCredential(CredPassword, hashed);
    }

    public bool VerifyPassword(string password) => VerifyHashedCredential(CredPassword, password);

    public void ClearPassword() => DpapiSecureStore.DeleteCredential(CredPassword);

    public string GenerateAndSaveRecoveryCode()
    {
        var code = PinCrypto.GenerateRecoveryCode();
        var normalized = PinCrypto.NormalizeRecoveryCode(code);
        var hashed = PinCrypto.HashSecret(normalized);
        SaveHashedCredential(CredRecovery, hashed);
        return code;
    }

    public bool VerifyRecoveryCode(string input)
    {
        var normalized = PinCrypto.NormalizeRecoveryCode(input);
        if (normalized.Length < 6) return false;
        return VerifyHashedCredential(CredRecovery, normalized);
    }

    private static void SaveHashedCredential(string target, PinCrypto.HashedSecret hashed)
    {
        var payload = $"{hashed.SaltBase64}:{hashed.HashBase64}";
        DpapiSecureStore.SaveCredential(target, payload);
    }

    private static bool VerifyHashedCredential(string target, string raw)
    {
        var payload = DpapiSecureStore.ReadCredential(target);
        if (string.IsNullOrEmpty(payload)) return false;
        var parts = payload.Split(':');
        if (parts.Length != 2) return false;
        return PinCrypto.VerifySecret(raw, parts[1], parts[0]);
    }
}
