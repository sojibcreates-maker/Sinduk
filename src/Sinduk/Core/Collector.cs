using System.IO.Pipes;
using System.Security.Cryptography;
using System.Text;

namespace Sinduk.Core;

/// <summary>
/// Explorer starts one process per selected file for classic context-menu verbs.
/// The first process becomes the collector; later ones hand over their paths through a named pipe and exit,
/// so "Add to archive" on 20 selected files produces one archive.
/// </summary>
public static class Collector
{
    static string Name(string key)
    {
        var h = Convert.ToHexString(SHA1.HashData(Encoding.UTF8.GetBytes(key + "|" + Environment.UserName)))[..16];
        return "Sinduk.Collect." + h;
    }

    /// <summary>Returns the full list of paths if this process should do the work, or null if it handed its paths to another process.</summary>
    public static async Task<List<string>?> CollectAsync(string key, List<string> myPaths)
    {
        var name = Name(key);
        var mutex = new Mutex(true, name, out bool created);
        if (!created)
        {
            try
            {
                using var client = new NamedPipeClientStream(".", name, PipeDirection.Out);
                await client.ConnectAsync(1500);
                var bytes = Encoding.UTF8.GetBytes(string.Join("\n", myPaths));
                await client.WriteAsync(bytes);
                await client.FlushAsync();
                return null;
            }
            catch
            {
                return myPaths; // collector already finished: do the work ourselves
            }
        }

        var all = new List<string>(myPaths);
        var deadline = DateTime.UtcNow.AddMilliseconds(450);
        var hardStop = DateTime.UtcNow.AddSeconds(4);
        while (DateTime.UtcNow < deadline && DateTime.UtcNow < hardStop)
        {
            using var server = new NamedPipeServerStream(name, PipeDirection.In, 1, PipeTransmissionMode.Byte, PipeOptions.Asynchronous);
            using var cts = new CancellationTokenSource(deadline - DateTime.UtcNow);
            try
            {
                await server.WaitForConnectionAsync(cts.Token);
                using var ms = new MemoryStream();
                await server.CopyToAsync(ms);
                foreach (var p in Encoding.UTF8.GetString(ms.ToArray()).Split('\n', StringSplitOptions.RemoveEmptyEntries))
                    if (!all.Contains(p, StringComparer.OrdinalIgnoreCase)) all.Add(p);
                deadline = DateTime.UtcNow.AddMilliseconds(350);
            }
            catch (OperationCanceledException) { break; }
            catch { break; }
        }
        // keep the mutex until the process exits so late arrivals queue behind us
        GC.KeepAlive(mutex);
        _keep = mutex;
        return all;
    }

    static Mutex? _keep;
}
