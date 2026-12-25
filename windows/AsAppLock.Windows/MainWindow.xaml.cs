using System.ComponentModel;
using System.Diagnostics;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Controls.Primitives;
using System.Windows.Forms;
using System.Windows.Media;
using System.Windows.Threading;
using AsAppLock.Windows.Models;
using AsAppLock.Windows.Services;
using AsAppLock.Windows.ViewModels;
using AsAppLock.Windows.Views;
using Application = System.Windows.Application;
using Button = System.Windows.Controls.Button;
using Color = System.Windows.Media.Color;
using ColorConverter = System.Windows.Media.ColorConverter;
using MessageBox = System.Windows.MessageBox;

namespace AsAppLock.Windows;

public partial class MainWindow : Window
{
    private readonly MainViewModel _vm;
    private readonly ForegroundAppMonitor _monitor;
    private readonly TrayIconService _tray;
    private readonly DispatcherTimer _toastTimer;
    private readonly string _ownProcessName;

    private bool _forceExit;
    private bool _isShowingLockWindow;

    public MainWindow()
    {
        InitializeComponent();
        _ownProcessName = Process.GetCurrentProcess().ProcessName;

        _vm = new MainViewModel();
        DataContext = _vm;

        _monitor = new ForegroundAppMonitor();
        _monitor.ForegroundProcessChanged += OnForegroundProcessChanged;
        _monitor.WindowsSessionLocked += OnWindowsSessionLocked;

        _tray = new TrayIconService();
        _tray.OpenRequested += RestoreAndAuthenticateDashboard;
        _tray.ToggleProtectionRequested += () => Dispatcher.Invoke(() =>
        {
            _vm.Settings.IsProtectionEnabled = !_vm.Settings.IsProtectionEnabled;
            ApplyMasterProtectionChange();
        });
        _tray.LockNowRequested += () => Dispatcher.Invoke(LockDashboardNow);
        _tray.ExitRequested += ExitApplication;

        _toastTimer = new DispatcherTimer { Interval = TimeSpan.FromSeconds(2.6) };
        _toastTimer.Tick += (_, _) =>
        {
            ToastBanner.Visibility = Visibility.Collapsed;
            _toastTimer.Stop();
        };

        _vm.PropertyChanged += (_, e) =>
        {
            if (e.PropertyName == nameof(MainViewModel.StatusToast) && !string.IsNullOrWhiteSpace(_vm.StatusToast))
                ShowToast(_vm.StatusToast);
            else if (e.PropertyName == nameof(MainViewModel.ProtectedAppsCount))
                _tray.UpdateProtectionStatus(_vm.Settings.IsProtectionEnabled, _vm.ProtectedAppsCount);
        };

        Loaded += MainWindow_Loaded;
    }

    private async void MainWindow_Loaded(object sender, RoutedEventArgs e)
    {
        ApplyThemeResources(_vm.Settings.IsDarkMode);
        UpdateProtectionVisuals();
        UpdateAuthSummary();

        var startMinimized = Environment.GetCommandLineArgs().Contains("--tray", StringComparer.OrdinalIgnoreCase);

        // Hide dashboard BEFORE async app scan so no controls or protected list flash before authentication
        if (!_vm.NeedsInitialSetup)
        {
            _vm.Sessions.MarkSelfAppUnlocked(false);
            Hide();
        }

        await _vm.InitializeAsync();
        _tray.UpdateProtectionStatus(_vm.Settings.IsProtectionEnabled, _vm.ProtectedAppsCount);

        if (_vm.NeedsInitialSetup)
        {
            SetupOverlay.Visibility = Visibility.Visible;
            Opacity = 1;
            Show();
            Activate();
        }
        else
        {
            StartMonitorIfEnabled();
            if (startMinimized)
            {
                _tray.ShowAlert("AS App Lock", $"Protecting {_vm.ProtectedAppsCount} app(s) in the background.", ToolTipIcon.Info);
            }
            else
            {
                LockDashboardNow();
            }
        }
    }

    private void StartMonitorIfEnabled()
    {
        if (!_vm.NeedsInitialSetup && _vm.Settings.IsProtectionEnabled)
        {
            _monitor.Start();
            _vm.IsMonitoringActive = true;
        }
        else
        {
            _monitor.Stop();
            _vm.IsMonitoringActive = false;
        }
        UpdateProtectionVisuals();
    }

    public void BringToFrontFromSecondLaunch() => RestoreAndAuthenticateDashboard();

    private void UpdateSecurityQuestionStatusLabel()
    {
        if (SecurityQuestionStatusText == null) return;
        SecurityQuestionStatusText.Text = _vm.HasSecurityQuestionConfigured
            ? "✓ Configured & hashed securely"
            : "Not configured yet";
        SecurityQuestionStatusText.Foreground = new SolidColorBrush(
            ColorFromHex(_vm.HasSecurityQuestionConfigured ? "#10B981" : "#F59E0B"));
    }

    private void OnForegroundProcessChanged(string processName, IntPtr hwnd)
    {
        if (_vm.NeedsInitialSetup || !_vm.Settings.IsProtectionEnabled || _isShowingLockWindow) return;

        var isProtected = _vm.IsProcessProtected(processName);
        var shouldLock = _vm.Sessions.OnForegroundProcessChanged(
            newProcess: processName,
            isProtected: isProtected,
            autoLockTiming: _vm.Settings.AutoLockTiming,
            ownProcessName: _ownProcessName);

        if (!shouldLock) return;

        Dispatcher.Invoke(() =>
        {
            if (_isShowingLockWindow) return;
            _isShowingLockWindow = true;
            _vm.Sessions.MarkLockShowing(processName);

            // Minimize ALL visible windows of the protected process immediately
            var initialBlocked = ForegroundAppMonitor.MinimizeAllWindowsForProcess(processName);
            if (!initialBlocked.Contains(hwnd) && hwnd != IntPtr.Zero)
            {
                ForegroundAppMonitor.MinimizeWindow(hwnd);
                initialBlocked.Add(hwnd);
            }

            var app = _vm.FindAppByProcess(processName);
            var displayName = app?.Name ?? processName;

            var lockWin = new LockWindow(new LockWindowRequest
            {
                AppName = displayName,
                ProcessName = processName,
                AppIcon = app?.Icon,
                PinLength = _vm.Settings.PinLength,
                ThemeName = _vm.Settings.LockScreenTheme,
                AllowWindowsHello = _vm.Settings.IsWindowsHelloEnabled,
                AllowPasswordFallback = _vm.Settings.IsPasswordFallbackEnabled && _vm.HasPasswordConfigured,
                HasRecoveryKey = _vm.HasRecoveryCodeConfigured,
                SecurityQuestion = _vm.SecurityQuestionText,
                HasSecurityQuestion = _vm.HasSecurityQuestionConfigured,
                VerifyPin = _vm.Persistence.VerifyPin,
                VerifyPassword = _vm.Persistence.VerifyPassword,
                VerifyRecoveryCode = _vm.Persistence.VerifyRecoveryCode,
                VerifySecurityAnswer = _vm.Persistence.VerifySecurityAnswer,
                ResetCredentials = (newPin, newPwd, source) =>
                {
                    var ok = _vm.TryResetCredentials(newPin, newPwd, source, out var msg);
                    return (ok, msg);
                },
                GetLockoutSecondsRemaining = _vm.GetLockoutSecondsRemaining,
                BlockProcessInBackground = true,
                OnFailedAttempt = (name, reason) =>
                {
                    var attempts = _vm.RecordFailedAttempt(name, reason);
                    if (_vm.Settings.IntruderAlertEnabled && attempts >= _vm.Settings.FailedAttemptLimit)
                    {
                        _tray.ShowAlert("AS App Lock — Intruder Alert",
                            $"{attempts} failed unlock attempt(s) on {name}.", ToolTipIcon.Warning);
                    }
                },
                OnUnlocked = method =>
                {
                    _vm.ResetFailedAttempts();
                    _vm.Sessions.MarkAppUnlocked(processName);
                    _vm.LogActivity($"Unlocked {displayName}", $"Authenticated via {method}", "UNLOCKED", "#10B981", "\uE73E");
                }
            });

            lockWin.ShowDialog();
            _vm.Sessions.MarkLockDismissed();
            _isShowingLockWindow = false;

            if (lockWin.WasUnlocked)
            {
                var allToRestore = initialBlocked.Union(lockWin.BlockedWindowHandles);
                ForegroundAppMonitor.RestoreAndFocusWindows(allToRestore, hwnd);
                UpdateAuthSummary();
                if (lockWin.UsedRecoveryFlow)
                {
                    ShowToast("PIN/Password updated securely!");
                }
            }
            else
            {
                // Keep protected app completely inaccessible & force re-lock if clicked again
                ForegroundAppMonitor.MinimizeAllWindowsForProcess(processName);
                _vm.Sessions.ClearSession(processName);
                _vm.Sessions.ResetCurrentProcess();
            }
        });
    }

    private void OnWindowsSessionLocked()
    {
        if (!_vm.Settings.LockOnScreenLock) return;
        Dispatcher.Invoke(() =>
        {
            _vm.Sessions.OnWindowsSessionLocked();
            _vm.LogActivity("Windows Session Locked", "All authorized app sessions cleared (Win+L)", "SECURITY", "#38BDF8", "\uE72E");
        });
    }

    private void RestoreAndAuthenticateDashboard()
    {
        Dispatcher.Invoke(() =>
        {
            if (!_vm.NeedsInitialSetup && !_vm.Sessions.IsSelfAppUnlocked)
            {
                // Keep dashboard completely hidden until password/PIN authentication succeeds
                Hide();
                LockDashboardNow();
                return;
            }

            Opacity = 1;
            Show();
            WindowState = WindowState.Normal;
            Activate();
        });
    }

    private void LockDashboardNow()
    {
        if (_vm.NeedsInitialSetup || _isShowingLockWindow) return;
        _isShowingLockWindow = true;
        _vm.Sessions.MarkSelfAppUnlocked(false);
        Hide();

        var lockWin = new LockWindow(new LockWindowRequest
        {
            AppName = "AS App Lock",
            ProcessName = _ownProcessName,
            PinLength = _vm.Settings.PinLength,
            ThemeName = _vm.Settings.LockScreenTheme,
            AllowWindowsHello = _vm.Settings.IsWindowsHelloEnabled,
            AllowPasswordFallback = _vm.Settings.IsPasswordFallbackEnabled && _vm.HasPasswordConfigured,
            HasRecoveryKey = _vm.HasRecoveryCodeConfigured,
            SecurityQuestion = _vm.SecurityQuestionText,
            HasSecurityQuestion = _vm.HasSecurityQuestionConfigured,
            VerifyPin = _vm.Persistence.VerifyPin,
            VerifyPassword = _vm.Persistence.VerifyPassword,
            VerifyRecoveryCode = _vm.Persistence.VerifyRecoveryCode,
            VerifySecurityAnswer = _vm.Persistence.VerifySecurityAnswer,
            ResetCredentials = (newPin, newPwd, source) =>
            {
                var ok = _vm.TryResetCredentials(newPin, newPwd, source, out var msg);
                return (ok, msg);
            },
            GetLockoutSecondsRemaining = _vm.GetLockoutSecondsRemaining,
            BlockProcessInBackground = false,
            PreferPasswordMode = _vm.HasPasswordConfigured && _vm.Settings.IsPasswordFallbackEnabled,
            OnFailedAttempt = (name, reason) =>
            {
                var attempts = _vm.RecordFailedAttempt(name, reason);
                if (_vm.Settings.IntruderAlertEnabled && attempts >= _vm.Settings.FailedAttemptLimit)
                    _tray.ShowAlert("AS App Lock — Intruder Alert", $"{attempts} failed attempt(s) on dashboard.", ToolTipIcon.Warning);
            },
            OnUnlocked = method =>
            {
                _vm.ResetFailedAttempts();
                _vm.Sessions.MarkSelfAppUnlocked(true);
                _vm.LogActivity("Dashboard Unlocked", $"Authenticated via {method}", "UNLOCKED", "#10B981", "\uE73E");
            }
        });

        lockWin.ShowDialog();
        _isShowingLockWindow = false;

        if (!lockWin.WasUnlocked)
        {
            Hide();
        }
        else
        {
            Opacity = 1;
            Show();
            WindowState = WindowState.Normal;
            Activate();
            UpdateAuthSummary();
            UpdateSecurityQuestionStatusLabel();
            _vm.SyncAllViews();
            if (lockWin.UsedRecoveryFlow)
                ShowToast("PIN/Password updated securely!");
        }
    }

    private void SubmitSetup_Click(object sender, RoutedEventArgs e)
    {
        var pin = SetupPinBox.Password.Trim();
        var confirm = SetupConfirmPinBox.Password.Trim();
        var optionalPwd = SetupPasswordBox.Password;
        var secQuestion = SetupSecurityQuestionCombo.Text?.Trim();
        var secAnswer = SetupSecurityAnswerBox.Password;

        if (pin.Length is not (4 or 6) || !pin.All(char.IsDigit))
        {
            SetupErrorText.Text = "PIN must be 4 or 6 numeric digits.";
            SetupErrorText.Visibility = Visibility.Visible;
            return;
        }
        if (pin != confirm)
        {
            SetupErrorText.Text = "PIN entries do not match.";
            SetupErrorText.Visibility = Visibility.Visible;
            return;
        }
        if (string.IsNullOrWhiteSpace(secQuestion) || string.IsNullOrWhiteSpace(secAnswer) || secAnswer.Trim().Length < 2)
        {
            SetupErrorText.Text = "Please choose a Security Question and enter an answer (at least 2 characters) for Forgot PIN/Password recovery.";
            SetupErrorText.Visibility = Visibility.Visible;
            return;
        }

        SetupErrorText.Visibility = Visibility.Collapsed;
        var recoveryCode = _vm.CompleteOnboarding(pin, optionalPwd, _vm.IsWindowsHelloAvailable, secQuestion, secAnswer);
        SetupRecoveryCodeText.Text = recoveryCode;
        SetupRecoveryPanel.Visibility = Visibility.Visible;
        SetupSubmitBtn.Visibility = Visibility.Collapsed;
    }

    private void FinishSetup_Click(object sender, RoutedEventArgs e)
    {
        SetupOverlay.Visibility = Visibility.Collapsed;
        StartMonitorIfEnabled();
        UpdateAuthSummary();
        ShowToast("AS App Lock is active and protecting your PC!");
    }

    private void Nav_Click(object sender, RoutedEventArgs e)
    {
        if (sender is System.Windows.Controls.RadioButton { Tag: string tag } && Enum.TryParse<NavPage>(tag, out var page))
            ShowPage(page);
    }

    private void ShowPage(NavPage page)
    {
        // Always synchronize all collections & IsProtected flags from canonical state on every screen switch
        _vm.SyncAllViews();
        UpdateSecurityQuestionStatusLabel();

        _vm.CurrentPage = page;
        PageDashboard.Visibility = page == NavPage.Dashboard ? Visibility.Visible : Visibility.Collapsed;
        PageMyApps.Visibility = page == NavPage.MyApps ? Visibility.Visible : Visibility.Collapsed;
        PageProtectedApps.Visibility = page == NavPage.ProtectedApps ? Visibility.Visible : Visibility.Collapsed;
        PageSecurity.Visibility = page == NavPage.Security ? Visibility.Visible : Visibility.Collapsed;
        PageSettings.Visibility = page == NavPage.Settings ? Visibility.Visible : Visibility.Collapsed;
        PageActivityHistory.Visibility = page == NavPage.ActivityHistory ? Visibility.Visible : Visibility.Collapsed;

        NavDashboard.IsChecked = page == NavPage.Dashboard;
        NavMyApps.IsChecked = page == NavPage.MyApps;
        NavProtectedApps.IsChecked = page == NavPage.ProtectedApps;
        NavSecurity.IsChecked = page == NavPage.Security;
        NavSettings.IsChecked = page == NavPage.Settings;
        NavActivity.IsChecked = page == NavPage.ActivityHistory;
    }

    private void GoToMyApps_Click(object sender, RoutedEventArgs e) => ShowPage(NavPage.MyApps);
    private void GoToProtectedApps_Click(object sender, RoutedEventArgs e) => ShowPage(NavPage.ProtectedApps);
    private void GoToActivity_Click(object sender, RoutedEventArgs e) => ShowPage(NavPage.ActivityHistory);

    private void MasterToggle_Click(object sender, RoutedEventArgs e) => ApplyMasterProtectionChange();

    private void ApplyMasterProtectionChange()
    {
        var enabled = _vm.Settings.IsProtectionEnabled;
        _vm.SaveSettings();
        if (!enabled) _vm.Sessions.ClearAll();
        StartMonitorIfEnabled();
        _tray.UpdateProtectionStatus(enabled, _vm.ProtectedAppsCount);

        _vm.LogActivity(
            enabled ? "Protection Enabled" : "Protection Paused",
            enabled ? "Foreground window hook active" : "App monitoring paused by user",
            enabled ? "ON" : "PAUSED",
            enabled ? "#10B981" : "#94A3B8",
            enabled ? "\uE72E" : "\uE769");
        ShowToast(enabled ? "Protection enabled" : "Protection paused");
    }

    private void UpdateProtectionVisuals()
    {
        var active = _vm.Settings.IsProtectionEnabled && _vm.IsMonitoringActive;
        HeroCard.Background = (Brush)FindResource(active ? "HeroProtectedBrush" : "HeroPausedBrush");
        HeroBadgeText.Text = active ? "REAL-TIME PROTECTION ACTIVE" : "PROTECTION PAUSED";
        MasterToggleLabel.Text = _vm.Settings.IsProtectionEnabled ? "ENABLED" : "PAUSED";
        MasterToggleLabel.Foreground = new SolidColorBrush(ColorFromHex(_vm.Settings.IsProtectionEnabled ? "#34D399" : "#94A3B8"));

        var statusColor = ColorFromHex(active ? "#10B981" : "#F59E0B");
        HeaderStatusText.Text = active ? "  Protected" : "  Paused";
        HeaderStatusText.Foreground = new SolidColorBrush(statusColor);
        HeaderStatusDot.Fill = new SolidColorBrush(statusColor);
        HeaderStatusPill.Background = new SolidColorBrush(Color.FromArgb(0x22, statusColor.R, statusColor.G, statusColor.B));
        HeaderStatusPill.BorderBrush = new SolidColorBrush(Color.FromArgb(0x66, statusColor.R, statusColor.G, statusColor.B));

        SidebarDot.Fill = new SolidColorBrush(statusColor);
        SidebarStatusTitle.Text = active ? "  ENGINE ACTIVE" : "  ENGINE PAUSED";
        SidebarStatusTitle.Foreground = new SolidColorBrush(statusColor);
    }

    private async void RescanApps_Click(object sender, RoutedEventArgs e)
    {
        ShowToast("Scanning installed Windows applications…");
        await _vm.LoadInstalledAppsAsync();
        ShowToast($"Detected {_vm.TotalAppsCount} apps");
    }

    private void FilterChip_Click(object sender, RoutedEventArgs e)
    {
        if (sender is Button { Tag: string filter })
            _vm.ActiveFilter = filter;
    }

    private void AppLockToggle_Click(object sender, RoutedEventArgs e)
    {
        if (sender is ToggleButton { Tag: WindowsAppInfo app })
        {
            _vm.ToggleAppProtection(app);
            _tray.UpdateProtectionStatus(_vm.Settings.IsProtectionEnabled, _vm.ProtectedAppsCount);
        }
    }

    private void UnlockSingleApp_Click(object sender, RoutedEventArgs e)
    {
        if (sender is Button { Tag: WindowsAppInfo app })
        {
            _vm.SetAppProtection(app, false);
            _tray.UpdateProtectionStatus(_vm.Settings.IsProtectionEnabled, _vm.ProtectedAppsCount);
        }
    }

    private void ProtectAllVisible_Click(object sender, RoutedEventArgs e)
    {
        _vm.ProtectAllFiltered();
        _tray.UpdateProtectionStatus(_vm.Settings.IsProtectionEnabled, _vm.ProtectedAppsCount);
    }

    private void UnlockAll_Click(object sender, RoutedEventArgs e)
    {
        _vm.UnlockAllProtected();
        _tray.UpdateProtectionStatus(_vm.Settings.IsProtectionEnabled, _vm.ProtectedAppsCount);
    }

    private void SettingToggle_Click(object sender, RoutedEventArgs e)
    {
        if (sender is ToggleButton { Tag: string name } toggle)
        {
            _vm.SaveSettings();
            _vm.LogActivity($"{name} {(toggle.IsChecked == true ? "Enabled" : "Disabled")}", "Saved securely with DPAPI", "SETTINGS", "#A78BFA", "\uE713");
            UpdateAuthSummary();
            ShowToast($"{name} {(toggle.IsChecked == true ? "enabled" : "disabled")}");
        }
    }

    private void StartupToggle_Click(object sender, RoutedEventArgs e)
    {
        var desired = _vm.Settings.LaunchAtStartup;
        var ok = StartupManager.SetStartupEnabled(desired);
        if (!ok)
        {
            _vm.Settings.LaunchAtStartup = !desired;
            ShowToast("Could not update Windows Startup registry key.");
            return;
        }
        _vm.SaveSettings();
        _vm.LogActivity($"Launch at Startup {(desired ? "Enabled" : "Disabled")}", "Updated HKCU\\...\\Run", "SYSTEM", "#38BDF8", "\uE7E8");
        ShowToast($"Launch at Startup {(desired ? "enabled" : "disabled")}");
    }

    private void ChangePin_Click(object sender, RoutedEventArgs e)
    {
        var ok = _vm.TryChangePin(CurrentPinBox.Password, NewPinBox.Password, out var msg);
        CurrentPinBox.Clear();
        NewPinBox.Clear();
        if (!ok)
            MessageBox.Show(msg, "AS App Lock", MessageBoxButton.OK, MessageBoxImage.Warning);
    }

    private void SaveMasterPassword_Click(object sender, RoutedEventArgs e)
    {
        var pwd = NewMasterPwdBox.Password;
        if (pwd.Length < 4)
        {
            MessageBox.Show("Master password must be at least 4 characters.", "AS App Lock", MessageBoxButton.OK, MessageBoxImage.Warning);
            return;
        }
        _vm.SaveMasterPassword(pwd);
        NewMasterPwdBox.Clear();
        UpdateAuthSummary();
    }

    private void SaveSecurityQuestion_Click(object sender, RoutedEventArgs e)
    {
        var question = SecurityQuestionCombo.Text;
        var answer = SecurityAnswerSettingBox.Password;
        var ok = _vm.SaveSecurityQuestion(question, answer, out var msg);
        if (!ok)
        {
            MessageBox.Show(msg, "AS App Lock", MessageBoxButton.OK, MessageBoxImage.Warning);
            return;
        }
        SecurityAnswerSettingBox.Clear();
        UpdateSecurityQuestionStatusLabel();
    }

    private void RegenerateRecovery_Click(object sender, RoutedEventArgs e)
    {
        var code = _vm.RegenerateRecoveryCode();
        RecoveryRevealText.Text = $"New Recovery Key: {code}";
        RecoveryRevealText.Visibility = Visibility.Visible;
        ShowToast("Save your new Recovery Key somewhere safe!");
    }

    private void AutoLockCombo_Changed(object sender, SelectionChangedEventArgs e)
    {
        if (!IsLoaded) return;
        _vm.SaveSettings();
        _vm.LogActivity("Auto-Lock Timing Updated", _vm.Settings.AutoLockTiming, "SECURITY", "#38BDF8", "\uE823");
    }

    private void LockThemeCombo_Changed(object sender, SelectionChangedEventArgs e)
    {
        if (!IsLoaded) return;
        _vm.SaveSettings();
        _vm.LogActivity("Lock Screen Theme Changed", _vm.Settings.LockScreenTheme, "THEME", "#A78BFA", "\uE790");
    }

    private void ToggleTheme_Click(object sender, RoutedEventArgs e)
    {
        if (sender is not ToggleButton)
            _vm.Settings.IsDarkMode = !_vm.Settings.IsDarkMode;

        if (DarkModeToggle != null) DarkModeToggle.IsChecked = _vm.Settings.IsDarkMode;
        ApplyThemeResources(_vm.Settings.IsDarkMode);
        _vm.SaveSettings();
        _vm.LogActivity("Theme Switched", _vm.Settings.IsDarkMode ? "Dark Navy mode" : "Light mode", "THEME", "#38BDF8", "\uE706");
    }

    private void ApplyThemeResources(bool isDark)
    {
        Application.Current.Resources["AppBackgroundBrush"] = new SolidColorBrush(ColorFromHex(isDark ? "#0B1026" : "#F4F6FC"));
        Application.Current.Resources["SidebarBackgroundBrush"] = new SolidColorBrush(ColorFromHex(isDark ? "#0E142E" : "#FFFFFF"));
        Application.Current.Resources["CardSurfaceBrush"] = new SolidColorBrush(ColorFromHex(isDark ? "#121936" : "#FFFFFF"));
        Application.Current.Resources["CardSurfaceHighBrush"] = new SolidColorBrush(ColorFromHex(isDark ? "#1A2348" : "#EEF2FF"));
        Application.Current.Resources["CardBorderBrush"] = new SolidColorBrush(ColorFromHex(isDark ? "#2D396B" : "#DDE3F5"));
        Application.Current.Resources["PrimaryTextBrush"] = new SolidColorBrush(ColorFromHex(isDark ? "#F1F5F9" : "#0F172A"));
        Application.Current.Resources["SecondaryTextBrush"] = new SolidColorBrush(ColorFromHex(isDark ? "#94A3B8" : "#475569"));
        Application.Current.Resources["InputBackgroundBrush"] = new SolidColorBrush(ColorFromHex(isDark ? "#0F1630" : "#F8FAFC"));
    }

    private void UpdateAuthSummary()
    {
        if (DashboardAuthModeText == null) return;
        var hasHello = _vm.Settings.IsWindowsHelloEnabled && _vm.IsWindowsHelloAvailable;
        var hasPwd = _vm.Settings.IsPasswordFallbackEnabled && _vm.HasPasswordConfigured;
        DashboardAuthModeText.Text = (hasHello, hasPwd) switch
        {
            (true, true) => "All 3 Ready",
            (true, false) => "PIN + Hello",
            (false, true) => "PIN + Pass",
            _ => "PIN Only"
        };
    }

    private void ClearHistory_Click(object sender, RoutedEventArgs e) => _vm.ClearActivityHistory();
    private void LockDashboardNow_Click(object sender, RoutedEventArgs e) => LockDashboardNow();
    private void TestLockOverlay_Click(object sender, RoutedEventArgs e) => LockDashboardNow();

    private void TestAppLock_Click(object sender, RoutedEventArgs e)
    {
        if (sender is Button { Tag: WindowsAppInfo app })
        {
            var lockWin = new LockWindow(new LockWindowRequest
            {
                AppName = app.Name,
                ProcessName = app.ProcessName,
                AppIcon = app.Icon,
                PinLength = _vm.Settings.PinLength,
                ThemeName = _vm.Settings.LockScreenTheme,
                AllowWindowsHello = _vm.Settings.IsWindowsHelloEnabled,
                AllowPasswordFallback = _vm.Settings.IsPasswordFallbackEnabled && _vm.HasPasswordConfigured,
                HasRecoveryKey = _vm.HasRecoveryCodeConfigured,
                SecurityQuestion = _vm.SecurityQuestionText,
                HasSecurityQuestion = _vm.HasSecurityQuestionConfigured,
                VerifyPin = _vm.Persistence.VerifyPin,
                VerifyPassword = _vm.Persistence.VerifyPassword,
                VerifyRecoveryCode = _vm.Persistence.VerifyRecoveryCode,
                VerifySecurityAnswer = _vm.Persistence.VerifySecurityAnswer,
                ResetCredentials = (newPin, newPwd, source) =>
                {
                    var ok = _vm.TryResetCredentials(newPin, newPwd, source, out var msg);
                    return (ok, msg);
                },
                GetLockoutSecondsRemaining = _vm.GetLockoutSecondsRemaining,
                BlockProcessInBackground = false,
                OnFailedAttempt = (n, r) => _vm.RecordFailedAttempt(n, r),
                OnUnlocked = method =>
                {
                    _vm.ResetFailedAttempts();
                    _vm.LogActivity($"Test Unlock: {app.Name}", $"Verified via {method}", "UNLOCKED", "#10B981", "\uE73E");
                    ShowToast($"Verified {app.Name} via {method}");
                }
            });
            lockWin.ShowDialog();
            UpdateAuthSummary();
            UpdateSecurityQuestionStatusLabel();
        }
    }

    private void Window_Closing(object? sender, CancelEventArgs e)
    {
        if (!_forceExit && _vm.Settings.MinimizeToTray && !_vm.NeedsInitialSetup)
        {
            // Re-lock dashboard immediately on close so reopening AS App Lock ALWAYS requires authentication
            _vm.Sessions.MarkSelfAppUnlocked(false);
            e.Cancel = true;
            Hide();
            _tray.ShowAlert("AS App Lock is still running", "Authentication is required to reopen the dashboard.", ToolTipIcon.Info);
            return;
        }
        _monitor.Dispose();
        _tray.Dispose();
    }

    private void ExitApplication()
    {
        Dispatcher.Invoke(() =>
        {
            _forceExit = true;
            _monitor.Dispose();
            _tray.Dispose();
            Application.Current.Shutdown();
        });
    }

    private void ShowToast(string message)
    {
        ToastText.Text = message;
        ToastBanner.Visibility = Visibility.Visible;
        _toastTimer.Stop();
        _toastTimer.Start();
    }

    private static Color ColorFromHex(string hex) =>
        (Color)ColorConverter.ConvertFromString(hex);
}
