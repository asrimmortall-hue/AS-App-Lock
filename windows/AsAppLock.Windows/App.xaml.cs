using System.Windows;

namespace AsAppLock.Windows;

public partial class App : Application
{
    private const string MutexName = @"Local\ASAppLock_Windows_SingleInstance";
    private const string ShowEventName = @"Local\ASAppLock_Windows_ShowRequest";

    private Mutex? _instanceMutex;
    private EventWaitHandle? _showEvent;
    private RegisteredWaitHandle? _waitHandle;

    protected override void OnStartup(StartupEventArgs e)
    {
        _instanceMutex = new Mutex(initiallyOwned: true, MutexName, out var isFirstInstance);
        if (!isFirstInstance)
        {
            // Signal the already-running instance to surface its dashboard (no duplicate state conflicts)
            try
            {
                using var existingEvent = EventWaitHandle.OpenExisting(ShowEventName);
                existingEvent.Set();
            }
            catch
            {
                // Existing instance may still be initializing
            }
            Shutdown();
            return;
        }

        _showEvent = new EventWaitHandle(initialState: false, EventResetMode.AutoReset, ShowEventName);
        _waitHandle = ThreadPool.RegisterWaitForSingleObject(
            _showEvent,
            (_, _) =>
            {
                Dispatcher.BeginInvoke(() =>
                {
                    if (MainWindow is MainWindow mw)
                        mw.BringToFrontFromSecondLaunch();
                });
            },
            null,
            Timeout.Infinite,
            executeOnlyOnce: false);

        base.OnStartup(e);
    }

    protected override void OnExit(ExitEventArgs e)
    {
        _waitHandle?.Unregister(null);
        _showEvent?.Dispose();
        if (_instanceMutex != null)
        {
            try { _instanceMutex.ReleaseMutex(); } catch { /* ignore */ }
            _instanceMutex.Dispose();
        }
        base.OnExit(e);
    }
}
