using System.Security.Cryptography;
using System.Text;

namespace AsAppLock.Windows.Security;

/// <summary>
/// Cryptographic helper matching the Android AS App Lock security model:
/// - PBKDF2-SHA256 with 120,000 iterations and a unique 16-byte random salt per secret.
/// - Constant-time verification (CryptographicOperations.FixedTimeEquals).
/// - Never stores or logs plaintext PINs, passwords, or recovery codes.
/// </summary>
public static class PinCrypto
{
    private const int Iterations = 120_000;
    private const int SaltBytes = 16;
    private const int HashBytes = 32;
    private const string RecoveryAlphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    public sealed record HashedSecret(string HashBase64, string SaltBase64);

    public static HashedSecret HashSecret(string raw)
    {
        var salt = RandomNumberGenerator.GetBytes(SaltBytes);
        var hash = Rfc2898DeriveBytes.Pbkdf2(
            Encoding.UTF8.GetBytes(raw),
            salt,
            Iterations,
            HashAlgorithmName.SHA256,
            HashBytes);

        return new HashedSecret(
            Convert.ToBase64String(hash),
            Convert.ToBase64String(salt));
    }

    public static bool VerifySecret(string raw, string expectedHashBase64, string saltBase64)
    {
        if (string.IsNullOrEmpty(raw) ||
            string.IsNullOrEmpty(expectedHashBase64) ||
            string.IsNullOrEmpty(saltBase64))
        {
            return false;
        }

        try
        {
            var expected = Convert.FromBase64String(expectedHashBase64);
            var salt = Convert.FromBase64String(saltBase64);
            var actual = Rfc2898DeriveBytes.Pbkdf2(
                Encoding.UTF8.GetBytes(raw),
                salt,
                Iterations,
                HashAlgorithmName.SHA256,
                expected.Length);

            return CryptographicOperations.FixedTimeEquals(expected, actual);
        }
        catch (FormatException)
        {
            return false;
        }
    }

    public static string GenerateRecoveryCode()
    {
        Span<char> chars = stackalloc char[8];
        for (var i = 0; i < 8; i++)
        {
            chars[i] = RecoveryAlphabet[RandomNumberGenerator.GetInt32(RecoveryAlphabet.Length)];
        }
        return $"{new string(chars[..4])}-{new string(chars[4..])}";
    }

    public static string NormalizeRecoveryCode(string input) =>
        input.Trim().ToUpperInvariant().Replace("-", "").Replace(" ", "");
}
