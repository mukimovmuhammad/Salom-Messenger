using System;
using System.Collections.Generic;
using System.Linq;
using System.Net.WebSockets;
using System.Threading;
using System.Threading.Tasks;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Input;
using System.Windows.Media;

namespace Salom.Desktop
{
    public partial class GroupsWindow : Window
    {
        private readonly DesktopClient _client;
        private readonly List<DesktopClient.GroupInfo> _groups = new();
        private readonly List<GroupMessageViewModel> _messages = new();
        private string _activeGroupId = "";

        internal GroupsWindow(DesktopClient client)
        {
            InitializeComponent();
            _client = client;
            Loaded += async (_, _) =>
            {
                await RefreshGroupsAsync();
            };
        }

        private CancellationTokenSource? _rtCts;

        protected override void OnClosed(EventArgs e)
        {
            _rtCts?.Cancel();
            base.OnClosed(e);
        }

        private async Task StartRealtimeLoopAsync(CancellationToken ct)
        {
            var retry = TimeSpan.FromSeconds(1);
            while (!ct.IsCancellationRequested)
            {
                try
                {
                    using var socket = await _client.ConnectRealtimeAsync("*", ct);
                    var sub = System.Text.Encoding.UTF8.GetBytes("{\"type\":\"subscribe\",\"peer_id\":\"*\"}");
                    await socket.SendAsync(sub, WebSocketMessageType.Text, true, ct);
                    retry = TimeSpan.FromSeconds(1);
                    while (!ct.IsCancellationRequested && socket.State == WebSocketState.Open)
                    {
                        using var doc = await _client.ReceiveRealtimeEventAsync(socket, ct);
                        if (doc is null) break;
                        var payload = doc.RootElement;
                        if (payload.TryGetProperty("type", out var tv) && tv.GetString() == "group_event"
                            && payload.TryGetProperty("group_id", out var gv) && gv.GetString() == _activeGroupId)
                        {
                            await Dispatcher.InvokeAsync(LoadMessagesAsync);
                        }
                    }
                }
                catch (OperationCanceledException) when (ct.IsCancellationRequested) { break; }
                catch
                {
                    try { await Task.Delay(retry, ct); }
                    catch (OperationCanceledException) { break; }
                    retry = TimeSpan.FromSeconds(Math.Min(30, retry.TotalSeconds * 2));
                }
            }
        }

        private async void RetryGroups_Click(object sender, RoutedEventArgs e) => await RefreshGroupsAsync();

        private async Task RefreshGroupsAsync()
        {
            RetryGroups.IsEnabled = false;
            try
            {
                var groups = await _client.GroupsAsync();
                if (!IsLoaded) return;
                GroupLoadError.Visibility = RetryGroups.Visibility = Visibility.Collapsed;
                GroupActions.IsEnabled = true;
                if (_rtCts == null)
                {
                    _rtCts = new CancellationTokenSource();
                    _ = StartRealtimeLoopAsync(_rtCts.Token);
                }
                _groups.Clear();
                _groups.AddRange(groups);
                GroupsList.ItemsSource = _groups.Select(g => new GroupItemViewModel(g)).ToList();
                if (_activeGroupId != "" && _groups.Any(g => g.Id == _activeGroupId))
                    GroupsList.SelectedItem = GroupsList.Items.Cast<GroupItemViewModel>().First(v => v.Id == _activeGroupId);
            }
            catch (System.Net.Http.HttpRequestException error) when (error.StatusCode == System.Net.HttpStatusCode.NotFound)
            {
                ShowGroupLoadError("Группы пока недоступны на сервере. Попробуй позже.");
            }
            catch (Exception) { ShowGroupLoadError("Не удалось загрузить группы. Проверь подключение."); }
            finally { RetryGroups.IsEnabled = true; }
        }

        private void ShowGroupLoadError(string message)
        {
            if (!IsLoaded) return;
            GroupActions.IsEnabled = false;
            GroupLoadError.Text = message;
            GroupLoadError.Visibility = RetryGroups.Visibility = Visibility.Visible;
        }

        private async void Create_Click(object sender, RoutedEventArgs e)
        {
            var title = NewGroupName.Text.Trim();
            if (title.Length < 2) { ShowToast("Укажи название группы (мин. 2 символа)"); return; }
            NewGroupName.IsEnabled = false;
            try
            {
                await _client.CreateGroupAsync(title, "");
                NewGroupName.Clear();
                await RefreshGroupsAsync();
            }
            catch (Exception error) { ShowToast(error.Message); }
            finally { NewGroupName.IsEnabled = true; }
        }

        private async void AddMember_Click(object sender, RoutedEventArgs e)
        {
            if (_activeGroupId == "") { ShowToast("Сначала выбери группу"); return; }
            var username = MemberName.Text.Trim().TrimStart('@');
            if (username.Length < 1) { ShowToast("Введи username участника"); return; }
            MemberName.IsEnabled = false;
            try
            {
                await _client.AddGroupMemberAsync(_activeGroupId, username);
                MemberName.Clear();
                await RefreshGroupsAsync();
            }
            catch (Exception error) { ShowToast(error.Message); }
            finally { MemberName.IsEnabled = true; }
        }

        private async void GroupsList_SelectionChanged(object sender, SelectionChangedEventArgs e)
        {
            if (GroupsList.SelectedItem is not GroupItemViewModel vm) return;
            _activeGroupId = vm.Id;
            GroupTitle.Text = vm.Title;
            await LoadMessagesAsync();
        }

        private async Task LoadMessagesAsync()
        {
            try
            {
                var messages = await _client.GroupMessagesAsync(_activeGroupId);
                _messages.Clear();
                _messages.AddRange(messages.Select(m => new GroupMessageViewModel(m)));
                MessagesList.ItemsSource = _messages;
                if (_messages.Count > 0) MessagesList.ScrollIntoView(_messages[^1]);
            }
            catch (Exception error) { ShowToast(error.Message); }
        }

        private async void Send_Click(object sender, RoutedEventArgs e) => await SendAsync();

        private async void ChatInput_KeyDown(object sender, System.Windows.Input.KeyEventArgs e)
        {
            if (e.Key == Key.Enter) await SendAsync();
        }

        private async Task SendAsync()
        {
            if (_activeGroupId == "") { ShowToast("Сначала выбери группу"); return; }
            var text = ChatInput.Text.Trim();
            if (text.Length < 1) return;
            ChatInput.IsEnabled = false;
            try
            {
                var sent = await _client.SendGroupMessageAsync(_activeGroupId, text, Guid.NewGuid().ToString());
                _messages.Add(new GroupMessageViewModel(sent));
                MessagesList.ItemsSource = _messages;
                ChatInput.Clear();
                MessagesList.ScrollIntoView(_messages[^1]);
            }
            catch (Exception error) { ShowToast(error.Message); }
            finally { ChatInput.IsEnabled = true; }
        }

        private void ShowToast(string message)
        {
            System.Windows.MessageBox.Show(this, message, "Салом · Группы", MessageBoxButton.OK, MessageBoxImage.Information);
        }
    }

    internal sealed class GroupItemViewModel
    {
        public GroupItemViewModel(DesktopClient.GroupInfo group) { Id = group.Id; Title = group.Title; MembersLabel = $"{group.Members} участников · {group.MyRole}"; }
        public string Id { get; }
        public string Title { get; }
        public string MembersLabel { get; }
    }

    internal sealed class GroupMessageViewModel
    {
        public GroupMessageViewModel(DesktopClient.GroupMessageInfo m)
        {
            Display = (m.Mine ? "Вы: " : m.SenderName + ": ") + m.Text + (m.ReactionSummary.Length > 0 ? "   " + m.ReactionSummary : "");
            Align = m.Mine ? System.Windows.HorizontalAlignment.Right : System.Windows.HorizontalAlignment.Left;
        }
        public string Display { get; }
        public System.Windows.HorizontalAlignment Align { get; }
    }
}
