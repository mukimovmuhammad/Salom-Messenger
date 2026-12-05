using System.Diagnostics;
using System.Windows;
using Microsoft.Toolkit.Uwp.Notifications;

namespace Salom.Desktop;

public partial class App : System.Windows.Application
{
    private const string BackgroundSwitch = "--background-notifications";
    private const string PeerSwitch = "--open-peer";
    private DesktopInstance? _instance;
    private bool _background;
    private bool _continueInBackground;
    private bool _openingFromBackground;
    private bool _sessionEnding;
    private EventWaitHandle? _restoreWindow;
    private RegisteredWaitHandle? _restoreRegistration;
    internal bool IsSessionEnding => _sessionEnding;
    private Guid? _pendingPeer;
    private TaskCompletionSource<Guid?>? _coldActivation;
    private bool _openUpdate;

    protected override async void OnStartup(StartupEventArgs e)
    {
        base.OnStartup(e);
        try
        {
            var executable = Environment.ProcessPath ?? throw new InvalidOperationException("Missing application path.");
            _background = e.Args.SequenceEqual(new[] { BackgroundSwitch });
            var activatedByToast = !_background && ToastNotificationManagerCompat.WasCurrentProcessToastActivated();
            if (activatedByToast) _coldActivation = new();
            try { ToastNotificationManagerCompat.OnActivated += ToastActivated; }
            catch (Exception error) { Trace.TraceWarning("SALOM toast registration: {0}", error.GetType().Name); }

            if (_background)
            {
                _instance = DesktopInstance.Acquire(executable, foreground: false);
                if (_instance != null) await BackgroundNotifications.RunAsync(_instance.StopBackground);
                Shutdown();
                return;
            }

            if (activatedByToast && _coldActivation is { } activation)
            {
                _pendingPeer = await activation.Task.WaitAsync(TimeSpan.FromSeconds(25));
                if (_pendingPeer == null && !_openUpdate) { Shutdown(); return; }
            }
            if (e.Args.Length == 2 && e.Args[0] == PeerSwitch && Guid.TryParse(e.Args[1], out var peer))
                _pendingPeer = peer;
            if (e.Args.SequenceEqual(new[] { "--open-update" })) _openUpdate = true;

            _restoreWindow = DesktopInstance.CreateRestoreEvent(executable);
            _instance = DesktopInstance.Acquire(executable, foreground: true, wait: TimeSpan.Zero);
            if (_instance == null)
            {
                _restoreWindow.Set();
                _instance = DesktopInstance.Acquire(executable, foreground: true);
                if (_instance == null) { Shutdown(); return; }
            }
            var window = new MainWindow();
            MainWindow = window;
            _restoreWindow.Reset();
            _restoreRegistration = ThreadPool.RegisterWaitForSingleObject(_restoreWindow, (_, _) =>
            {
                if (!Dispatcher.HasShutdownStarted) _ = Dispatcher.InvokeAsync(window.RestoreFromTray);
            }, null, Timeout.Infinite, executeOnlyOnce: false);
            window.Closed += (_, _) =>
            {
                _continueInBackground = !_sessionEnding && window.ShouldContinueNotifications;
                Shutdown();
            };
            if (_pendingPeer is { } initialPeer) window.ActivateNotification(initialPeer);
            window.Show();
            if (_openUpdate) window.OpenUpdate();
            if (e.Args.SequenceEqual(new[] { "--update-installed" })) DesktopUpdateToast.Installed();
        }
        catch (Exception error)
        {
            Trace.TraceWarning("SALOM startup: {0}", error.GetType().Name);
            Shutdown(1);
        }
    }

    private void ToastActivated(ToastNotificationActivatedEventArgsCompat activation)
    {
        var args = ToastArguments.Parse(activation.Argument);
        if (args.TryGetValue("openUpdate", out _))
        {
            _ = Dispatcher.InvokeAsync(() =>
            {
                _openUpdate = true;
                if (_background && !_openingFromBackground) _openingFromBackground = StartProcess("--open-update");
                if (MainWindow is MainWindow window) window.OpenUpdate();
                _coldActivation?.TrySetResult(null);
            });
            return;
        }
        if (!args.TryGetValue("peer", out var value) || !Guid.TryParse(value, out var peer))
        {
            _coldActivation?.TrySetResult(null);
            return;
        }
        _ = Dispatcher.InvokeAsync(async () =>
        {
            if (args.TryGetValue("action", out var action))
            {
                try { await DesktopNotificationActions.HandleAsync(args, activation, peer, action); }
                catch (Exception error)
                {
                    Trace.TraceWarning("SALOM notification action: {0}", error.GetType().Name);
                    try { DesktopNotificationActions.ShowError(peer); } catch (Exception) { }
                }
                finally { _coldActivation?.TrySetResult(null); }
                return;
            }
            if (_background)
            {
                if (_openingFromBackground || string.IsNullOrWhiteSpace(SessionVault.Read().Token)) return;
                _openingFromBackground = StartProcess(PeerSwitch, peer.ToString());
            }
            else if (MainWindow is MainWindow window) window.ActivateNotification(peer);
            else if (_coldActivation is { } cold) cold.TrySetResult(peer);
            else _pendingPeer = peer;
        });
    }

    protected override void OnSessionEnding(SessionEndingCancelEventArgs e)
    {
        _sessionEnding = true;
        base.OnSessionEnding(e);
    }

    protected override void OnExit(ExitEventArgs e)
    {
        _restoreRegistration?.Unregister(null);
        _restoreWindow?.Dispose();
        ToastNotificationManagerCompat.OnActivated -= ToastActivated;
        if (_continueInBackground) _instance?.StopBackground.Reset();
        _instance?.Dispose();
        if (_continueInBackground) StartProcess(BackgroundSwitch);
        base.OnExit(e);
    }

    private static bool StartProcess(params string[] args)
    {
        try
        {
            var start = new ProcessStartInfo(Environment.ProcessPath!) { UseShellExecute = false, CreateNoWindow = true };
            foreach (var arg in args) start.ArgumentList.Add(arg);
            using var process = Process.Start(start);
            return process != null;
        }
        catch (Exception error) when (error is System.ComponentModel.Win32Exception or InvalidOperationException)
        {
            Trace.TraceWarning("SALOM background launch: {0}", error.GetType().Name);
            return false;
        }
    }
}
