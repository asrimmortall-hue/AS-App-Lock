using System.Collections.Concurrent;

namespace AsAppLock.Windows.Security;

/// <summary>
/// Thread-safe session manager mirroring Android AppLockSessionManager.
/// Prevents repeated authentication prompts while an authorized app session stays active
/// and accurately re-locks based on Auto-Lock timing or Windows session lock (Win+L).
/// </summary>
public sealed class SessionManager
{
    private readonly Func<DateTimeOffset> _clock;
    private readonly ConcurrentDictionary<string, DateTimeOffset> _unlockedAt = new(StringComparer.OrdinalIgnoreCase);
    private readonly ConcurrentDictionary<string, DateTimeOffset> _backgroundedAt = new(StringComparer.OrdinalIgnoreCase);
    private readonly object _stateLock = new();

    private string? _currentProcess;
    private string? _showingLockForProcess;
    private DateTimeOffset _lastLockShownAt = DateTimeOffset.MinValue;

    private static readonly TimeSpan DuplicateGuard = TimeSpan.FromMilliseconds(1500);

    public SessionManager(Func<DateTimeOffset>? clock = null)
    {
        _clock = clock ?? (() => DateTimeOffset.UtcNow);
    }

    public bool IsSelfAppUnlocked { get; private set; }

    public void MarkSelfAppUnlocked(bool unlocked) => IsSelfAppUnlocked = unlocked;

    public void MarkAppUnlocked(string processName)
    {
        lock (_stateLock)
        {
            _unlockedAt[processName] = _clock();
            _backgroundedAt.TryRemove(processName, out _);
            _showingLockForProcess = null;
            _currentProcess = processName;
        }
    }

    public void MarkLockShowing(string processName)
    {
        lock (_stateLock)
        {
            _showingLockForProcess = processName;
            _lastLockShownAt = _clock();
        }
    }

    public void MarkLockDismissed()
    {
        lock (_stateLock)
        {
            _showingLockForProcess = null;
        }
    }

    public bool OnForegroundProcessChanged(
        string newProcess,
        bool isProtected,
        string autoLockTiming,
        string ownProcessName)
    {
        if (string.IsNullOrWhiteSpace(newProcess)) return false;
        if (newProcess.Equals(ownProcessName, StringComparison.OrdinalIgnoreCase)) return false;

        lock (_stateLock)
        {
            var now = _clock();
            var prev = _currentProcess;

            if (prev != null && !prev.Equals(newProcess, StringComparison.OrdinalIgnoreCase))
            {
                if (autoLockTiming.Equals("Immediately", StringComparison.OrdinalIgnoreCase))
                {
                    _unlockedAt.TryRemove(prev, out _);
                    _backgroundedAt.TryRemove(prev, out _);
                }
                else if (_unlockedAt.ContainsKey(prev))
                {
                    _backgroundedAt[prev] = now;
                }
            }

            _currentProcess = newProcess;

            if (!isProtected) return false;

            if (_showingLockForProcess != null &&
                _showingLockForProcess.Equals(newProcess, StringComparison.OrdinalIgnoreCase) &&
                (now - _lastLockShownAt) < DuplicateGuard)
            {
                return false;
            }

            return ShouldRequireAuth(newProcess, autoLockTiming, now);
        }
    }

    private bool ShouldRequireAuth(string processName, string autoLockTiming, DateTimeOffset now)
    {
        if (!_unlockedAt.ContainsKey(processName)) return true;

        var grace = autoLockTiming switch
        {
            "After 1 minute" => TimeSpan.FromMinutes(1),
            "After 5 minutes" => TimeSpan.FromMinutes(5),
            "After 30 minutes" => TimeSpan.FromMinutes(30),
            "When Windows locks" => TimeSpan.MaxValue,
            _ => TimeSpan.Zero
        };

        if (grace == TimeSpan.MaxValue) return false;

        if (grace == TimeSpan.Zero)
        {
            return !string.Equals(_currentProcess, processName, StringComparison.OrdinalIgnoreCase);
        }

        if (!_backgroundedAt.TryGetValue(processName, out var leftAt))
            return false;

        if ((now - leftAt) >= grace)
        {
            _unlockedAt.TryRemove(processName, out _);
            _backgroundedAt.TryRemove(processName, out _);
            return true;
        }

        return false;
    }

    public void OnWindowsSessionLocked()
    {
        lock (_stateLock)
        {
            _unlockedAt.Clear();
            _backgroundedAt.Clear();
            _currentProcess = null;
            _showingLockForProcess = null;
            IsSelfAppUnlocked = false;
        }
    }

    public void ClearSession(string processName)
    {
        lock (_stateLock)
        {
            _unlockedAt.TryRemove(processName, out _);
            _backgroundedAt.TryRemove(processName, out _);
            if (string.Equals(_showingLockForProcess, processName, StringComparison.OrdinalIgnoreCase))
                _showingLockForProcess = null;
            if (string.Equals(_currentProcess, processName, StringComparison.OrdinalIgnoreCase))
                _currentProcess = null;
        }
    }

    public void ResetCurrentProcess()
    {
        lock (_stateLock)
        {
            _currentProcess = null;
            _showingLockForProcess = null;
        }
    }

    public void ClearAll() => OnWindowsSessionLocked();
}
