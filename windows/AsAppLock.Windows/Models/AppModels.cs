using System.ComponentModel;
using System.Runtime.CompilerServices;
using System.Windows.Media;

namespace AsAppLock.Windows.Models;

public enum NavPage
{
    Dashboard,
    MyApps,
    ProtectedApps,
    Security,
    Settings,
    ActivityHistory
}

public class ObservableObject : INotifyPropertyChanged
{
    public event PropertyChangedEventHandler? PropertyChanged;

    protected void OnPropertyChanged([CallerMemberName] string? propertyName = null)
        => PropertyChanged?.Invoke(this, new PropertyChangedEventArgs(propertyName));

    protected bool SetField<T>(ref T field, T value, [CallerMemberName] string? propertyName = null)
    {
        if (EqualityComparer<T>.Default.Equals(field, value)) return false;
        field = value;
        OnPropertyChanged(propertyName);
        return true;
    }
}

public sealed class WindowsAppInfo : ObservableObject
{
    private bool _isProtected;

    public required string Name { get; init; }
    public required string ExecutablePath { get; init; }
    public required string ProcessName { get; init; }
    public string Publisher { get; init; } = "Windows Application";
    public string Category { get; init; } = "Desktop App";
    public ImageSource? Icon { get; init; }
    public string Initials => string.IsNullOrWhiteSpace(Name)
        ? "A"
        : string.Concat(Name.Split(' ', StringSplitOptions.RemoveEmptyEntries).Take(2).Select(s => char.ToUpperInvariant(s[0])));

    public bool IsProtected
    {
        get => _isProtected;
        set => SetField(ref _isProtected, value);
    }
}

public sealed class ActivityEntry
{
    public required string Title { get; init; }
    public required string Detail { get; init; }
    public required string Timestamp { get; init; }
    public required string Badge { get; init; }
    public required string AccentHex { get; init; }
    public string IconGlyph { get; init; } = "\uE72E"; // Lock icon (Segoe MDL2 Assets)
}

public sealed class AppLockPreviewSettings : ObservableObject
{
    private bool _isProtectionEnabled = true;
    private bool _isWindowsHelloEnabled = true;
    private bool _isPasswordFallbackEnabled = true;
    private bool _lockOnScreenLock = true;
    private bool _launchAtStartup = false;
    private bool _minimizeToTray = true;
    private bool _intruderAlertEnabled = true;
    private bool _lockNewApps = false;
    private bool _isDarkMode = true;
    private string _autoLockTiming = "Immediately";
    private string _lockScreenTheme = "Cosmic Purple";
    private string _credentialStorage = "Windows DPAPI + Credential Manager";
    private int _pinLength = 4;
    private int _failedAttemptLimit = 3;

    public bool IsProtectionEnabled
    {
        get => _isProtectionEnabled;
        set => SetField(ref _isProtectionEnabled, value);
    }

    public bool IsWindowsHelloEnabled
    {
        get => _isWindowsHelloEnabled;
        set => SetField(ref _isWindowsHelloEnabled, value);
    }

    public bool IsPasswordFallbackEnabled
    {
        get => _isPasswordFallbackEnabled;
        set => SetField(ref _isPasswordFallbackEnabled, value);
    }

    public bool LockOnScreenLock
    {
        get => _lockOnScreenLock;
        set => SetField(ref _lockOnScreenLock, value);
    }

    public bool LaunchAtStartup
    {
        get => _launchAtStartup;
        set => SetField(ref _launchAtStartup, value);
    }

    public bool MinimizeToTray
    {
        get => _minimizeToTray;
        set => SetField(ref _minimizeToTray, value);
    }

    public bool IntruderAlertEnabled
    {
        get => _intruderAlertEnabled;
        set => SetField(ref _intruderAlertEnabled, value);
    }

    public bool LockNewApps
    {
        get => _lockNewApps;
        set => SetField(ref _lockNewApps, value);
    }

    public bool IsDarkMode
    {
        get => _isDarkMode;
        set => SetField(ref _isDarkMode, value);
    }

    public string AutoLockTiming
    {
        get => _autoLockTiming;
        set => SetField(ref _autoLockTiming, value);
    }

    public string LockScreenTheme
    {
        get => _lockScreenTheme;
        set => SetField(ref _lockScreenTheme, value);
    }

    public string CredentialStorage
    {
        get => _credentialStorage;
        set => SetField(ref _credentialStorage, value);
    }

    public int PinLength
    {
        get => _pinLength;
        set => SetField(ref _pinLength, value);
    }

    public int FailedAttemptLimit
    {
        get => _failedAttemptLimit;
        set => SetField(ref _failedAttemptLimit, value);
    }
}
