using System.IO;
using System.Runtime.InteropServices;
using System.Windows;
using System.Windows.Interop;
using System.Windows.Media;
using System.Windows.Media.Imaging;
using AsAppLock.Windows.Models;
using Microsoft.Win32;

namespace AsAppLock.Windows.Services;

/// <summary>
/// Discovers real installed Windows desktop applications from the Registry
/// and Start Menu directories, extracting native shell icons via SHGetFileInfo.
/// </summary>
public static class WindowsAppScanner
{
    private const uint SHGFI_ICON = 0x000000100;
    private const uint SHGFI_LARGEICON = 0x000000000;

    [StructLayout(LayoutKind.Sequential, CharSet = CharSet.Unicode)]
    private struct SHFILEINFO
    {
        public IntPtr hIcon;
        public int iIcon;
        public uint dwAttributes;
        [MarshalAs(UnmanagedType.ByValTStr, SizeConst = 260)]
        public string szDisplayName;
        [MarshalAs(UnmanagedType.ByValTStr, SizeConst = 80)]
        public string szTypeName;
    }

    [DllImport("shell32.dll", CharSet = CharSet.Unicode)]
    private static extern IntPtr SHGetFileInfo(
        string pszPath,
        uint dwFileAttributes,
        ref SHFILEINFO psfi,
        uint cbFileInfo,
        uint uFlags);

    [DllImport("user32.dll", SetLastError = true)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static extern bool DestroyIcon(IntPtr hIcon);

    private static readonly string[] SkipTokens =
    [
        "uninst", "update", "crashpad", "helper", "redistributable", "setup", "driver", "runtime"
    ];

    public static List<WindowsAppInfo> ScanInstalledApps()
    {
        var results = new Dictionary<string, WindowsAppInfo>(StringComparer.OrdinalIgnoreCase);

        // 1. Scan well-known built-in Windows apps so the dashboard always feels rich
        AddKnownApp(results, "Notepad", Path.Combine(Environment.SystemDirectory, "notepad.exe"), "Microsoft Corporation", "Utilities");
        AddKnownApp(results, "File Explorer", Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.Windows), "explorer.exe"), "Microsoft Corporation", "System");
        AddKnownApp(results, "Calculator", Path.Combine(Environment.SystemDirectory, "calc.exe"), "Microsoft Corporation", "Utilities");
        AddKnownApp(results, "Paint", Path.Combine(Environment.SystemDirectory, "mspaint.exe"), "Microsoft Corporation", "Creativity");
        AddKnownApp(results, "Command Prompt", Path.Combine(Environment.SystemDirectory, "cmd.exe"), "Microsoft Corporation", "Developer");
        AddKnownApp(results, "Windows PowerShell", Path.Combine(Environment.SystemDirectory, @"WindowsPowerShell\v1.0\powershell.exe"), "Microsoft Corporation", "Developer");
        AddKnownApp(results, "Task Manager", Path.Combine(Environment.SystemDirectory, "Taskmgr.exe"), "Microsoft Corporation", "System");
        AddKnownApp(results, "Snipping Tool", Path.Combine(Environment.SystemDirectory, "SnippingTool.exe"), "Microsoft Corporation", "Utilities");

        // 2. Scan Uninstall registry keys (HKLM, HKLM WOW6432Node, HKCU)
        ScanUninstallKey(Registry.LocalMachine, @"SOFTWARE\Microsoft\Windows\CurrentVersion\Uninstall", results);
        ScanUninstallKey(Registry.LocalMachine, @"SOFTWARE\WOW6432Node\Microsoft\Windows\CurrentVersion\Uninstall", results);
        ScanUninstallKey(Registry.CurrentUser, @"SOFTWARE\Microsoft\Windows\CurrentVersion\Uninstall", results);

        // Sort alphabetically, putting popular apps first if protected later
        return results.Values
            .OrderBy(a => a.Name, StringComparer.OrdinalIgnoreCase)
            .Take(80)
            .ToList();
    }

    private static void AddKnownApp(
        Dictionary<string, WindowsAppInfo> results,
        string name,
        string path,
        string publisher,
        string category)
    {
        if (!File.Exists(path)) return;
        var key = Path.GetFileNameWithoutExtension(path);
        if (results.ContainsKey(key)) return;

        results[key] = new WindowsAppInfo
        {
            Name = name,
            ExecutablePath = path,
            ProcessName = key,
            Publisher = publisher,
            Category = category,
            Icon = ExtractShellIcon(path)
        };
    }

    private static void ScanUninstallKey(RegistryKey root, string subKeyPath, Dictionary<string, WindowsAppInfo> results)
    {
        try
        {
            using var baseKey = root.OpenSubKey(subKeyPath);
            if (baseKey == null) return;

            foreach (var subKeyName in baseKey.GetSubKeyNames())
            {
                try
                {
                    using var appKey = baseKey.OpenSubKey(subKeyName);
                    if (appKey == null) continue;

                    var displayName = appKey.GetValue("DisplayName")?.ToString()?.Trim();
                    if (string.IsNullOrWhiteSpace(displayName) || displayName.Length < 2) continue;
                    if (SkipTokens.Any(t => displayName.Contains(t, StringComparison.OrdinalIgnoreCase))) continue;

                    var systemComponent = appKey.GetValue("SystemComponent");
                    if (systemComponent is int sc && sc == 1) continue;

                    var publisher = appKey.GetValue("Publisher")?.ToString()?.Trim();
                    var displayIcon = appKey.GetValue("DisplayIcon")?.ToString()?.Trim();
                    var installLocation = appKey.GetValue("InstallLocation")?.ToString()?.Trim();

                    var exePath = ResolveExecutablePath(displayIcon, installLocation);
                    if (string.IsNullOrWhiteSpace(exePath) || !File.Exists(exePath)) continue;

                    var procName = Path.GetFileNameWithoutExtension(exePath);
                    if (string.IsNullOrWhiteSpace(procName)) continue;
                    if (SkipTokens.Any(t => procName.Contains(t, StringComparison.OrdinalIgnoreCase))) continue;
                    if (procName.Equals("AsAppLock.Windows", StringComparison.OrdinalIgnoreCase)) continue;
                    if (results.ContainsKey(procName)) continue;

                    results[procName] = new WindowsAppInfo
                    {
                        Name = CleanDisplayName(displayName),
                        ExecutablePath = exePath,
                        ProcessName = procName,
                        Publisher = string.IsNullOrWhiteSpace(publisher) ? "Desktop Application" : publisher,
                        Category = InferCategory(displayName),
                        Icon = ExtractShellIcon(exePath)
                    };
                }
                catch
                {
                    // Skip unreadable registry entries cleanly
                }
            }
        }
        catch
        {
            // Skip inaccessible registry hive cleanly
        }
    }

    private static string? ResolveExecutablePath(string? displayIcon, string? installLocation)
    {
        if (!string.IsNullOrWhiteSpace(displayIcon))
        {
            var cleaned = displayIcon.Split(',')[0].Trim().Trim('"');
            if (cleaned.EndsWith(".exe", StringComparison.OrdinalIgnoreCase) && File.Exists(cleaned))
                return cleaned;
        }

        if (!string.IsNullOrWhiteSpace(installLocation) && Directory.Exists(installLocation))
        {
            try
            {
                var candidate = Directory.EnumerateFiles(installLocation, "*.exe", SearchOption.TopDirectoryOnly)
                    .FirstOrDefault(f =>
                    {
                        var n = Path.GetFileNameWithoutExtension(f);
                        return !SkipTokens.Any(t => n.Contains(t, StringComparison.OrdinalIgnoreCase));
                    });
                if (candidate != null) return candidate;
            }
            catch
            {
                // Ignore restricted directories
            }
        }

        return null;
    }

    private static string CleanDisplayName(string name)
    {
        var idx = name.IndexOf(" (64-bit)", StringComparison.OrdinalIgnoreCase);
        if (idx > 0) name = name[..idx];
        idx = name.IndexOf(" (x64)", StringComparison.OrdinalIgnoreCase);
        if (idx > 0) name = name[..idx];
        return name.Trim();
    }

    private static string InferCategory(string name)
    {
        var lower = name.ToLowerInvariant();
        if (lower.Contains("chrome") || lower.Contains("edge") || lower.Contains("firefox") || lower.Contains("brave"))
            return "Browser";
        if (lower.Contains("code") || lower.Contains("studio") || lower.Contains("git") || lower.Contains("terminal") || lower.Contains("python") || lower.Contains("node"))
            return "Developer";
        if (lower.Contains("discord") || lower.Contains("slack") || lower.Contains("teams") || lower.Contains("zoom") || lower.Contains("whatsapp") || lower.Contains("telegram"))
            return "Communication";
        if (lower.Contains("spotify") || lower.Contains("vlc") || lower.Contains("media") || lower.Contains("music") || lower.Contains("steam"))
            return "Media & Games";
        if (lower.Contains("word") || lower.Contains("excel") || lower.Contains("notion") || lower.Contains("acrobat") || lower.Contains("pdf") || lower.Contains("office"))
            return "Productivity";
        return "Desktop App";
    }

    private static ImageSource? ExtractShellIcon(string exePath)
    {
        try
        {
            var shinfo = new SHFILEINFO();
            var result = SHGetFileInfo(
                exePath,
                0,
                ref shinfo,
                (uint)Marshal.SizeOf(shinfo),
                SHGFI_ICON | SHGFI_LARGEICON);

            if (result == IntPtr.Zero || shinfo.hIcon == IntPtr.Zero) return null;

            try
            {
                var source = Imaging.CreateBitmapSourceFromHIcon(
                    shinfo.hIcon,
                    Int32Rect.Empty,
                    BitmapSizeOptions.FromWidthAndHeight(48, 48));
                source.Freeze();
                return source;
            }
            finally
            {
                DestroyIcon(shinfo.hIcon);
            }
        }
        catch
        {
            return null;
        }
    }
}
