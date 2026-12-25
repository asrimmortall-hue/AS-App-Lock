using System.Diagnostics;
using System.Runtime.InteropServices;
using System.Windows.Threading;
using Microsoft.Win32;

namespace AsAppLock.Windows.Services;

/// <summary>
/// Real Windows 10/11 foreground application monitor using supported Win32 APIs:
/// - SetWinEventHook (EVENT_SYSTEM_FOREGROUND) for instant detection
/// - Lightweight DispatcherTimer safety check (600 ms) for edge cases
/// - SystemEvents.SessionSwitch for Win+L lock detection
///
/// Privacy guarantee:
/// - Never installs keyboard hooks, never reads window contents or passwords.
/// - Inspects only foreground window handle → PID → ProcessName.
/// </summary>
public sealed class ForegroundAppMonitor : IDisposable
{
    private const uint EVENT_SYSTEM_FOREGROUND = 0x0003;
    private const uint WINEVENT_OUTOFCONTEXT = 0x0000;
    private const uint WINEVENT_SKIPOWNPROCESS = 0x0002;
    private const int SW_MINIMIZE = 6;
    private const int SW_RESTORE = 9;

    private delegate void WinEventDelegate(
        IntPtr hWinEventHook,
        uint eventType,
        IntPtr hwnd,
        int idObject,
        int idChild,
        uint dwEventThread,
        uint dwmsEventTime);

    [DllImport("user32.dll")]
    private static extern IntPtr SetWinEventHook(
        uint eventMin,
        uint eventMax,
        IntPtr hmodWinEventProc,
        WinEventDelegate lpfnWinEventProc,
        uint idProcess,
        uint idThread,
        uint dwFlags);

    [DllImport("user32.dll")]
    private static extern bool UnhookWinEvent(IntPtr hWinEventHook);

    [DllImport("user32.dll")]
    private static extern IntPtr GetForegroundWindow();

    [DllImport("user32.dll")]
    private static extern uint GetWindowThreadProcessId(IntPtr hWnd, out uint lpdwProcessId);

    [DllImport("user32.dll")]
    private static extern bool ShowWindow(IntPtr hWnd, int nCmdShow);

    [DllImport("user32.dll")]
    private static extern bool SetForegroundWindow(IntPtr hWnd);

    [DllImport("user32.dll")]
    private static extern bool IsIconic(IntPtr hWnd);

    private readonly WinEventDelegate _hookDelegate;
    private readonly DispatcherTimer _fallbackTimer;
    private IntPtr _hookHandle;
    private bool _disposed;

    public event Action<string, IntPtr>? ForegroundProcessChanged;
    public event Action? WindowsSessionLocked;

    public bool IsRunning { get; private set; }

    public ForegroundAppMonitor()
    {
        _hookDelegate = OnWinEvent;
        _fallbackTimer = new DispatcherTimer { Interval = TimeSpan.FromMilliseconds(600) };
        _fallbackTimer.Tick += (_, _) => InspectWindow(GetForegroundWindow());
    }

    public void Start()
    {
        if (IsRunning || _disposed) return;

        _hookHandle = SetWinEventHook(
            EVENT_SYSTEM_FOREGROUND,
            EVENT_SYSTEM_FOREGROUND,
            IntPtr.Zero,
            _hookDelegate,
            0,
            0,
            WINEVENT_OUTOFCONTEXT | WINEVENT_SKIPOWNPROCESS);

        SystemEvents.SessionSwitch += OnSessionSwitch;
        _fallbackTimer.Start();
        IsRunning = true;
    }

    public void Stop()
    {
        if (!IsRunning) return;

        _fallbackTimer.Stop();
        SystemEvents.SessionSwitch -= OnSessionSwitch;

        if (_hookHandle != IntPtr.Zero)
        {
            UnhookWinEvent(_hookHandle);
            _hookHandle = IntPtr.Zero;
        }
        IsRunning = false;
    }

    private void OnWinEvent(
        IntPtr hWinEventHook,
        uint eventType,
        IntPtr hwnd,
        int idObject,
        int idChild,
        uint dwEventThread,
        uint dwmsEventTime)
    {
        if (eventType != EVENT_SYSTEM_FOREGROUND || hwnd == IntPtr.Zero) return;
        InspectWindow(hwnd);
    }

    private void InspectWindow(IntPtr hwnd)
    {
        if (hwnd == IntPtr.Zero) return;

        try
        {
            GetWindowThreadProcessId(hwnd, out var pid);
            if (pid == 0 || pid == (uint)Environment.ProcessId) return;

            using var proc = Process.GetProcessById((int)pid);
            var procName = proc.ProcessName;
            if (string.IsNullOrWhiteSpace(procName)) return;

            // Ignore transient shell/lock hosts so we never trap the user
            if (procName.Equals("LockApp", StringComparison.OrdinalIgnoreCase) ||
                procName.Equals("ShellExperienceHost", StringComparison.OrdinalIgnoreCase) ||
                procName.Equals("StartMenuExperienceHost", StringComparison.OrdinalIgnoreCase) ||
                procName.Equals("SearchHost", StringComparison.OrdinalIgnoreCase) ||
                procName.Equals("dwm", StringComparison.OrdinalIgnoreCase))
            {
                return;
            }

            ForegroundProcessChanged?.Invoke(procName, hwnd);
        }
        catch
        {
            // Process may have exited between hook firing and inspection
        }
    }

    private void OnSessionSwitch(object sender, SessionSwitchEventArgs e)
    {
        if (e.Reason == SessionSwitchReason.SessionLock)
        {
            WindowsSessionLocked?.Invoke();
        }
    }

    public static void MinimizeWindow(IntPtr hwnd)
    {
        if (hwnd != IntPtr.Zero)
            ShowWindow(hwnd, SW_MINIMIZE);
    }

    public static void RestoreAndFocusWindow(IntPtr hwnd)
    {
        if (hwnd == IntPtr.Zero) return;
        if (IsIconic(hwnd))
            ShowWindow(hwnd, SW_RESTORE);
        SetForegroundWindow(hwnd);
    }

    public void Dispose()
    {
        if (_disposed) return;
        _disposed = true;
        Stop();
    }
}
