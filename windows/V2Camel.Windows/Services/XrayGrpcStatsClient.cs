using System.Buffers.Binary;
using System.Net;
using System.Net.Http.Headers;
using System.Text;

namespace V2Camel.Windows.Services;

public readonly record struct TrafficDelta(long ProxyUp, long ProxyDown, long DirectUp, long DirectDown, long Blocked);

/// <summary>
/// Zero-dependency HTTP/2 gRPC client for Xray-core's StatsService/QueryStats.
/// Avoids pulling heavy Grpc.Net.Client / Google.Protobuf packages to keep the app ultra-lightweight.
/// </summary>
public sealed class XrayGrpcStatsClient : IDisposable
{
    private readonly HttpClient _http;
    // gRPC framed protobuf: QueryStatsRequest { string pattern = ""; bool reset = true; }
    // Protobuf payload: field 2 (varint, tag 0x10) = 1 -> [0x10, 0x01] (2 bytes)
    // gRPC prefix: compressed=0 (1 byte), length=2 (4 bytes big-endian)
    private static readonly byte[] QueryResetFrame = [0x00, 0x00, 0x00, 0x00, 0x02, 0x10, 0x01];

    public XrayGrpcStatsClient()
    {
        var handler = new SocketsHttpHandler
        {
            EnableMultipleHttp2Connections = false,
            PooledConnectionIdleTimeout = TimeSpan.FromMinutes(2),
            ConnectTimeout = TimeSpan.FromSeconds(2)
        };
        _http = new HttpClient(handler)
        {
            Timeout = TimeSpan.FromSeconds(2)
        };
    }

    public async Task<TrafficDelta?> QueryAndResetAsync(int apiPort, CancellationToken ct)
    {
        try
        {
            using var req = new HttpRequestMessage(
                HttpMethod.Post,
                $"http://127.0.0.1:{apiPort}/xray.app.stats.command.StatsService/QueryStats")
            {
                Version = HttpVersion.Version20,
                VersionPolicy = HttpVersionPolicy.RequestVersionExact,
                Content = new ByteArrayContent(QueryResetFrame)
            };
            req.Content.Headers.ContentType = new MediaTypeHeaderValue("application/grpc");
            req.Headers.TryAddWithoutValidation("TE", "trailers");

            using var resp = await _http.SendAsync(req, ct).ConfigureAwait(false);
            if (!resp.IsSuccessStatusCode) return null;
            var raw = await resp.Content.ReadAsByteArrayAsync(ct).ConfigureAwait(false);
            if (raw.Length < 5) return new TrafficDelta(0, 0, 0, 0, 0);

            int msgLen = BinaryPrimitives.ReadInt32BigEndian(raw.AsSpan(1, 4));
            if (msgLen <= 0 || 5 + msgLen > raw.Length) return new TrafficDelta(0, 0, 0, 0, 0);

            return ParseQueryStatsResponse(raw.AsSpan(5, msgLen));
        }
        catch
        {
            return null;
        }
    }

    private static TrafficDelta ParseQueryStatsResponse(ReadOnlySpan<byte> data)
    {
        long proxyUp = 0, proxyDown = 0, directUp = 0, directDown = 0, blocked = 0;
        int pos = 0;
        while (pos < data.Length)
        {
            if (!TryReadVarint(data, ref pos, out var tag)) break;
            int fieldNum = (int)(tag >> 3);
            int wireType = (int)(tag & 0x7);

            if (fieldNum == 1 && wireType == 2) // repeated Stat stat = 1
            {
                if (!TryReadVarint(data, ref pos, out var len)) break;
                int end = pos + (int)len;
                if (end > data.Length) break;
                var (name, val) = ParseStatMessage(data[pos..end]);
                pos = end;

                if (name.StartsWith("outbound>>>proxy>>>traffic>>>uplink", StringComparison.Ordinal)) proxyUp += val;
                else if (name.StartsWith("outbound>>>proxy>>>traffic>>>downlink", StringComparison.Ordinal)) proxyDown += val;
                else if (name.StartsWith("outbound>>>direct>>>traffic>>>uplink", StringComparison.Ordinal)) directUp += val;
                else if (name.StartsWith("outbound>>>direct>>>traffic>>>downlink", StringComparison.Ordinal)) directDown += val;
                else if (name.StartsWith("outbound>>>block>>>traffic>>>", StringComparison.Ordinal)) blocked += val;
            }
            else
            {
                if (!SkipField(data, ref pos, wireType)) break;
            }
        }
        return new TrafficDelta(proxyUp, proxyDown, directUp, directDown, blocked);
    }

    private static (string Name, long Value) ParseStatMessage(ReadOnlySpan<byte> msg)
    {
        string name = "";
        long value = 0;
        int pos = 0;
        while (pos < msg.Length)
        {
            if (!TryReadVarint(msg, ref pos, out var tag)) break;
            int fieldNum = (int)(tag >> 3);
            int wireType = (int)(tag & 0x7);

            if (fieldNum == 1 && wireType == 2)
            {
                if (!TryReadVarint(msg, ref pos, out var len)) break;
                int end = pos + (int)len;
                if (end > msg.Length) break;
                name = Encoding.UTF8.GetString(msg[pos..end]);
                pos = end;
            }
            else if (fieldNum == 2 && wireType == 0)
            {
                if (!TryReadVarint(msg, ref pos, out var v)) break;
                value = (long)v;
            }
            else
            {
                if (!SkipField(msg, ref pos, wireType)) break;
            }
        }
        return (name, value);
    }

    private static bool TryReadVarint(ReadOnlySpan<byte> span, ref int pos, out ulong value)
    {
        value = 0;
        int shift = 0;
        while (pos < span.Length && shift < 64)
        {
            byte b = span[pos++];
            value |= (ulong)(b & 0x7F) << shift;
            if ((b & 0x80) == 0) return true;
            shift += 7;
        }
        return false;
    }

    private static bool SkipField(ReadOnlySpan<byte> span, ref int pos, int wireType)
    {
        switch (wireType)
        {
            case 0: return TryReadVarint(span, ref pos, out _);
            case 1: pos += 8; return pos <= span.Length;
            case 2:
                if (!TryReadVarint(span, ref pos, out var len)) return false;
                pos += (int)len;
                return pos <= span.Length;
            case 5: pos += 4; return pos <= span.Length;
            default: return false;
        }
    }

    public void Dispose() => _http.Dispose();
}
