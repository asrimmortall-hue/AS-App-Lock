using Windows.Security.Credentials.UI;

namespace AsAppLock.Windows.Security;

/// <summary>
/// Integrates native Windows Hello authentication (fingerprint, face recognition,
/// or device PIN) via WinRT UserConsentVerifier on Windows 10 and Windows 11.
/// </summary>
public static class WindowsHelloHelper
{
    public static async Task<(bool IsAvailable, string StatusMessage)> CheckAvailabilityAsync()
    {
        try
        {
            var availability = await UserConsentVerifier.CheckAvailabilityAsync();
            return availability switch
            {
                UserConsentVerifierAvailability.Available => (true, "Windows Hello ready"),
                UserConsentVerifierAvailability.DeviceNotPresent => (false, "No Windows Hello hardware detected"),
                UserConsentVerifierAvailability.NotConfiguredForUser => (false, "Windows Hello is not set up in Windows Settings"),
                UserConsentVerifierAvailability.DisabledByPolicy => (false, "Windows Hello disabled by system policy"),
                UserConsentVerifierAvailability.DeviceBusy => (false, "Windows Hello sensor is currently busy"),
                _ => (false, "Windows Hello unavailable")
            };
        }
        catch (Exception ex)
        {
            return (false, $"Windows Hello check failed: {ex.Message}");
        }
    }

    public static async Task<(bool Verified, string Message)> RequestVerificationAsync(string appName)
    {
        try
        {
            var result = await UserConsentVerifier.RequestVerificationAsync(
                $"AS App Lock: Verify your identity to unlock {appName}");

            return result switch
            {
                UserConsentVerificationResult.Verified => (true, "Verified with Windows Hello"),
                UserConsentVerificationResult.Canceled => (false, "Windows Hello prompt canceled"),
                UserConsentVerificationResult.RetriesExhausted => (false, "Too many failed Windows Hello attempts"),
                UserConsentVerificationResult.DeviceNotPresent => (false, "No Windows Hello device available"),
                UserConsentVerificationResult.NotConfiguredForUser => (false, "Windows Hello not configured on this account"),
                UserConsentVerificationResult.DisabledByPolicy => (false, "Windows Hello disabled by policy"),
                _ => (false, "Windows Hello verification failed")
            };
        }
        catch (Exception ex)
        {
            return (false, $"Windows Hello error: {ex.Message}");
        }
    }
}
