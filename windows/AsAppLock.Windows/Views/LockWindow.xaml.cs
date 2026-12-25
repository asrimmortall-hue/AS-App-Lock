using System.ComponentModel;
using System.Windows;
using System.Windows.Input;
using System.Windows.Media;
using System.Windows.Threading;
using AsAppLock.Windows.Security;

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
    public required Func<string, bool> VerifyPin { get; init; }
    public required Func<string, bool> VerifyPassword { get; init; }
    public required Func<string, bool> VerifyRecoveryCode { get; init; }
    public required Func<int> GetLockoutSecondsRemaining { get; init; }
    public required Action<string, string> OnFailedAttempt { get; init; }
    public required Action<string> OnUnlocked { get; init; }
}

public partial class LockWindow : Window
{
    private readonly LockWindowRequest _request;
    private readonly DispatcherTimer _lockoutTimer;
    private string _pinInput = string.Empty;
    private bool _unlocked;
    private bool _allowClose;

    public bool WasUnlocked => _unlocked;
    public bool UsedRecoveryKey { get; private set; }

    public LockWindow(LockWindowRequest request)
    {
        InitializeComponent();
        _request = request;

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
        ForgotPinBtn.Visibility = request.HasRecoveryKey ? Visibility.Visible : Visibility.Collapsed;

        _lockoutTimer = new DispatcherTimer { Interval = TimeSpan.FromSeconds(1) };
        _lockoutTimer.Tick += (_, _) => UpdateLockoutDisplay();
        UpdatePinDots();
        UpdateLockoutDisplay();

        Loaded += async (_, _) =>
        {
            Activate();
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
        UsedRecoveryKey = viaRecovery;
        _allowClose = true;
        _lockoutTimer.Stop();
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

    private void VerifyRecovery_Click(object sender, RoutedEventArgs e)
    {
        var code = RecoveryBox.Text;
        if (_request.VerifyRecoveryCode(code))
        {
            CompleteUnlock("Recovery Key", viaRecovery: true);
        }
        else
        {
            StatusText.Text = "Invalid recovery key.";
            StatusText.Foreground = new SolidColorBrush(ColorFromHex("#F43F5E"));
        }
    }

    private void SwitchToPinMode_Click(object sender, RoutedEventArgs e)
    {
        PinPanel.Visibility = Visibility.Visible;
        PasswordPanel.Visibility = Visibility.Collapsed;
        RecoveryPanel.Visibility = Visibility.Collapsed;
        StatusText.Text = $"Enter your {_request.PinLength}-digit PIN to unlock";
        StatusText.Foreground = new SolidColorBrush(ColorFromHex("#CBD5E1"));
    }

    private void SwitchToPasswordMode_Click(object sender, RoutedEventArgs e)
    {
        PinPanel.Visibility = Visibility.Collapsed;
        PasswordPanel.Visibility = Visibility.Visible;
        RecoveryPanel.Visibility = Visibility.Collapsed;
        StatusText.Text = "Enter your master password to unlock";
        StatusText.Foreground = new SolidColorBrush(ColorFromHex("#CBD5E1"));
        MasterPasswordBox.Focus();
    }

    private void ShowRecovery_Click(object sender, RoutedEventArgs e)
    {
        PinPanel.Visibility = Visibility.Collapsed;
        PasswordPanel.Visibility = Visibility.Collapsed;
        RecoveryPanel.Visibility = Visibility.Visible;
        StatusText.Text = "Forgot PIN recovery";
        StatusText.Foreground = new SolidColorBrush(ColorFromHex("#A78BFA"));
        RecoveryBox.Focus();
    }

    private void Dismiss_Click(object sender, RoutedEventArgs e)
    {
        _allowClose = true;
        _lockoutTimer.Stop();
        Close();
    }

    private void Window_Closing(object? sender, CancelEventArgs e)
    {
        // Prevent Alt+F4 bypass unless explicitly dismissed (which keeps protected app minimized)
        if (!_allowClose && !_unlocked)
        {
            e.Cancel = true;
        }
    }

    private void Window_PreviewKeyDown(object sender, KeyEventArgs e)
    {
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
