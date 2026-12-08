using System.IO;
using System.Net.Http;
using System.Text.Json;
using System.Windows;
using System.Windows.Automation;
using Brush = System.Windows.Media.Brush;
using Button = System.Windows.Controls.Button;
using TextBox = System.Windows.Controls.TextBox;
using ComboBox = System.Windows.Controls.ComboBox;
using Color = System.Windows.Media.Color;
using Orientation = System.Windows.Controls.Orientation;
using ContextMenu = System.Windows.Controls.ContextMenu;
using MenuItem = System.Windows.Controls.MenuItem;
using System.Windows.Controls;
using System.Windows.Media;

namespace Salom.Desktop;

internal sealed class ChannelsWindow : Window
{
    private static readonly (string Id, string Label)[] Categories =
        [("", "Все"), ("news", "Новости"), ("music", "Музыка"), ("movies", "Кино"), ("games", "Игры"), ("other", "Другое")];
    private static readonly Brush Ink = new SolidColorBrush(Color.FromRgb(242, 242, 242));
    private static readonly Brush Accent = new SolidColorBrush(Color.FromRgb(218, 218, 218));
    private static readonly Brush Card = new SolidColorBrush(Color.FromRgb(42, 42, 42));
    private readonly DesktopClient _client;
    private readonly PhotoCache _files;
    private readonly StackPanel _body = new();
    private readonly TextBlock _status = new() { Foreground = Accent, TextWrapping = TextWrapping.Wrap };
    private readonly StackPanel _tools = new() { Orientation = Orientation.Horizontal };
    private readonly StackPanel _heading = new();
    private readonly ScrollViewer _scroll;
    private static readonly (string Id, string Label)[] PostFilters =
        [("all", "Публикации"), ("media", "Медиа"), ("files", "Файлы"), ("links", "Ссылки")];
    private string _postFilter = "all";
    private string? _channel;
    private string? _post;
    private bool _mine;
    private string _query = "", _category = "";
    private int _offset;
    private bool _busy;

    internal ChannelsWindow(DesktopClient client)
    {
        _client = client;
        _files = new PhotoCache(Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),
            "SALOM", "ChannelFiles"), client.DownloadChannelFileAsync);
        Title = "Салом · Каналы";
        Icon = System.Windows.Media.Imaging.BitmapFrame.Create(
            new Uri("pack://application:,,,/assets/salom.ico", UriKind.Absolute));
        Width = 665;
        Height = 720;
        MinWidth = 435;
        MinHeight = 420;
        WindowStartupLocation = WindowStartupLocation.CenterOwner;
        Background = new SolidColorBrush(Color.FromRgb(20, 20, 20));
        Foreground = Ink;
        var layout = new DockPanel { Margin = new Thickness(20) };
        var top = new StackPanel();
        top.Children.Add(_tools);
        top.Children.Add(_heading);
        top.Children.Add(_status);
        DockPanel.SetDock(top, Dock.Top);
        layout.Children.Add(top);
        _scroll = new ScrollViewer { Content = _body, VerticalScrollBarVisibility = ScrollBarVisibility.Auto };
        layout.Children.Add(_scroll);
        Content = layout;
        Loaded += async (_, _) => await RunAsync(() => RenderAsync());
    }

    private async Task RunAsync(Func<Task> action)
    {
        if (_busy) return;
        _busy = true;
        _tools.IsEnabled = _body.IsEnabled = _heading.IsEnabled = false;
        _status.Text = "";
        try { await action(); }
        catch (Exception error) { _status.Text = error.Message; }
        finally { _busy = false; _tools.IsEnabled = _body.IsEnabled = _heading.IsEnabled = true; }
    }

    private Button Action(string caption, Func<Task> action)
    {
        var button = new Button { Content = caption, Padding = new Thickness(11, 6, 11, 6),
            Margin = new Thickness(0, 4, 6, 4), Foreground = Ink, Background = Card };
        button.Click += async (_, _) => await RunAsync(action);
        return button;
    }

    private static TextBlock Text(string value, double size = 14) =>
        new() { Text = value, FontSize = size, Foreground = Ink, TextWrapping = TextWrapping.Wrap };

    private StackPanel AddCard()
    {
        var contents = new StackPanel();
        _body.Children.Add(new Border { Child = contents, CornerRadius = new CornerRadius(13), Background = Card,
            Padding = new Thickness(13), Margin = new Thickness(0, 0, 5, 8) });
        return contents;
    }

    private static int Count(JsonElement row, string field) => row.GetProperty(field).GetInt32();
    private static string Value(JsonElement row, string field) => row.GetProperty(field).GetString() ?? "";

    private async Task RenderAsync(bool next = false)
    {
        if (!next)
        {
            _offset = 0;
            _body.Children.Clear();
            _tools.Children.Clear();
            _heading.Children.Clear();
            _scroll.ScrollToTop();
        }
        string path, key, empty;
        if (_post is { } post)
        {
            path = $"channel-posts/{post}/comments?offset={_offset}";
            key = "comments";
            empty = "Комментариев пока нет";
            if (!next)
            {
                _tools.Children.Add(Action("Назад", async () => { _post = null; await RenderAsync(); }));
                _tools.Children.Add(Action("Прокомментировать", () => WriteAsync($"channel-posts/{post}/comments", "Комментарий")));
                _heading.Children.Add(Text("Комментарии", 26));
            }
        }
        else if (_channel is { } channel)
        {
            path = $"channels/{channel}/posts?offset={_offset}&kind={_postFilter}";
            key = "posts";
            empty = "Публикаций пока нет";
            if (!next)
            {
                _tools.Children.Add(Action("Назад", async () => { _channel = null; await RenderAsync(); }));
                _tools.Children.Add(Action("Обновить", () => RenderAsync()));
                using var result = await _client.ChannelAsync($"channels/{channel}");
                var info = result.RootElement;
                _heading.Children.Add(Text(Value(info, "title"), 27));
                _heading.Children.Add(Text($"Подписчики · {Count(info, "subscribers")}"));
                _heading.Children.Add(Text(Value(info, "description")));
                var filters = new WrapPanel();
                foreach (var (id, label) in PostFilters)
                    filters.Children.Add(Action(label, async () => { _postFilter = id; await RenderAsync(); }));
                _heading.Children.Add(filters);
                if (_client.ProfileId == Value(info, "owner_id"))
                    _tools.Children.Add(Action("Новая публикация", () => WriteAsync($"channels/{channel}/posts", "Новая публикация")));
                else
                {
                    var subscribed = Count(info, "subscribed") == 1;
                    _tools.Children.Add(Action(subscribed ? "Отписаться" : "Подписаться", async () =>
                    {
                        using var change = await _client.ChannelAsync($"channels/{channel}/subscription?enabled={!subscribed}", HttpMethod.Put, new { });
                        await RenderAsync();
                    }));
                }
            }
        }
        else
        {
            key = "channels";
            empty = "Каналы не найдены";
            path = $"channels?offset={_offset}&mine={_mine}&q={Uri.EscapeDataString(_query)}";
            if (_category.Length > 0) path += "&category=" + _category;
            if (!next)
            {
                _tools.Children.Add(Action("Каталог", async () => { _mine = false; await RenderAsync(); }));
                _tools.Children.Add(Action("Мои каналы", async () => { _mine = true; await RenderAsync(); }));
                _tools.Children.Add(Action("+ Создать канал", CreateAsync));
                _heading.Children.Add(Text(_mine ? "Мои каналы" : "Каналы", 27));
                var search = new TextBox { Text = _query, MaxLength = 60, ToolTip = "Поиск по названию", MinWidth = 110, Margin = new Thickness(0, 8, 6, 8) };
                AutomationProperties.SetName(search, "Поиск по названию");
                var category = CategoryPicker(_category);
                var filter = new DockPanel { LastChildFill = true };
                var apply = Action("Найти", async () =>
                {
                    _query = search.Text.Trim();
                    _category = Categories[category.SelectedIndex].Id;
                    await RenderAsync();
                });
                DockPanel.SetDock(apply, Dock.Right);
                DockPanel.SetDock(category, Dock.Right);
                filter.Children.Add(apply); filter.Children.Add(category); filter.Children.Add(search);
                _heading.Children.Add(filter);
            }
        }

        using var data = await _client.ChannelAsync(path);
        var list = data.RootElement.GetProperty(key);
        if (!next && list.GetArrayLength() == 0) _body.Children.Add(Text(empty));
        foreach (var row in list.EnumerateArray())
        {
            var id = Value(row, "id");
            var card = AddCard();
            if (key == "channels")
            {
                card.Children.Add(Action(Value(row, "title"), async () => { _postFilter = "all"; _channel = id; await RenderAsync(); }));
                card.Children.Add(Text($"{Categories.First(cat => cat.Id == Value(row, "category")).Label} · {Count(row, "subscribers")} подписчиков"));
            }
            else
            {
                if (key == "comments") card.Children.Add(Text(Value(row, "author"), 16));
                card.Children.Add(Text(Value(row, "body")));
                if (key == "posts")
                {
                    if (row.GetProperty("file_name").ValueKind == JsonValueKind.String)
                    {
                        var name = Value(row, "file_name");
                        var mime = Value(row, "file_mime");
                        if (PhotoDecoder.IsPhoto(mime, name) && _client.PhotoCacheScope is { } scope)
                        {
                            var image = new System.Windows.Controls.Image { MaxHeight = 220, HorizontalAlignment = System.Windows.HorizontalAlignment.Left };
                            card.Children.Add(image);
                            image.Loaded += async (_, _) =>
                            {
                                try { image.Source = await _files.LoadAsync(scope, id, PhotoCache.ThumbnailEdge, new Progress<int>(), default); }
                                catch { image.Visibility = Visibility.Collapsed; }
                            };
                        }
                        card.Children.Add(Action("Скачать · " + name, async () =>
                        {
                            if (_client.PhotoCacheScope is not { } account) return;
                            var dialog = new Microsoft.Win32.SaveFileDialog { FileName = Path.GetFileName(name) };
                            if (dialog.ShowDialog(this) == true)
                                await _files.SaveAsync(account, id, dialog.FileName, new Progress<int>(), default);
                        }));
                    }
                    var selected = row.GetProperty("my_reaction").GetString();
                    var choices = data.RootElement.TryGetProperty("reaction_choices", out var allowed)
                        ? allowed.EnumerateArray().Take(40).Select(x => x.GetString()!).ToArray()
                        : new[] { "👍", "❤️", "🔥" };
                    var actions = new StackPanel { Orientation = Orientation.Horizontal };
                    var reactions = Action($"{selected ?? "Реакция"} · {Count(row, "reactions")}", () => Task.CompletedTask);
                    reactions.Click += (_, _) =>
                    {
                        var menu = new ContextMenu { PlacementTarget = reactions,
                            Placement = System.Windows.Controls.Primitives.PlacementMode.Top };
                        var grid = new System.Windows.Controls.Primitives.UniformGrid { Columns = 8 };
                        foreach (var emoji in choices)
                        {
                            var choice = Action(emoji, async () =>
                            {
                                menu.IsOpen = false;
                                using var response = await _client.ChannelAsync($"channel-posts/{id}/reaction", HttpMethod.Put,
                                    new { emoji = selected == emoji ? null : emoji });
                                selected = response.RootElement.GetProperty("emoji").GetString();
                                if (!response.RootElement.TryGetProperty("reactions", out var total))
                                {
                                    await RenderAsync();
                                    return;
                                }
                                reactions.Content = $"{selected ?? "Реакция"} · {total.GetInt32()}";
                                reactions.BeginAnimation(OpacityProperty,
                                    new System.Windows.Media.Animation.DoubleAnimation(.45, 1, TimeSpan.FromMilliseconds(240)));
                            });
                            choice.MinWidth = 39;
                            choice.Margin = new Thickness(2);
                            grid.Children.Add(choice);
                        }
                        menu.Items.Add(new MenuItem { Header = grid, StaysOpenOnClick = true, Focusable = false });
                        menu.IsOpen = true;
                    };
                    actions.Children.Add(reactions);
                    actions.Children.Add(Action($"Комментарии · {Count(row, "comments")}", async () => { _post = id; await RenderAsync(); }));
                    card.Children.Add(actions);
                }
            }
        }
        if (data.RootElement.GetProperty("has_more").GetBoolean())
        {
            Button? more = null;
            more = Action("Показать ещё", async () =>
            {
                _offset += 30;
                try { await RenderAsync(next: true); _body.Children.Remove(more); }
                catch { _offset -= 30; throw; }
            });
            _body.Children.Add(more);
        }
    }

    private static ComboBox CategoryPicker(string id) => new()
    {
        ItemsSource = Categories.Select(x => x.Label).ToArray(),
        SelectedIndex = Math.Max(0, Array.FindIndex(Categories, x => x.Id == id)),
        Margin = new Thickness(0, 8, 6, 8)
    };

    private Task CreateAsync()
    {
        ShowEditor("Создать канал", true, async (title, description, category) =>
        {
            using var result = await _client.ChannelAsync("channels", HttpMethod.Post, new { title, description, category });
            _postFilter = "all";
            _channel = Value(result.RootElement, "id");
        });
        return _channel == null ? Task.CompletedTask : RenderAsync();
    }

    private Task WriteAsync(string path, string title)
    {
        var accepted = ShowEditor(title, false, async (text, _, _) =>
        {
            using var result = await _client.ChannelAsync(path, HttpMethod.Post, new { text });
        }, _post == null && _channel is { } channel
            ? (file, caption, post) => _client.PublishChannelFileAsync(channel, post, file, caption)
            : null);
        return accepted ? RenderAsync() : Task.CompletedTask;
    }

    private bool ShowEditor(string title, bool creating, Func<string, string, string, Task> save, Func<string, string, Guid, Task>? sendFile = null)
    {
        var form = new StackPanel { Margin = new Thickness(16) };
        var first = new TextBox { MaxLength = creating ? 60 : 4000, AcceptsReturn = !creating, TextWrapping = TextWrapping.Wrap,
            MinHeight = creating ? 30 : 100, MaxHeight = 235, VerticalScrollBarVisibility = ScrollBarVisibility.Auto };
        var description = new TextBox { MaxLength = 700, AcceptsReturn = true, TextWrapping = TextWrapping.Wrap,
            MinHeight = 65, MaxHeight = 140, VerticalScrollBarVisibility = ScrollBarVisibility.Auto };
        var category = CategoryPicker("other");
        var message = Text("");
        var modal = new Window { Owner = this, Title = title, Width = 410, SizeToContent = SizeToContent.Height,
            Background = Background, Foreground = Ink, WindowStartupLocation = WindowStartupLocation.CenterOwner, Content = form };
        form.Children.Add(Text(creating ? "Название" : "Текст"));
        form.Children.Add(first);
        if (creating)
        {
            form.Children.Add(Text("Описание"));
            form.Children.Add(description);
            form.Children.Add(category);
        }
        string? filename = null;
        var post = Guid.NewGuid();
        if (sendFile != null)
        {
            var pick = new Button { Content = "Добавить фото, видео или файл", Padding = new Thickness(10) };
            pick.Click += (_, _) =>
            {
                var dialog = new Microsoft.Win32.OpenFileDialog { CheckFileExists = true };
                if (dialog.ShowDialog(modal) != true) return;
                filename = dialog.FileName;
                post = Guid.NewGuid();
                pick.Content = Path.GetFileName(filename);
            };
            form.Children.Add(pick);
        }
        form.Children.Add(message);
        var submit = new Button { Content = creating ? "Создать" : "Отправить", Padding = new Thickness(10), IsDefault = true };
        var saving = false;
        modal.Closing += (_, e) => e.Cancel = saving;
        submit.Click += async (_, _) =>
        {
            var text = first.Text.Trim();
            if (filename == null && text.Length < (creating ? 2 : 1)) { message.Text = "Заполни поле"; return; }
            if (filename != null && text.Length > 400) { message.Text = "Подпись может содержать до 400 символов"; return; }
            saving = true;
            form.IsEnabled = false;
            try
            {
                var kind = Categories[category.SelectedIndex].Id;
                if (filename != null && sendFile != null) await sendFile(filename, text, post);
                else await save(text, description.Text.Trim(), kind.Length == 0 ? "other" : kind);
                saving = false;
                modal.DialogResult = true;
            }
            catch (Exception error) { message.Text = error.Message; }
            finally { saving = false; form.IsEnabled = true; }
        };
        form.Children.Add(submit);
        modal.Loaded += (_, _) => first.Focus();
        return modal.ShowDialog() == true;
    }
}
