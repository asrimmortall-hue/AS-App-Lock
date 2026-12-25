using System.IO;
using System.Runtime.InteropServices;
using System.Text;

namespace AsAppLock.Windows.Security;

/// <summary>
/// Secure Windows storage backed by:
/// 1. Native Windows DPAPI (crypt32.dll CryptProtectData / CryptUnprotectData, CurrentUser scope)
///    for encrypted local files (settings, protected app list, activity log).
/// 2. Windows Credential Manager (advapi32.dll CredWriteW / CredReadW / CredDeleteW)
///    for storing salted PBKDF2 hashes of PIN, master password, and recovery key.
/// </summary>
public static class DpapiSecureStore
{
    private const int CRYPTPROTECT_UI_FORBIDDEN = 0x1;
    private const uint CRED_TYPE_GENERIC = 1;
    private const uint CRED_PERSIST_LOCAL_MACHINE = 2;

    [StructLayout(LayoutKind.Sequential, CharSet = CharSet.Unicode)]
    private struct DATA_BLOB
    {
        public int cbData;
        public IntPtr pbData;
    }

    [StructLayout(LayoutKind.Sequential, CharSet = CharSet.Unicode)]
    private struct CREDENTIAL
    {
        public uint Flags;
        public uint Type;
        public string TargetName;
        public string Comment;
        public System.Runtime.InteropServices.ComTypes.FILETIME LastWritten;
        public uint CredentialBlobSize;
        public IntPtr CredentialBlob;
        public uint Persist;
        public uint AttributeCount;
        public IntPtr Attributes;
        public string TargetAlias;
        public string UserName;
    }

    [DllImport("crypt32.dll", SetLastError = true, CharSet = CharSet.Unicode)]
    private static extern bool CryptProtectData(
        ref DATA_BLOB pDataIn,
        string szDataDescr,
        IntPtr pOptionalEntropy,
        IntPtr pvReserved,
        IntPtr pPromptStruct,
        int dwFlags,
        out DATA_BLOB pDataOut);

    [DllImport("crypt32.dll", SetLastError = true, CharSet = CharSet.Unicode)]
    private static extern bool CryptUnprotectData(
        ref DATA_BLOB pDataIn,
        IntPtr ppszDataDescr,
        IntPtr pOptionalEntropy,
        IntPtr pvReserved,
        IntPtr pPromptStruct,
        int dwFlags,
        out DATA_BLOB pDataOut);

    [DllImport("kernel32.dll")]
    private static extern IntPtr LocalFree(IntPtr hMem);

    [DllImport("advapi32.dll", SetLastError = true, CharSet = CharSet.Unicode)]
    private static extern bool CredWriteW(ref CREDENTIAL userCredential, uint flags);

    [DllImport("advapi32.dll", SetLastError = true, CharSet = CharSet.Unicode)]
    private static extern bool CredReadW(string target, uint type, uint flags, out IntPtr credentialPtr);

    [DllImport("advapi32.dll", SetLastError = true, CharSet = CharSet.Unicode)]
    private static extern bool CredDeleteW(string target, uint type, uint flags);

    [DllImport("advapi32.dll")]
    private static extern void CredFree(IntPtr cred);

    public static byte[] ProtectBytes(byte[] plainBytes)
    {
        var inputHandle = GCHandle.Alloc(plainBytes, GCHandleType.Pinned);
        try
        {
            var dataIn = new DATA_BLOB
            {
                cbData = plainBytes.Length,
                pbData = inputHandle.AddrOfPinnedObject()
            };

            if (!CryptProtectData(
                ref dataIn,
                "AS App Lock Encrypted Data",
                IntPtr.Zero,
                IntPtr.Zero,
                IntPtr.Zero,
                CRYPTPROTECT_UI_FORBIDDEN,
                out var dataOut))
            {
                throw new InvalidOperationException($"DPAPI CryptProtectData failed (error {Marshal.GetLastWin32Error()}).");
            }

            try
            {
                var result = new byte[dataOut.cbData];
                Marshal.Copy(dataOut.pbData, result, 0, dataOut.cbData);
                return result;
            }
            finally
            {
                LocalFree(dataOut.pbData);
            }
        }
        finally
        {
            inputHandle.Free();
        }
    }

    public static byte[] UnprotectBytes(byte[] encryptedBytes)
    {
        var inputHandle = GCHandle.Alloc(encryptedBytes, GCHandleType.Pinned);
        try
        {
            var dataIn = new DATA_BLOB
            {
                cbData = encryptedBytes.Length,
                pbData = inputHandle.AddrOfPinnedObject()
            };

            if (!CryptUnprotectData(
                ref dataIn,
                IntPtr.Zero,
                IntPtr.Zero,
                IntPtr.Zero,
                IntPtr.Zero,
                CRYPTPROTECT_UI_FORBIDDEN,
                out var dataOut))
            {
                throw new InvalidOperationException($"DPAPI CryptUnprotectData failed (error {Marshal.GetLastWin32Error()}).");
            }

            try
            {
                var result = new byte[dataOut.cbData];
                Marshal.Copy(dataOut.pbData, result, 0, dataOut.cbData);
                return result;
            }
            finally
            {
                LocalFree(dataOut.pbData);
            }
        }
        finally
        {
            inputHandle.Free();
        }
    }

    public static void WriteProtectedFile(string path, string utf8Content)
    {
        var dir = Path.GetDirectoryName(path);
        if (!string.IsNullOrEmpty(dir))
            Directory.CreateDirectory(dir);

        var encrypted = ProtectBytes(Encoding.UTF8.GetBytes(utf8Content));
        var tempPath = $"{path}.tmp";
        using (var fs = new FileStream(tempPath, FileMode.Create, FileAccess.Write, FileShare.None))
        {
            fs.Write(encrypted, 0, encrypted.Length);
            fs.Flush(flushToDisk: true);
        }
        File.Move(tempPath, path, overwrite: true);
    }

    public static string? ReadProtectedFile(string path)
    {
        if (!File.Exists(path)) return null;
        try
        {
            var encrypted = File.ReadAllBytes(path);
            var plain = UnprotectBytes(encrypted);
            return Encoding.UTF8.GetString(plain);
        }
        catch
        {
            return null;
        }
    }

    public static bool SaveCredential(string targetName, string secretValue)
    {
        var bytes = Encoding.UTF8.GetBytes(secretValue);
        var blobPtr = Marshal.AllocCoTaskMem(bytes.Length);
        try
        {
            Marshal.Copy(bytes, 0, blobPtr, bytes.Length);
            var credential = new CREDENTIAL
            {
                Type = CRED_TYPE_GENERIC,
                TargetName = targetName,
                Comment = "AS App Lock encrypted credential hash",
                CredentialBlobSize = (uint)bytes.Length,
                CredentialBlob = blobPtr,
                Persist = CRED_PERSIST_LOCAL_MACHINE,
                UserName = Environment.UserName
            };
            return CredWriteW(ref credential, 0);
        }
        finally
        {
            Array.Clear(bytes, 0, bytes.Length);
            Marshal.FreeCoTaskMem(blobPtr);
        }
    }

    public static string? ReadCredential(string targetName)
    {
        if (!CredReadW(targetName, CRED_TYPE_GENERIC, 0, out var credPtr))
            return null;

        try
        {
            var cred = Marshal.PtrToStructure<CREDENTIAL>(credPtr);
            if (cred.CredentialBlobSize == 0 || cred.CredentialBlob == IntPtr.Zero)
                return null;

            var bytes = new byte[cred.CredentialBlobSize];
            Marshal.Copy(cred.CredentialBlob, bytes, 0, bytes.Length);
            return Encoding.UTF8.GetString(bytes);
        }
        finally
        {
            CredFree(credPtr);
        }
    }

    public static void DeleteCredential(string targetName)
    {
        CredDeleteW(targetName, CRED_TYPE_GENERIC, 0);
    }
}
