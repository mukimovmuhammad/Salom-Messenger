using System.IO;
using System.Text.Json;
using System.Windows;
using Microsoft.Web.WebView2.Core;

namespace Salom.Desktop;

public partial class CallWindow : Window
{
    private readonly DesktopClient _client;
    private readonly string _callId;
    private readonly bool _isCaller;
    private readonly bool _video;
    private readonly bool _sendVideo;
    private readonly string _peerName;
    private bool _ended;
    private bool _webReady;
    private bool _callAccepted;
    private bool _mediaConnected;
    private readonly System.Windows.Threading.DispatcherTimer _leaseTimer = new() { Interval = TimeSpan.FromSeconds(15) };
    private readonly System.Windows.Threading.DispatcherTimer _connectionTimer = new() { Interval = TimeSpan.FromSeconds(30) };
    private readonly List<JsonElement> _pendingEvents = new();
    private readonly TaskCompletionSource<bool> _mediaReady = new(TaskCreationOptions.RunContinuationsAsynchronously);
    internal static CallWindow? Active { get; private set; }

    internal CallWindow(DesktopClient client, string callId, string peerName, bool isCaller, bool video, bool sendVideo)
    {
        InitializeComponent();
        WindowAppearance.UseDarkCaption(this);
        _video = video;
        _sendVideo = sendVideo;
        _peerName = peerName;
        _client = client; _callId = callId; _isCaller = isCaller;
        Title = (isCaller ? "Звоним: " : "Звонок: ") + peerName;
        Active = this;
        _leaseTimer.Tick += async (_, _) => await RenewLeaseAsync();
        _connectionTimer.Tick += async (_, _) => await FailConnectionAsync();
        Loaded += InitializeCallAsync;
        Closed += (_, _) =>
        {
            if (Active == this) Active = null;
            _leaseTimer.Stop();
            _connectionTimer.Stop();
            if (!_ended) _ = EndCallAsync();
            _ended = true;
            _mediaReady.TrySetCanceled();
            CallBrowser.Dispose();
        };
    }

    internal async Task ReceiveEventAsync(JsonElement payload)
    {
        if (_ended || !payload.TryGetProperty("call_id", out var id) || id.GetString() != _callId) return;
        var type = payload.TryGetProperty("type", out var t) ? t.GetString() : "";
        if (type == "call_state" && payload.TryGetProperty("state", out var state) &&
            state.GetString() is "declined" or "cancelled" or "ended" or "missed")
        {
            _ended = true;
            _connectionTimer.Stop();
            _leaseTimer.Stop();
            ShowStatus(state.GetString() switch
            {
                "declined" => "Звонок отклонён", "missed" => "Нет ответа", _ => "Звонок завершён"
            });
            await Task.Delay(1200);
            if (IsLoaded) Close();
            return;
        }
        if (!_webReady)
        {
            if (_pendingEvents.Count < 128) _pendingEvents.Add(payload.Clone());
            return;
        }
        try { await ProcessEventAsync(payload, type); }
        catch (Exception error)
        {
            if (!_ended) System.Diagnostics.Trace.TraceWarning("SALOM call event: {0}", error.GetType().Name);
        }
    }

    private async Task ProcessEventAsync(JsonElement payload, string? type)
    {
        if (type == "call_signal" && payload.TryGetProperty("kind", out var kind) && payload.TryGetProperty("payload", out var data))
        {
            var json = JsonSerializer.Serialize(new { kind = kind.GetString(), payload = data });
            await CallBrowser.ExecuteScriptAsync($"window.salomReceive({JsonSerializer.Serialize(json)})");
        }
        else if (type == "call_state" && payload.TryGetProperty("state", out var accepted) && accepted.GetString() == "accepted" && _isCaller && !_callAccepted)
        {
            _callAccepted = true;
            _connectionTimer.Start();
            _leaseTimer.Start();
            await CallBrowser.ExecuteScriptAsync("window.salomCreateOffer()");
        }
    }

    private async void InitializeCallAsync(object sender, RoutedEventArgs e)
    {
        try
        {
            var folder = Path.Combine(AppContext.BaseDirectory, "CallWeb");
            if (!Directory.Exists(folder)) throw new DirectoryNotFoundException("Не найдены файлы звонка.");
            await CallBrowser.EnsureCoreWebView2Async();
            if (_ended) return;
            CallBrowser.CoreWebView2.SetVirtualHostNameToFolderMapping("salom-call.local", folder, CoreWebView2HostResourceAccessKind.DenyCors);
            CallBrowser.CoreWebView2.PermissionRequested += (_, args) =>
            {
                var allowed = args.PermissionKind == CoreWebView2PermissionKind.Microphone ||
                    (_sendVideo && args.PermissionKind == CoreWebView2PermissionKind.Camera);
                args.State = allowed && args.Uri.StartsWith("https://salom-call.local/", StringComparison.Ordinal)
                    ? CoreWebView2PermissionState.Allow : CoreWebView2PermissionState.Deny;
            };
            CallBrowser.CoreWebView2.WebMessageReceived += OnWebMessage;
            var navigation = new TaskCompletionSource<bool>(TaskCreationOptions.RunContinuationsAsynchronously);
            void Completed(object? _, CoreWebView2NavigationCompletedEventArgs args) { CallBrowser.NavigationCompleted -= Completed; navigation.TrySetResult(args.IsSuccess); }
            CallBrowser.NavigationCompleted += Completed;
            CallBrowser.Source = new Uri("https://salom-call.local/call.html");
            if (!await navigation.Task.WaitAsync(TimeSpan.FromSeconds(15))) throw new InvalidOperationException("Не удалось открыть интерфейс звонка.");
            using var config = await _client.CallConfigAsync();
            if (_ended) return;
            var ice = config.RootElement.GetProperty("ice_servers").GetRawText();
            var script = $"window.salomStart({JsonSerializer.Serialize(ice)},{(_isCaller ? "true" : "false")},{(_video ? "true" : "false")},{JsonSerializer.Serialize(_peerName)},{(_sendVideo ? "true" : "false")})";
            await CallBrowser.ExecuteScriptAsync(script);
            await _mediaReady.Task.WaitAsync(TimeSpan.FromSeconds(25));
            while (!_ended && _pendingEvents.Count > 0)
            {
                var pending = _pendingEvents[0];
                _pendingEvents.RemoveAt(0);
                await ProcessEventAsync(pending, pending.TryGetProperty("type", out var eventType) ? eventType.GetString() : null);
            }
            if (_ended) return;
            _webReady = true;
            CallStatus.Visibility = Visibility.Collapsed;
            if (!_isCaller)
            {
                using var accepted = await _client.UpdateCallAsync(_callId, "accept_leased");
                if (_ended) return;
                _callAccepted = accepted.RootElement.GetProperty("state").GetString() == "accepted";
                if (!_callAccepted) Close();
                else
                {
                    _leaseTimer.Start();
                    if (!_mediaConnected) _connectionTimer.Start();
                }
            }
        }
        catch (Exception ex)
        {
            if (_ended) return;
            ShowStatus("Не удалось запустить звонок: " + ex.Message);
            await EndCallAsync();
            if (!_ended) { _ended = true; Close(); }
        }
    }

    private async void OnWebMessage(object? sender, CoreWebView2WebMessageReceivedEventArgs e)
    {
        if (_ended) return;
        try
        {
            using var message = JsonDocument.Parse(e.WebMessageAsJson);
            var root = message.RootElement;
            var type = root.GetProperty("type").GetString();
            if (type == "ready") _mediaReady.TrySetResult(true);
            else if (type == "signal")
                await _client.SignalCallAsync(_callId, root.GetProperty("kind").GetString()!, root.GetProperty("payload"));
            else if (type == "state")
            {
                var state = root.GetProperty("value").GetString();
                System.Diagnostics.Trace.TraceInformation("SalomCall call={0} media={1}", _callId, state);
                _mediaConnected = state == "connected";
                if (_mediaConnected) _connectionTimer.Stop();
                else if (_callAccepted) _connectionTimer.Start();
                if (state == "failed" && _callAccepted) { await FailConnectionAsync(); return; }
                if (state == "connected") CallStatus.Visibility = Visibility.Collapsed;
            }
            else if (type == "quality")
            {
                var quality = root.GetProperty("value");
                var codec = quality.GetProperty("codec").GetString() switch
                {
                    "video/VP8" => "VP8", "video/VP9" => "VP9", "video/H264" => "H264", "video/AV1" => "AV1", _ => "unknown",
                };
                var route = quality.GetProperty("route").GetString() switch
                {
                    "relay" => "relay", "host" or "srflx" or "prflx" => "direct", _ => "unknown",
                };
                var limitation = quality.GetProperty("limitation").GetString() switch
                {
                    "bandwidth" => "bandwidth", "cpu" => "cpu", "none" => "none", "other" => "other", _ => "unknown",
                };
                static string Metric(JsonElement value) =>
                    value.ValueKind == JsonValueKind.Number && value.TryGetInt64(out var number) ? number.ToString() : "unknown";
                string Frame(string key)
                {
                    var frame = quality.GetProperty(key);
                    return $"{Metric(frame[0])}x{Metric(frame[1])}@{Metric(frame[2])}";
                }
                System.Diagnostics.Trace.TraceInformation(
                    "SalomCall quality codec={0} route={1} rtt_ms={2} available_kbps={3} limited={4} capture={5} send={6} receive={7} lost={8} freezes={9}",
                    codec, route, Metric(quality.GetProperty("rtt")), Metric(quality.GetProperty("availableKbps")), limitation,
                    Frame("capture"), Frame("send"), Frame("receive"), Metric(quality.GetProperty("lost")), Metric(quality.GetProperty("freezes")));
            }
            else if (type == "hangup")
            {
                _ended = true;
                try { await _client.UpdateCallAsync(_callId, "end"); } catch { }
                await Dispatcher.InvokeAsync(Close);
            }
            else if (type == "error")
            {
                var error = root.GetProperty("value").GetString() ?? "WebRTC error";
                _mediaReady.TrySetException(new InvalidOperationException(error));
                ShowStatus(error is "NotAllowedError" or "NotReadableError" or "NotFoundError"
                    ? "Проверь доступ Салома к микрофону и наличие устройства." : "Ошибка запуска звонка.");
            }
        }
        catch (Exception ex)
        {
            if (!_ended) System.Diagnostics.Trace.TraceWarning("SalomCall signaling: {0}", ex.GetType().Name);
        }
    }

    private void ShowStatus(string status)
    {
        CallStatus.Text = status;
        CallStatus.Visibility = Visibility.Visible;
    }

    private async Task FailConnectionAsync()
    {
        _connectionTimer.Stop();
        if (_ended || _mediaConnected) return;
        _ended = true;
        ShowStatus("Не удалось соединиться. Проверь интернет и попробуй снова.");
        _ = EndCallAsync();
        await Task.Delay(TimeSpan.FromSeconds(3));
        if (IsLoaded) Close();
    }

    private async Task EndCallAsync()
    {
        try { await _client.UpdateCallAsync(_callId, _callAccepted ? "end" : _isCaller ? "cancel" : "decline"); }
        catch { }
    }

    private async Task RenewLeaseAsync()
    {
        _leaseTimer.Stop();
        if (_ended || !_callAccepted) return;
        try
        {
            using var response = await _client.UpdateCallAsync(_callId, "heartbeat");
            if (response.RootElement.GetProperty("state").GetString() != "accepted")
            {
                _ended = true;
                Close();
            }
        }
        catch (Exception) { /* Offline clients cannot renew; the server expires the call. */ }
        finally { if (!_ended && _callAccepted) _leaseTimer.Start(); }
    }

    internal static async Task<CallWindow?> StartOutgoingAsync(DesktopClient client, string peerId, string peerName, Window owner, bool video)
    {
        using var response = await client.CreateCallAsync(peerId, video);
        var id = response.RootElement.GetProperty("call_id").GetString()!;
        var window = new CallWindow(client, id, peerName, true, video, video) { Owner = owner };
        window.Show();
        return window;
    }

    internal static void AnswerIncoming(DesktopClient client, string callId, string peerName, Window? owner, bool video, bool sendVideo)
    {
        var window = new CallWindow(client, callId, peerName, false, video, video && sendVideo);
        if (owner != null) window.Owner = owner;
        window.Show();
    }
}
