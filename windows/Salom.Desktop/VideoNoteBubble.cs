using System.Windows;
using System.Windows.Controls;
using System.Windows.Media;

namespace Salom.Desktop;

public sealed class VideoNoteBubble : System.Windows.Controls.UserControl
{
    private const double Edge = 164;
    private readonly MediaElement _video = new()
    {
        LoadedBehavior = MediaState.Manual,
        UnloadedBehavior = MediaState.Close,
        Stretch = Stretch.UniformToFill,
        IsHitTestVisible = false,
    };
    private readonly TextBlock _status = new()
    {
        Foreground = System.Windows.Media.Brushes.White,
        TextAlignment = TextAlignment.Center,
        TextWrapping = System.Windows.TextWrapping.Wrap,
        Margin = new Thickness(14),
        VerticalAlignment = VerticalAlignment.Center,
    };
    private readonly System.Windows.Controls.Button _button;
    private CancellationTokenSource? _load;
    private bool _playing;

    public VideoNoteBubble()
    {
        var screen = new Grid
        {
            Width = Edge, Height = Edge, Background = System.Windows.Media.Brushes.Black,
            Clip = new EllipseGeometry(new System.Windows.Point(Edge / 2, Edge / 2), Edge / 2, Edge / 2),
        };
        screen.Children.Add(_video);
        _button = new System.Windows.Controls.Button
        {
            Content = _status, Background = System.Windows.Media.Brushes.Transparent, BorderThickness = new Thickness(0),
            HorizontalContentAlignment = System.Windows.HorizontalAlignment.Center,
            VerticalContentAlignment = VerticalAlignment.Center,
        };
        var hitArea = new FrameworkElementFactory(typeof(Border));
        hitArea.SetValue(Border.BackgroundProperty, System.Windows.Media.Brushes.Transparent);
        hitArea.AppendChild(new FrameworkElementFactory(typeof(System.Windows.Controls.ContentPresenter)));
        _button.Template = new ControlTemplate(typeof(System.Windows.Controls.Button)) { VisualTree = hitArea };
        screen.Children.Add(_button);
        Content = screen;
        HorizontalAlignment = System.Windows.HorizontalAlignment.Left;
        _button.Click += Play_Click;
        _video.MediaOpened += (_, _) => { if (_playing) ShowStatus(""); };
        _video.MediaEnded += (_, _) => Stop();
        _video.MediaFailed += (_, _) => { if (_playing) { Stop(); ShowStatus("Повторить"); } };
        DataContextChanged += (_, _) => Stop();
        IsVisibleChanged += (_, _) => { if (!IsVisible) Stop(); };
        Unloaded += (_, _) => Stop();
        ShowStatus("▶");
    }

    internal void Stop()
    {
        _load?.Cancel();
        _load = null;
        _playing = false;
        _video.Close();
        _video.Source = null;
        ShowStatus("▶");
    }

    private async void Play_Click(object sender, RoutedEventArgs e)
    {
        if (_playing || _load != null) { Stop(); return; }
        if (DataContext is not ChatMessage { HasVideoNote: true, AttachmentId: { } id } ||
            Window.GetWindow(this) is not MainWindow window || window.PhotoCacheScope is not { } scope) return;
        window.ActivateVideoNote(this);
        using var load = new CancellationTokenSource();
        _load = load;
        ShowStatus("Загружаю видео…");
        try
        {
            var path = await window.Photos.VideoNoteAsync(scope, id, new Progress<int>(percent =>
            {
                if (_load == load && !load.IsCancellationRequested) ShowStatus($"Загружаю видео · {percent}%");
            }), load.Token);
            if (_load != load || window.PhotoCacheScope != scope) return;
            _playing = true;
            _video.Source = new Uri(path);
            _video.Play();
        }
        catch (OperationCanceledException) when (load.IsCancellationRequested) { }
        catch (Exception)
        {
            if (_load == load) { Stop(); ShowStatus("Повторить"); }
        }
        finally { if (_load == load) _load = null; }
    }

    private void ShowStatus(string label)
    {
        _status.Text = label;
        System.Windows.Automation.AutomationProperties.SetName(_button,
            _playing || _load != null ? "Остановить видеокружок" : "Воспроизвести видеокружок");
    }
}
