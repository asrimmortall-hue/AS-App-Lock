using System.Collections.ObjectModel;
using AsAppLock.Windows.Models;
using AsAppLock.Windows.Security;
using AsAppLock.Windows.Services;

namespace AsAppLock.Windows.ViewModels;

public sealed class MainViewModel : ObservableObject
{
    private NavPage _currentPage = NavPage.Dashboard;
    private string _searchQuery = string.Empty;
    private string _activeFilter = "All";
    private bool _isLoadingApps = true;
    private bool _isMonitoringActive;
    private bool _isWindowsHelloAvailable;
    private string _windowsHelloStatus = "Checking Windows Hello…";
    private bool _hasPasswordConfigured;
    private bool _hasRecoveryCodeConfigured;
    private string _statusToast = string.Empty;

    public PersistenceService Persistence { get; }
    public SessionManager Sessions { get; } = new();
    public PersistedState State { get; private set; }

    public ObservableCollection<WindowsAppInfo> AllApps { get; } = [];
    public ObservableCollection<WindowsAppInfo> FilteredApps { get; } = [];
    public ObservableCollection<WindowsAppInfo> ProtectedApps { get; } = [];
    public ObservableCollection<ActivityEntry> ActivityHistory { get; } = [];

    public AppLockPreviewSettings Settings { get; } = new();

    public string[] AutoLockOptions { get; } =
        ["Immediately", "After 1 minute", "After 5 minutes", "After 30 minutes", "When Windows locks"];
    public string[] LockThemeOptions { get; } =
        ["Cosmic Purple", "Electric Blue", "Midnight Minimal", "Frosted Aurora"];
    public string[] FilterOptions { get; } =
        ["All", "Protected", "Unprotected", "Browser", "Developer", "Utilities"];

    public NavPage CurrentPage
    {
        get => _currentPage;
        set
        {
            if (SetField(ref _currentPage, value))
            {
                OnPropertyChanged(nameof(PageTitle));
                OnPropertyChanged(nameof(PageSubtitle));
            }
        }
    }

    public string PageTitle => CurrentPage switch
    {
        NavPage.Dashboard => "Dashboard",
        NavPage.MyApps => "My Apps",
        NavPage.ProtectedApps => "Protected Apps",
        NavPage.Security => "Security",
        NavPage.Settings => "Settings",
        NavPage.ActivityHistory => "Activity History",
        _ => "Dashboard"
    };

    public string PageSubtitle => CurrentPage switch
    {
        NavPage.Dashboard => "Windows 10 & 11 Protection Engine • DPAPI + Credential Manager",
        NavPage.MyApps => "Select installed desktop applications to lock",
        NavPage.ProtectedApps => "Applications guarded by PIN, Password & Windows Hello",
        NavPage.Security => "Manage credentials, Windows Hello & auto-lock timing",
        NavPage.Settings => "Appearance, startup registration, system tray & alerts",
        NavPage.ActivityHistory => "Encrypted persistent audit log stored locally via DPAPI",
        _ => string.Empty
    };

    public string SearchQuery
    {
        get => _searchQuery;
        set
        {
            if (SetField(ref _searchQuery, value))
                ApplyFilter();
        }
    }

    public string ActiveFilter
    {
        get => _activeFilter;
        set
        {
            if (SetField(ref _activeFilter, value))
                ApplyFilter();
        }
    }

    public bool IsLoadingApps
    {
        get => _isLoadingApps;
        set => SetField(ref _isLoadingApps, value);
    }

    public bool IsMonitoringActive
    {
        get => _isMonitoringActive;
        set => SetField(ref _isMonitoringActive, value);
    }

    public bool IsWindowsHelloAvailable
    {
        get => _isWindowsHelloAvailable;
        set => SetField(ref _isWindowsHelloAvailable, value);
    }

    public string WindowsHelloStatus
    {
        get => _windowsHelloStatus;
        set => SetField(ref _windowsHelloStatus, value);
    }

    public bool HasPasswordConfigured
    {
        get => _hasPasswordConfigured;
        set => SetField(ref _hasPasswordConfigured, value);
    }

    public bool HasRecoveryCodeConfigured
    {
        get => _hasRecoveryCodeConfigured;
        set => SetField(ref _hasRecoveryCodeConfigured, value);
    }

    public bool NeedsInitialSetup => !State.IsOnboardingComplete || !Persistence.HasPinConfigured();

    public int TotalAppsCount => AllApps.Count;
    public int ProtectedAppsCount => ProtectedApps.Count;
    public int ActivityCount => ActivityHistory.Count;

    public string StatusToast
    {
        get => _statusToast;
        set => SetField(ref _statusToast, value);
    }

    public MainViewModel(PersistenceService? persistence = null)
    {
        Persistence = persistence ?? new PersistenceService();
        State = Persistence.LoadState();
        ApplyPersistedStateToSettings();
        RefreshCredentialFlags();

        var savedHistory = Persistence.LoadActivityHistory();
        foreach (var entry in savedHistory)
            ActivityHistory.Add(entry);
        OnPropertyChanged(nameof(ActivityCount));
    }

    private void ApplyPersistedStateToSettings()
    {
        Settings.IsProtectionEnabled = State.IsProtectionEnabled;
        Settings.IsWindowsHelloEnabled = State.IsWindowsHelloEnabled;
        Settings.IsPasswordFallbackEnabled = State.IsPasswordFallbackEnabled;
        Settings.LockOnScreenLock = State.LockOnScreenLock;
        Settings.LaunchAtStartup = StartupManager.IsRegistered();
        Settings.MinimizeToTray = State.MinimizeToTray;
        Settings.IntruderAlertEnabled = State.IntruderAlertEnabled;
        Settings.LockNewApps = State.LockNewApps;
        Settings.IsDarkMode = State.IsDarkMode;
        Settings.AutoLockTiming = State.AutoLockTiming;
        Settings.LockScreenTheme = State.LockScreenTheme;
        Settings.PinLength = State.PinLength == 6 ? 6 : 4;
        Settings.FailedAttemptLimit = Math.Clamp(State.FailedAttemptLimit, 1, 10);
    }

    public void SaveSettings()
    {
        State.IsProtectionEnabled = Settings.IsProtectionEnabled;
        State.IsWindowsHelloEnabled = Settings.IsWindowsHelloEnabled;
        State.IsPasswordFallbackEnabled = Settings.IsPasswordFallbackEnabled;
        State.LockOnScreenLock = Settings.LockOnScreenLock;
        State.LaunchAtStartup = Settings.LaunchAtStartup;
        State.MinimizeToTray = Settings.MinimizeToTray;
        State.IntruderAlertEnabled = Settings.IntruderAlertEnabled;
        State.LockNewApps = Settings.LockNewApps;
        State.IsDarkMode = Settings.IsDarkMode;
        State.AutoLockTiming = Settings.AutoLockTiming;
        State.LockScreenTheme = Settings.LockScreenTheme;
        State.PinLength = Settings.PinLength == 6 ? 6 : 4;
        State.FailedAttemptLimit = Math.Clamp(Settings.FailedAttemptLimit, 1, 10);
        State.ProtectedApps = ProtectedApps
            .Select(a => new PersistedProtectedApp(a.Name, a.ProcessName, a.ExecutablePath, a.Publisher, a.Category))
            .ToList();

        Persistence.SaveState(State);
    }

    public void RefreshCredentialFlags()
    {
        HasPasswordConfigured = Persistence.HasPasswordConfigured();
        HasRecoveryCodeConfigured = Persistence.HasRecoveryCodeConfigured();
        OnPropertyChanged(nameof(NeedsInitialSetup));
    }

    public async Task InitializeAsync()
    {
        var (avail, msg) = await WindowsHelloHelper.CheckAvailabilityAsync();
        IsWindowsHelloAvailable = avail;
        WindowsHelloStatus = msg;
        await LoadInstalledAppsAsync();
    }

    public async Task LoadInstalledAppsAsync()
    {
        IsLoadingApps = true;
        var protectedKeys = new HashSet<string>(
            State.ProtectedApps.Select(p => p.ProcessName),
            StringComparer.OrdinalIgnoreCase);

        var apps = await Task.Run(WindowsAppScanner.ScanInstalledApps);

        AllApps.Clear();
        ProtectedApps.Clear();

        foreach (var app in apps)
        {
            if (protectedKeys.Contains(app.ProcessName))
            {
                app.IsProtected = true;
                ProtectedApps.Add(app);
            }
            AllApps.Add(app);
        }

        // Preserve any previously protected apps that might not appear in the 80-app registry slice
        foreach (var saved in State.ProtectedApps)
        {
            if (AllApps.Any(a => a.ProcessName.Equals(saved.ProcessName, StringComparison.OrdinalIgnoreCase)))
                continue;

            var extra = new WindowsAppInfo
            {
                Name = saved.Name,
                ProcessName = saved.ProcessName,
                ExecutablePath = saved.ExecutablePath,
                Publisher = saved.Publisher,
                Category = saved.Category,
                IsProtected = true
            };
            AllApps.Add(extra);
            ProtectedApps.Add(extra);
        }

        ApplyFilter();
        NotifyCounts();
        IsLoadingApps = false;
    }

    public string CompleteOnboarding(string pin, string? optionalPassword, bool enableHello)
    {
        Persistence.SavePin(pin);
        Settings.PinLength = pin.Length;
        Settings.IsWindowsHelloEnabled = enableHello;

        if (!string.IsNullOrWhiteSpace(optionalPassword))
        {
            Persistence.SavePassword(optionalPassword);
            Settings.IsPasswordFallbackEnabled = true;
        }
        else
        {
            Settings.IsPasswordFallbackEnabled = false;
        }

        var recoveryCode = Persistence.GenerateAndSaveRecoveryCode();
        State.IsOnboardingComplete = true;
        State.FailedAttempts = 0;
        State.LockoutUntilUnixMs = 0;
        SaveSettings();
        RefreshCredentialFlags();
        Sessions.MarkSelfAppUnlocked(true);

        LogActivity("Initial Setup Completed",
            $"Configured {pin.Length}-digit PIN hashed with PBKDF2-SHA256 in Windows Credential Manager",
            "SECURITY", "#10B981", "\uE73E");

        return recoveryCode;
    }

    public bool IsProcessProtected(string processName) =>
        ProtectedApps.Any(a => a.ProcessName.Equals(processName, StringComparison.OrdinalIgnoreCase));

    public WindowsAppInfo? FindAppByProcess(string processName) =>
        AllApps.FirstOrDefault(a => a.ProcessName.Equals(processName, StringComparison.OrdinalIgnoreCase));

    public void ToggleAppProtection(WindowsAppInfo app)
    {
        app.IsProtected = !app.IsProtected;
        SyncProtectedList(app);
        SaveSettings();

        if (!app.IsProtected)
            Sessions.ClearSession(app.ProcessName);

        LogActivity(
            app.IsProtected ? $"Protected {app.Name}" : $"Unlocked {app.Name}",
            app.IsProtected
                ? $"Guarding {app.ProcessName}.exe via foreground monitor"
                : $"Removed protection from {app.ProcessName}.exe",
            app.IsProtected ? "LOCKED" : "UNLOCKED",
            app.IsProtected ? "#7C3AED" : "#94A3B8",
            app.IsProtected ? "\uE72E" : "\uE785");

        ShowToast(app.IsProtected ? $"{app.Name} is now protected" : $"{app.Name} unlocked");
    }

    public void SetAppProtection(WindowsAppInfo app, bool protect)
    {
        if (app.IsProtected == protect) return;
        ToggleAppProtection(app);
    }

    public void ProtectAllFiltered()
    {
        var count = 0;
        foreach (var app in FilteredApps.ToList())
        {
            if (!app.IsProtected)
            {
                app.IsProtected = true;
                SyncProtectedList(app);
                count++;
            }
        }
        if (count > 0)
        {
            SaveSettings();
            ApplyFilter();
            LogActivity("Batch Protected Apps", $"Locked {count} applications", "BATCH", "#7C3AED", "\uE72E");
            ShowToast($"Protected {count} app(s)");
        }
    }

    public void UnlockAllProtected()
    {
        var count = ProtectedApps.Count;
        foreach (var app in AllApps)
            app.IsProtected = false;
        ProtectedApps.Clear();
        Sessions.ClearAll();
        SaveSettings();
        ApplyFilter();
        NotifyCounts();
        if (count > 0)
        {
            LogActivity("Unlocked All Apps", $"Cleared protection from {count} app(s)", "BATCH", "#F59E0B", "\uE785");
            ShowToast($"Unlocked {count} app(s)");
        }
    }

    public bool TryChangePin(string currentPin, string newPin, out string message)
    {
        if (!Persistence.VerifyPin(currentPin))
        {
            message = "Current PIN is incorrect.";
            return false;
        }
        if (newPin.Length is not (4 or 6) || !newPin.All(char.IsDigit))
        {
            message = "New PIN must be 4 or 6 numeric digits.";
            return false;
        }
        Persistence.SavePin(newPin);
        Settings.PinLength = newPin.Length;
        State.FailedAttempts = 0;
        State.LockoutUntilUnixMs = 0;
        SaveSettings();
        LogActivity("PIN Changed", $"Updated to {newPin.Length}-digit salted PBKDF2 hash", "SECURITY", "#A78BFA", "\uE72E");
        message = $"PIN updated securely ({newPin.Length} digits).";
        ShowToast(message);
        return true;
    }

    public bool TryResetPinWithRecovery(string recoveryCode, string newPin, out string message)
    {
        if (!Persistence.VerifyRecoveryCode(recoveryCode))
        {
            message = "Invalid recovery key.";
            return false;
        }
        if (newPin.Length is not (4 or 6) || !newPin.All(char.IsDigit))
        {
            message = "New PIN must be 4 or 6 numeric digits.";
            return false;
        }
        Persistence.SavePin(newPin);
        Settings.PinLength = newPin.Length;
        ResetFailedAttempts();
        SaveSettings();
        LogActivity("PIN Reset via Recovery Key", "Credentials reset securely", "SECURITY", "#F59E0B", "\uE8D7");
        message = "PIN reset successfully.";
        ShowToast(message);
        return true;
    }

    public void SaveMasterPassword(string password)
    {
        Persistence.SavePassword(password);
        Settings.IsPasswordFallbackEnabled = true;
        HasPasswordConfigured = true;
        SaveSettings();
        LogActivity("Master Password Updated", "Stored salted PBKDF2 hash in Credential Manager", "SECURITY", "#38BDF8", "\uE72E");
        ShowToast("Master password saved securely");
    }

    public string RegenerateRecoveryCode()
    {
        var code = Persistence.GenerateAndSaveRecoveryCode();
        HasRecoveryCodeConfigured = true;
        LogActivity("Recovery Key Regenerated", "Previous recovery key invalidated", "SECURITY", "#F59E0B", "\uE8D7");
        return code;
    }

    public int GetLockoutSecondsRemaining()
    {
        var now = DateTimeOffset.UtcNow.ToUnixTimeMilliseconds();
        var rem = State.LockoutUntilUnixMs - now;
        return rem > 0 ? (int)((rem + 999) / 1000) : 0;
    }

    public int RecordFailedAttempt(string appName, string reason)
    {
        State.FailedAttempts++;
        if (State.FailedAttempts >= 5)
        {
            var penaltySec = State.FailedAttempts >= 10 ? 120 : State.FailedAttempts >= 8 ? 60 : 30;
            State.LockoutUntilUnixMs = DateTimeOffset.UtcNow.AddSeconds(penaltySec).ToUnixTimeMilliseconds();
        }
        Persistence.SaveState(State);

        LogActivity($"Failed Unlock: {appName}", $"{reason} (Attempt {State.FailedAttempts})", "ALERT", "#F43F5E", "\uE7BA");
        return State.FailedAttempts;
    }

    public void ResetFailedAttempts()
    {
        State.FailedAttempts = 0;
        State.LockoutUntilUnixMs = 0;
        Persistence.SaveState(State);
    }

    private void SyncProtectedList(WindowsAppInfo app)
    {
        if (app.IsProtected && !ProtectedApps.Contains(app))
            ProtectedApps.Insert(0, app);
        else if (!app.IsProtected)
            ProtectedApps.Remove(app);

        NotifyCounts();
        if (ActiveFilter is "Protected" or "Unprotected")
            ApplyFilter();
    }

    public void ApplyFilter()
    {
        var query = SearchQuery.Trim();
        var filtered = AllApps.Where(app =>
        {
            var matchesQuery = string.IsNullOrEmpty(query) ||
                app.Name.Contains(query, StringComparison.OrdinalIgnoreCase) ||
                app.Publisher.Contains(query, StringComparison.OrdinalIgnoreCase) ||
                app.ProcessName.Contains(query, StringComparison.OrdinalIgnoreCase);

            var matchesFilter = ActiveFilter switch
            {
                "Protected" => app.IsProtected,
                "Unprotected" => !app.IsProtected,
                "Browser" or "Developer" or "Utilities" => app.Category.Equals(ActiveFilter, StringComparison.OrdinalIgnoreCase),
                _ => true
            };

            return matchesQuery && matchesFilter;
        }).OrderByDescending(a => a.IsProtected).ThenBy(a => a.Name);

        FilteredApps.Clear();
        foreach (var item in filtered)
            FilteredApps.Add(item);
    }

    public void ClearActivityHistory()
    {
        ActivityHistory.Clear();
        Persistence.SaveActivityHistory(ActivityHistory);
        OnPropertyChanged(nameof(ActivityCount));
        ShowToast("Activity history cleared");
    }

    public void LogActivity(string title, string detail, string badge, string accentHex, string iconGlyph = "\uE72E")
    {
        ActivityHistory.Insert(0, new ActivityEntry
        {
            Title = title,
            Detail = detail,
            Timestamp = DateTime.Now.ToString("MMM dd, hh:mm tt"),
            Badge = badge,
            AccentHex = accentHex,
            IconGlyph = iconGlyph
        });
        while (ActivityHistory.Count > 500)
            ActivityHistory.RemoveAt(ActivityHistory.Count - 1);

        Persistence.SaveActivityHistory(ActivityHistory);
        OnPropertyChanged(nameof(ActivityCount));
    }

    public void ShowToast(string message) => StatusToast = message;

    private void NotifyCounts()
    {
        OnPropertyChanged(nameof(TotalAppsCount));
        OnPropertyChanged(nameof(ProtectedAppsCount));
    }
}
