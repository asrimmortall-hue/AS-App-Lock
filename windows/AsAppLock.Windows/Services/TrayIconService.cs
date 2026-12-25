using System.Drawing;
using System.Drawing.Drawing2D;
using System.Windows.Forms;

namespace AsAppLock.Windows.Services;

/// <summary>
/// Manages the Windows System Tray NotifyIcon with a dynamically rendered
/// AS App Lock purple-to-blue shield icon, context menu, and balloon alerts.
/// </summary>
public sealed class TrayIconService : IDisposable
{
    private readonly NotifyIcon _notifyIcon;
    private readonly ToolStripMenuItem _pauseItem;
    private bool _disposed;

    public event Action? OpenRequested;
    public event Action? ToggleProtectionRequested;
    public event Action? LockNowRequested;
    public event Action? ExitRequested;

    public TrayIconService()
    {
        var menu = new ContextMenuStrip();
        menu.Items.Add("Open AS App Lock", null, (_, _) => OpenRequested?.Invoke());
        _pauseItem = new ToolStripMenuItem("Pause Protection", null, (_, _) => ToggleProtectionRequested?.Invoke());
        menu.Items.Add(_pauseItem);
        menu.Items.Add("Lock Dashboard Now", null, (_, _) => LockNowRequested?.Invoke());
        menu.Items.Add(new ToolStripSeparator());
        menu.Items.Add("Exit", null, (_, _) => ExitRequested?.Invoke());

        _notifyIcon = new NotifyIcon
        {
            Icon = CreateBrandShieldIcon(),
            Text = "AS App Lock — Active",
            ContextMenuStrip = menu,
            Visible = true
        };
        _notifyIcon.DoubleClick += (_, _) => OpenRequested?.Invoke();
    }

    public void UpdateProtectionStatus(bool isEnabled, int protectedCount)
    {
        _pauseItem.Text = isEnabled ? "Pause Protection" : "Resume Protection";
        var text = isEnabled
            ? $"AS App Lock — Protecting {protectedCount} app(s)"
            : "AS App Lock — Protection Paused";
        _notifyIcon.Text = text.Length > 63 ? text[..63] : text;
    }

    public void ShowAlert(string title, string message, ToolTipIcon icon = ToolTipIcon.Warning)
    {
        if (!_notifyIcon.Visible) return;
        _notifyIcon.ShowBalloonTip(3500, title, message, icon);
    }

    private static Icon CreateBrandShieldIcon()
    {
        using var bmp = new Bitmap(32, 32);
        using (var g = Graphics.FromImage(bmp))
        {
            g.SmoothingMode = SmoothingMode.AntiAlias;
            g.Clear(Color.Transparent);

            using var path = new GraphicsPath();
            path.AddPolygon(
            [
                new Point(16, 2),
                new Point(28, 7),
                new Point(27, 18),
                new Point(16, 30),
                new Point(5, 18),
                new Point(4, 7)
            ]);

            using var brush = new LinearGradientBrush(
                new Rectangle(0, 0, 32, 32),
                Color.FromArgb(124, 58, 237),
                Color.FromArgb(59, 130, 246),
                LinearGradientMode.ForwardDiagonal);
            g.FillPath(brush, path);

            using var lockBrush = new SolidBrush(Color.White);
            g.FillRectangle(lockBrush, 11, 15, 10, 8);
            using var pen = new Pen(Color.White, 2.4f);
            g.DrawArc(pen, 12, 9, 8, 9, 180, 180);
        }

        return Icon.FromHandle(bmp.GetHicon());
    }

    public void Dispose()
    {
        if (_disposed) return;
        _disposed = true;
        _notifyIcon.Visible = false;
        _notifyIcon.Dispose();
    }
}
