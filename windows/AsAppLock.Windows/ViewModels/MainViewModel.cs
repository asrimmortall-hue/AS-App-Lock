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
    private bool _hasSecurityQuestionConfigured;
    private string _securityQuestionText = string.Empty;
    private string _statusToast = string.Empty;

    /// <summary>
    /// Canonical single source of truth for protected apps, loaded synchronously from DPAPI
    /// state.dat so async scanning or screen navigation can NEVER wipe or revert lock states.
    /// </summary>
    private readonly Dictionary<string, PersistedProtectedApp> _protectedMap =
        new(StringComparer.OrdinalIgnoreCase);

    public PersistenceService Persistence { get; }
    public SessionManager Sessions { get; } = new();
    public PersistedState State { get; private set; }

    public ObservableCollection<WindowsAppInfo> AllApps { get; } = [];
    public ObservableCollection<WindowsAppInfo> FilteredApps { get; } = [];
    public ObservableCollection<WindowsAppInfo> ProtectedApps { get; } = [];
    public ObservableCollection<ActivityEntry> ActivityHistory { get; } = [];

    public AppLockPreviewSettings Settings { get; } = new();

    public string[] SecurityQuestionPresets { get; } =
    [
        "What was the name of your first pet?",
        "What city were you born in?",
        "What was the name of your first school?",
        "What is your favorite childhood movie or book?",
        "What was your first car or bike?",
        "What is your mother's maiden name?"
    ];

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
        NavPage.Security => "Manage credentials, Security Question, Windows Hello & auto-lock",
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

    public bool HasSecurityQuestionConfigured
    {
        get => _hasSecurityQuestionConfigured;
        set => SetField(ref _hasSecurityQuestionConfigured, value);
    }

    public string SecurityQuestionText
    {
        get => _securityQuestionText;
        set => SetField(ref _securityQuestionText, value);
    }

    public bool NeedsInitialSetup => !State.IsOnboardingComplete || !Persistence.HasPinConfigured();

    public int TotalAppsCount => AllApps.Count;
    public int ProtectedAppsCount => _protectedMap.Count;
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

        // Populate canonical protected map synchronously BEFORE any async scan or UI binding
        foreach (var saved in State.ProtectedApps)
        {
            var key = ForegroundAppMonitor.NormalizeProcessName(saved.ProcessName);
            if (!string.IsNullOrEmpty(key))
            {
                _protectedMap[key] = saved with { ProcessName = key };
            }
        }

        ApplyPersistedStateToSettings();
        RefreshCredentialFlags();

        var savedHistory = Persistence.LoadActivityHistory();
        foreach (var entry in savedHistory)
            ActivityHistory.Add(entry);
        OnPropertyChanged(nameof(ActivityCount));
        OnPropertyChanged(nameof(ProtectedAppsCount));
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
        SecurityQuestionText = State.SecurityQuestion;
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
        State.SecurityQuestion = SecurityQuestionText;

        // ALWAYS persist from canonical _protectedMap — NEVER from a partially loaded UI collection
        State.ProtectedApps = _protectedMap.Values
            .OrderBy(a => a.Name, StringComparer.OrdinalIgnoreCase)
            .ToList();

        Persistence.SaveState(State);
    }

    public void RefreshCredentialFlags()
    {
        HasPasswordConfigured = Persistence.HasPasswordConfigured();
        HasRecoveryCodeConfigured = Persistence.HasRecoveryCodeConfigured();
        HasSecurityQuestionConfigured = !string.IsNullOrWhiteSpace(State.SecurityQuestion) &&
                                        Persistence.HasSecurityAnswerConfigured();
        SecurityQuestionText = State.SecurityQuestion;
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
        var apps = await Task.Run(WindowsAppScanner.ScanInstalledApps);

        AllApps.Clear();
        foreach (var app in apps)
        {
            var key = ForegroundAppMonitor.NormalizeProcessName(app.ProcessName);
            app.IsProtected = _protectedMap.ContainsKey(key);
            AllApps.Add(app);
        }

        // Preserve any protected apps that might not be in the scanned 80-app list
        foreach (var saved in _protectedMap.Values)
        {
            var key = ForegroundAppMonitor.NormalizeProcessName(saved.ProcessName);
            if (AllApps.Any(a => ForegroundAppMonitor.NormalizeProcessName(a.ProcessName)
                .Equals(key, StringComparison.OrdinalIgnoreCase)))
            {
                continue;
            }

            AllApps.Add(new WindowsAppInfo
            {
                Name = saved.Name,
                ProcessName = key,
                ExecutablePath = saved.ExecutablePath,
                Publisher = saved.Publisher,
                Category = saved.Category,
                IsProtected = true
            });
        }

        SyncAllViews();
        IsLoadingApps = false;
    }

    /// <summary>
    /// Synchronizes every view's ObservableCollection and IsProtected flag
    /// strictly from the canonical _protectedMap so all tabs always reflect identical state.
    /// </summary>
    public void SyncAllViews()
    {
        ProtectedApps.Clear();
        foreach (var app in AllApps)
        {
            var key = ForegroundAppMonitor.NormalizeProcessName(app.ProcessName);
            var isLocked = _protectedMap.ContainsKey(key);
            if (app.IsProtected != isLocked)
                app.IsProtected = isLocked;
            if (isLocked)
                ProtectedApps.Add(app);
        }

        ApplyFilter();
        NotifyCounts();
    }

    public string CompleteOnboarding(
        string pin,
        string? optionalPassword,
        bool enableHello,
        string? securityQuestion = null,
        string? securityAnswer = null)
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

        if (!string.IsNullOrWhiteSpace(securityQuestion) && !string.IsNullOrWhiteSpace(securityAnswer))
        {
            SecurityQuestionText = securityQuestion.Trim();
            Persistence.SaveSecurityAnswer(securityAnswer);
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

    public bool IsProcessProtected(string processName)
    {
        var key = ForegroundAppMonitor.NormalizeProcessName(processName);
        return !string.IsNullOrEmpty(key) && _protectedMap.ContainsKey(key);
    }

    public WindowsAppInfo? FindAppByProcess(string processName)
    {
        var key = ForegroundAppMonitor.NormalizeProcessName(processName);
        return AllApps.FirstOrDefault(a =>
            ForegroundAppMonitor.NormalizeProcessName(a.ProcessName)
                .Equals(key, StringComparison.OrdinalIgnoreCase));
    }

    public void ToggleAppProtection(WindowsAppInfo app)
    {
        var key = ForegroundAppMonitor.NormalizeProcessName(app.ProcessName);
        var willProtect = !_protectedMap.ContainsKey(key);
        SetAppProtection(app, willProtect);
    }

    public void SetAppProtection(WindowsAppInfo app, bool protect)
    {
        var key = ForegroundAppMonitor.NormalizeProcessName(app.ProcessName);
        if (string.IsNullOrEmpty(key)) return;

        var currentlyProtected = _protectedMap.ContainsKey(key);
        if (currentlyProtected == protect)
        {
            // Still ensure UI flag matches canonical state
            if (app.IsProtected != protect) app.IsProtected = protect;
            return;
        }

        if (protect)
        {
            _protectedMap[key] = new PersistedProtectedApp(
                app.Name, key, app.ExecutablePath, app.Publisher, app.Category);
        }
        else
        {
            _protectedMap.Remove(key);
            Sessions.ClearSession(key);
        }

        SaveSettings();
        SyncAllViews();

        LogActivity(
            protect ? $"Protected {app.Name}" : $"Unlocked {app.Name}",
            protect
                ? $"Guarding {key}.exe permanently until explicitly unlocked"
                : $"Removed protection from {key}.exe",
            protect ? "LOCKED" : "UNLOCKED",
            protect ? "#7C3AED" : "#94A3B8",
            protect ? "\uE72E" : "\uE785");

        ShowToast(protect ? $"{app.Name} is now protected" : $"{app.Name} unlocked");
    }

    public void ProtectAllFiltered()
    {
        var count = 0;
        foreach (var app in FilteredApps.ToList())
        {
            var key = ForegroundAppMonitor.NormalizeProcessName(app.ProcessName);
            if (!_protectedMap.ContainsKey(key))
            {
                _protectedMap[key] = new PersistedProtectedApp(
                    app.Name, key, app.ExecutablePath, app.Publisher, app.Category);
                count++;
            }
        }
        if (count > 0)
        {
            SaveSettings();
            SyncAllViews();
            LogActivity("Batch Protected Apps", $"Locked {count} applications", "BATCH", "#7C3AED", "\uE72E");
            ShowToast($"Protected {count} app(s)");
        }
    }

    public void UnlockAllProtected()
    {
        var count = _protectedMap.Count;
        _protectedMap.Clear();
        Sessions.ClearAll();
        SaveSettings();
        SyncAllViews();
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
        return SaveNewPinInternal(newPin, "PIN Changed", out message);
    }

    public bool TryResetCredentials(string newPin, string? newPassword, string source, out string message)
    {
        if (!SaveNewPinInternal(newPin, $"Password/PIN Reset via {source}", out message))
            return false;

        if (!string.IsNullOrWhiteSpace(newPassword))
        {
            Persistence.SavePassword(newPassword);
            Settings.IsPasswordFallbackEnabled = true;
            HasPasswordConfigured = true;
            SaveSettings();
        }
        return true;
    }

    private bool SaveNewPinInternal(string newPin, string logTitle, out string message)
    {
        if (newPin.Length is not (4 or 6) || !newPin.All(char.IsDigit))
        {
            message = "New PIN must be 4 or 6 numeric digits.";
            return false;
        }
        Persistence.SavePin(newPin);
        Settings.PinLength = newPin.Length;
        ResetFailedAttempts();
        SaveSettings();
        LogActivity(logTitle, $"Updated to {newPin.Length}-digit salted PBKDF2 hash", "SECURITY", "#A78BFA", "\uE72E");
        message = $"Credentials updated securely ({newPin.Length}-digit PIN).";
        ShowToast(message);
        return true;
    }

    public bool SaveSecurityQuestion(string question, string answer, out string message)
    {
        if (string.IsNullOrWhiteSpace(question) || question.Trim().Length < 6)
        {
            message = "Please enter a valid security question.";
            return false;
        }
        if (string.IsNullOrWhiteSpace(answer) || PersistenceService.NormalizeSecurityAnswer(answer).Length < 2)
        {
            message = "Security answer must be at least 2 characters.";
            return false;
        }
        SecurityQuestionText = question.Trim();
        Persistence.SaveSecurityAnswer(answer);
        SaveSettings();
        RefreshCredentialFlags();
        LogActivity("Security Question Updated", "Hashed answer stored in Windows Credential Manager", "SECURITY", "#38BDF8", "\uE897");
        message = "Security question and answer saved securely.";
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
