using System.ComponentModel;
using System.Windows;
using System.Windows.Input;
using System.Windows.Interop;
using System.Windows.Media;
using System.Windows.Threading;
using AsAppLock.Windows.Security;
using AsAppLock.Windows.Services;

namespace AsAppLock.Windows.Views;

public sealed class LockWindowRequest
{
    public required string AppName { get; init; }
    public required string ProcessName { get; init; }
    public ImageSource? AppIcon { get; init; }
    public required int PinLength { get; init; }
    public required string ThemeName { get; init; }
    public required bool AllowWindowsHello { get; init; }
    public required bool AllowPasswordFallback { get; init; }
    public required bool HasRecoveryKey { get; init; }
    public required string SecurityQuestion { get; init; }
    public required bool HasSecurityQuestion { get; init; }
    public required Func<string, bool> VerifyPin { get; init; }
    public required Func<string, bool> VerifyPassword { get; init; }
    public required Func<string, bool> VerifyRecoveryCode { get; init; }
    public required Func<string, bool> VerifySecurityAnswer { get; init; }
    public required Func<string, string?, string, (bool Ok, string Message)> ResetCredentials { get; init; }
    public required Func<int> GetLockoutSecondsRemaining { get; init; }
    public required Action<string, string> OnFailedAttempt { get; init; }
    public required Action<string> OnUnlocked { get; init; }
    public bool BlockProcessInBackground { get; init; } = true;
    public bool PreferPasswordMode { get; init; } = false;
}

public partial class LockWindow : Window
{
    private readonly LockWindowRequest _request;
    private readonly DispatcherTimer _lockoutTimer;
    private readonly DispatcherTimer _enforcementWatchdog;
    private string _pinInput = string.Empty;
    private string _verifiedRecoverySource = string.Empty;
    private bool _unlocked;
    private bool _allowClose;
    private IntPtr _selfHwnd;

    public bool WasUnlocked => _unlocked;
    public bool UsedRecoveryFlow { get; private set; }
    public List<IntPtr> BlockedWindowHandles { get; } = [];

    public LockWindow(LockWindowRequest request)
    {
        InitializeComponent();
        _request = request;

        // Span full virtual screen so the protected app is completely covered & unclickable
        Left = SystemParameters.VirtualScreenLeft;
        Top = SystemParameters.VirtualScreenTop;
        Width = SystemParameters.VirtualScreenWidth;
        Height = SystemParameters.VirtualScreenHeight;

        AppTitleText.Text = request.AppName;
        if (request.AppIcon != null)
        {
            AppIconImage.Source = request.AppIcon;
            AppIconImage.Visibility = Visibility.Visible;
            DefaultLockIcon.Visibility = Visibility.Collapsed;
        }

        ApplyTheme(request.ThemeName);
        WindowsHelloBtn.Visibility = request.AllowWindowsHello ? Visibility.Visible : Visibility.Collapsed;
        HelloKeyBtn.IsEnabled = request.AllowWindowsHello;
        HelloKeyBtn.Opacity = request.AllowWindowsHello ? 1.0 : 0.35;
        PasswordModeBtn.Visibility = request.AllowPasswordFallback ? Visibility.Visible : Visibility.Collapsed;
        ModeSwitcher.Visibility = request.AllowPasswordFallback ? Visibility.Visible : Visibility.Collapsed;

        var hasAnyRecovery = request.HasSecurityQuestion || request.HasRecoveryKey;
        ForgotPinBtn.Visibility = hasAnyRecovery ? Visibility.Visible : Visibility.Collapsed;
        SwitchToRecoveryKeyBtn.Visibility = request.HasRecoveryKey ? Visibility.Visible : Visibility.Collapsed;
        SwitchToSecurityQuestionBtn.Visibility = request.HasSecurityQuestion ? Visibility.Visible : Visibility.Collapsed;
        SecurityQuestionPromptText.Text = request.SecurityQuestion;

        _lockoutTimer = new DispatcherTimer { Interval = TimeSpan.FromSeconds(1) };
        _lockoutTimer.Tick += (_, _) => UpdateLockoutDisplay();

        // Continuously keep protected app windows minimized & lock overlay in front while locked
        _enforcementWatchdog = new DispatcherTimer { Interval = TimeSpan.FromMilliseconds(150) };
        _enforcementWatchdog.Tick += (_, _) =>
        {
            if (_unlocked || _allowClose || !_request.BlockProcessInBackground) return;
            var hiddenNow = ForegroundAppMonitor.MinimizeAllWindowsForProcess(_request.ProcessName);
            foreach (var h in hiddenNow)
            {
                if (!BlockedWindowHandles.Contains(h))
                    BlockedWindowHandles.Add(h);
            }
            if (_selfHwnd != IntPtr.Zero)
                ForegroundAppMonitor.ForceWindowToFront(_selfHwnd);
        };

        UpdatePinDots();
        UpdateLockoutDisplay();

        if (request.PreferPasswordMode && request.AllowPasswordFallback)
        {
            HideAllPanels();
            PasswordPanel.Visibility = Visibility.Visible;
            StatusText.Text = "Enter your password to open AS App Lock";
            StatusText.Foreground = new SolidColorBrush(ColorFromHex("#CBD5E1"));
        }

        Loaded += async (_, _) =>
        {
            _selfHwnd = new WindowInteropHelper(this).Handle;
            if (_request.BlockProcessInBackground)
            {
                BlockedWindowHandles.AddRange(ForegroundAppMonitor.MinimizeAllWindowsForProcess(_request.ProcessName));
                _enforcementWatchdog.Start();
            }

            Activate();
            Focus();
            if (PasswordPanel.Visibility == Visibility.Visible)
                MasterPasswordBox.Focus();

            if (_request.AllowWindowsHello && _request.GetLockoutSecondsRemaining() == 0)
            {
                var (avail, _) = await WindowsHelloHelper.CheckAvailabilityAsync();
                if (!avail)
                {
                    WindowsHelloBtn.IsEnabled = false;
                    WindowsHelloBtn.Opacity = 0.45;
                    HelloKeyBtn.IsEnabled = false;
                    HelloKeyBtn.Opacity = 0.3;
                }
            }
        };
    }

    private void ApplyTheme(string themeName)
    {
        var (top, mid, bottom) = themeName switch
        {
            "Electric Blue" => ("#061024", "#0B2A59", "#091B3A"),
            "Midnight Minimal" => ("#07090F", "#0E121E", "#07090F"),
            "Frosted Aurora" => ("#141136", "#1B2A6B", "#2E1065"),
            _ => ("#141136", "#23114D", "#0D1940")
        };

        var brush = new LinearGradientBrush { StartPoint = new Point(0, 0), EndPoint = new Point(0, 1) };
        brush.GradientStops.Add(new GradientStop(ColorFromHex(top), 0));
        brush.GradientStops.Add(new GradientStop(ColorFromHex(mid), 0.5));
        brush.GradientStops.Add(new GradientStop(ColorFromHex(bottom), 1));
        RootBorder.Background = brush;
    }

    private void HideAllPanels()
    {
        PinPanel.Visibility = Visibility.Collapsed;
        PasswordPanel.Visibility = Visibility.Collapsed;
        SecurityQuestionPanel.Visibility = Visibility.Collapsed;
        RecoveryPanel.Visibility = Visibility.Collapsed;
        ResetCredentialsPanel.Visibility = Visibility.Collapsed;
    }

    private void UpdatePinDots()
    {
        PinDotsText.Text = string.Join("   ", Enumerable.Range(0, _request.PinLength)
            .Select(i => i < _pinInput.Length ? "●" : "○"));
    }

    private void UpdateLockoutDisplay()
    {
        var sec = _request.GetLockoutSecondsRemaining();
        if (sec > 0)
        {
            StatusText.Text = $"Security cooldown • Try again in {sec}s";
            StatusText.Foreground = new SolidColorBrush(ColorFromHex("#F43F5E"));
            PinPanel.IsEnabled = false;
            PasswordPanel.IsEnabled = false;
            if (!_lockoutTimer.IsEnabled) _lockoutTimer.Start();
        }
        else
        {
            _lockoutTimer.Stop();
            PinPanel.IsEnabled = true;
            PasswordPanel.IsEnabled = true;
            if (StatusText.Text.StartsWith("Security cooldown", StringComparison.Ordinal))
            {
                StatusText.Text = $"Enter your {_request.PinLength}-digit PIN to unlock";
                StatusText.Foreground = new SolidColorBrush(ColorFromHex("#CBD5E1"));
            }
        }
    }

    private void CompleteUnlock(string method, bool viaRecovery = false)
    {
        _unlocked = true;
        UsedRecoveryFlow = viaRecovery;
        _allowClose = true;
        _lockoutTimer.Stop();
        _enforcementWatchdog.Stop();
        _request.OnUnlocked(method);
        Close();
    }

    private void RecordFailure(string reason)
    {
        _pinInput = string.Empty;
        UpdatePinDots();
        StatusText.Text = reason;
        StatusText.Foreground = new SolidColorBrush(ColorFromHex("#F43F5E"));
        _request.OnFailedAttempt(_request.AppName, reason);
        UpdateLockoutDisplay();
    }

    private void AppendDigit(string digit)
    {
        if (_request.GetLockoutSecondsRemaining() > 0 || _unlocked) return;
        if (PinPanel.Visibility != Visibility.Visible) return;

        if (_pinInput.Length < _request.PinLength)
        {
            _pinInput += digit;
            UpdatePinDots();
            if (_pinInput.Length == _request.PinLength)
            {
                if (_request.VerifyPin(_pinInput))
                    CompleteUnlock("PIN");
                else
                    RecordFailure("Incorrect PIN. Please try again.");
            }
        }
    }

    private void Digit_Click(object sender, RoutedEventArgs e)
    {
        if (sender is System.Windows.Controls.Button { Content: string d })
            AppendDigit(d);
    }

    private void Backspace_Click(object sender, RoutedEventArgs e)
    {
        if (_pinInput.Length > 0)
        {
            _pinInput = _pinInput[..^1];
            UpdatePinDots();
        }
    }

    private async void WindowsHello_Click(object sender, RoutedEventArgs e)
    {
        if (_request.GetLockoutSecondsRemaining() > 0 || _unlocked) return;
        WindowsHelloBtn.IsEnabled = false;
        StatusText.Text = "Waiting for Windows Hello…";
        StatusText.Foreground = new SolidColorBrush(ColorFromHex("#38BDF8"));

        var (verified, message) = await WindowsHelloHelper.RequestVerificationAsync(_request.AppName);
        WindowsHelloBtn.IsEnabled = true;

        if (verified)
            CompleteUnlock("Windows Hello");
        else
            RecordFailure(message);
    }

    private void UnlockWithPassword_Click(object sender, RoutedEventArgs e)
    {
        if (_request.GetLockoutSecondsRemaining() > 0 || _unlocked) return;
        var pwd = MasterPasswordBox.Password;
        if (_request.VerifyPassword(pwd))
        {
            CompleteUnlock("Password");
        }
        else
        {
            MasterPasswordBox.Clear();
            RecordFailure("Incorrect master password.");
        }
    }

    private void MasterPasswordBox_KeyDown(object sender, KeyEventArgs e)
    {
        if (e.Key == Key.Enter)
            UnlockWithPassword_Click(sender, e);
    }

    private void ForgotCredentials_Click(object sender, RoutedEventArgs e)
    {
        if (_request.HasSecurityQuestion)
            ShowSecurityQuestionView_Click(sender, e);
        else
            ShowRecoveryKeyView_Click(sender, e);
    }

    private void ShowSecurityQuestionView_Click(object sender, RoutedEventArgs e)
    {
        HideAllPanels();
        SecurityQuestionPanel.Visibility = Visibility.Visible;
        ModeSwitcher.Visibility = Visibility.Collapsed;
        WindowsHelloBtn.Visibility = Visibility.Collapsed;
        ForgotPinBtn.Visibility = Visibility.Collapsed;
        StatusText.Text = "Identity verification via Security Question";
        StatusText.Foreground = new SolidColorBrush(ColorFromHex("#A78BFA"));
        SecurityAnswerBox.Clear();
        SecurityAnswerBox.Focus();
    }

    private void ShowRecoveryKeyView_Click(object sender, RoutedEventArgs e)
    {
        HideAllPanels();
        RecoveryPanel.Visibility = Visibility.Visible;
        ModeSwitcher.Visibility = Visibility.Collapsed;
        WindowsHelloBtn.Visibility = Visibility.Collapsed;
        ForgotPinBtn.Visibility = Visibility.Collapsed;
        StatusText.Text = "Identity verification via Recovery Key";
        StatusText.Foreground = new SolidColorBrush(ColorFromHex("#A78BFA"));
        RecoveryBox.Clear();
        RecoveryBox.Focus();
    }

    private void SecurityAnswerBox_KeyDown(object sender, KeyEventArgs e)
    {
        if (e.Key == Key.Enter)
            VerifySecurityAnswer_Click(sender, e);
    }

    private void VerifySecurityAnswer_Click(object sender, RoutedEventArgs e)
    {
        var answer = SecurityAnswerBox.Text;
        if (_request.VerifySecurityAnswer(answer))
        {
            _verifiedRecoverySource = "Security Question";
            ShowResetCredentialsPanel();
        }
        else
        {
            RecordFailure("Incorrect security answer. Please try again.");
        }
    }

    private void VerifyRecovery_Click(object sender, RoutedEventArgs e)
    {
        if (_request.VerifyRecoveryCode(RecoveryBox.Text))
        {
            _verifiedRecoverySource = "Recovery Key";
            ShowResetCredentialsPanel();
        }
        else
        {
            RecordFailure("Invalid recovery key.");
        }
    }

    private void ShowResetCredentialsPanel()
    {
        HideAllPanels();
        ResetCredentialsPanel.Visibility = Visibility.Visible;
        StatusText.Text = $"Verified via {_verifiedRecoverySource}! Set your new PIN/password.";
        StatusText.Foreground = new SolidColorBrush(ColorFromHex("#34D399"));
        ResetNewPinBox.Focus();
    }

    private void SaveResetCredentials_Click(object sender, RoutedEventArgs e)
    {
        var newPin = ResetNewPinBox.Password.Trim();
        var confirmPin = ResetConfirmPinBox.Password.Trim();
        var newPassword = ResetNewPasswordBox.Password;

        if (newPin.Length is not (4 or 6) || !newPin.All(char.IsDigit))
        {
            StatusText.Text = "New PIN must be 4 or 6 numeric digits.";
            StatusText.Foreground = new SolidColorBrush(ColorFromHex("#F43F5E"));
            return;
        }
        if (newPin != confirmPin)
        {
            StatusText.Text = "New PIN and confirmation do not match.";
            StatusText.Foreground = new SolidColorBrush(ColorFromHex("#F43F5E"));
            return;
        }
        if (!string.IsNullOrEmpty(newPassword) && newPassword.Length < 4)
        {
            StatusText.Text = "New password must be at least 4 characters.";
            StatusText.Foreground = new SolidColorBrush(ColorFromHex("#F43F5E"));
            return;
        }

        var (ok, message) = _request.ResetCredentials(
            newPin,
            string.IsNullOrEmpty(newPassword) ? null : newPassword,
            _verifiedRecoverySource);

        if (ok)
        {
            CompleteUnlock(_verifiedRecoverySource, viaRecovery: true);
        }
        else
        {
            StatusText.Text = message;
            StatusText.Foreground = new SolidColorBrush(ColorFromHex("#F43F5E"));
        }
    }

    private void SwitchToPinMode_Click(object sender, RoutedEventArgs e)
    {
        HideAllPanels();
        PinPanel.Visibility = Visibility.Visible;
        ModeSwitcher.Visibility = _request.AllowPasswordFallback ? Visibility.Visible : Visibility.Collapsed;
        WindowsHelloBtn.Visibility = _request.AllowWindowsHello ? Visibility.Visible : Visibility.Collapsed;
        ForgotPinBtn.Visibility = (_request.HasSecurityQuestion || _request.HasRecoveryKey) ? Visibility.Visible : Visibility.Collapsed;
        StatusText.Text = $"Enter your {_request.PinLength}-digit PIN to unlock";
        StatusText.Foreground = new SolidColorBrush(ColorFromHex("#CBD5E1"));
    }

    private void SwitchToPasswordMode_Click(object sender, RoutedEventArgs e)
    {
        HideAllPanels();
        PasswordPanel.Visibility = Visibility.Visible;
        ModeSwitcher.Visibility = _request.AllowPasswordFallback ? Visibility.Visible : Visibility.Collapsed;
        WindowsHelloBtn.Visibility = _request.AllowWindowsHello ? Visibility.Visible : Visibility.Collapsed;
        ForgotPinBtn.Visibility = (_request.HasSecurityQuestion || _request.HasRecoveryKey) ? Visibility.Visible : Visibility.Collapsed;
        StatusText.Text = "Enter your master password to unlock";
        StatusText.Foreground = new SolidColorBrush(ColorFromHex("#CBD5E1"));
        MasterPasswordBox.Focus();
    }

    private void Dismiss_Click(object sender, RoutedEventArgs e)
    {
        // Keep the protected app minimized when closing the lock screen without authenticating
        if (_request.BlockProcessInBackground)
            ForegroundAppMonitor.MinimizeAllWindowsForProcess(_request.ProcessName);

        _allowClose = true;
        _lockoutTimer.Stop();
        _enforcementWatchdog.Stop();
        Close();
    }

    private void Window_Closing(object? sender, CancelEventArgs e)
    {
        if (!_allowClose && !_unlocked)
            e.Cancel = true;
    }

    private void Window_PreviewKeyDown(object sender, KeyEventArgs e)
    {
        // Block Alt+F4 bypass while locked
        if (e.Key == Key.System && e.SystemKey == Key.F4)
        {
            e.Handled = true;
            return;
        }

        if (PinPanel.Visibility != Visibility.Visible) return;

        if (e.Key == Key.Back)
        {
            Backspace_Click(sender, e);
            e.Handled = true;
        }
        else if (e.Key is >= Key.D0 and <= Key.D9)
        {
            AppendDigit(((int)(e.Key - Key.D0)).ToString());
            e.Handled = true;
        }
        else if (e.Key is >= Key.NumPad0 and <= Key.NumPad9)
        {
            AppendDigit(((int)(e.Key - Key.NumPad0)).ToString());
            e.Handled = true;
        }
    }

    private static Color ColorFromHex(string hex) =>
        (Color)ColorConverter.ConvertFromString(hex);
}
