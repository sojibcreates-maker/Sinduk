using System.Text;

namespace Sinduk.Core;

/// <summary>Reads/writes the archive comment stored in the ZIP End Of Central Directory record.</summary>
public static class ZipComment
{
    static long FindEocd(FileStream fs, out byte[] tail, out long tailStart)
    {
        int max = (int)Math.Min(fs.Length, 22 + 65535);
        tailStart = fs.Length - max;
        tail = new byte[max];
        fs.Seek(tailStart, SeekOrigin.Begin);
        fs.ReadExactly(tail, 0, max);
        for (int i = max - 22; i >= 0; i--)
            if (tail[i] == 0x50 && tail[i + 1] == 0x4B && tail[i + 2] == 0x05 && tail[i + 3] == 0x06)
                return tailStart + i;
        return -1;
    }

    public static void Write(string zipPath, string comment)
    {
        var bytes = Encoding.UTF8.GetBytes(comment.Replace("\r\n", "\n").Replace("\n", "\r\n"));
        if (bytes.Length > 65535) bytes = bytes[..65535];
        using var fs = new FileStream(zipPath, FileMode.Open, FileAccess.ReadWrite);
        var eocd = FindEocd(fs, out _, out _);
        if (eocd < 0) throw new InvalidDataException("End of central directory not found");
        fs.Seek(eocd + 20, SeekOrigin.Begin);
        fs.WriteByte((byte)(bytes.Length & 0xFF));
        fs.WriteByte((byte)(bytes.Length >> 8));
        fs.Write(bytes);
        fs.SetLength(eocd + 22 + bytes.Length);
    }

    public static string Read(string zipPath)
    {
        try
        {
            using var fs = new FileStream(zipPath, FileMode.Open, FileAccess.Read, FileShare.ReadWrite);
            var eocd = FindEocd(fs, out var tail, out var start);
            if (eocd < 0) return "";
            int off = (int)(eocd - start);
            int len = tail[off + 20] | (tail[off + 21] << 8);
            len = Math.Min(len, tail.Length - off - 22);
            return len <= 0 ? "" : Encoding.UTF8.GetString(tail, off + 22, len);
        }
        catch { return ""; }
    }
}
