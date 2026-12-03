/* 轻聊聊天室系统 - 公共大厅 + 私聊
   初版改造：
   - 登录后默认进入公共大厅，消息通过 WebSocket 广播给所有在线用户
   - 右侧在线成员列表，按用户去重；同一账号支持多窗口同时在线
   - 可通过唯一用户 ID 精确添加好友，再点击左侧好友进入私聊
   - 大厅与私聊均使用游标分页；WebSocket 断开时自动重连并走 HTTP 兜底 */
(function () {
    'use strict';

    const body = document.body;
    const userId = body.dataset.userId || '';
    const myNickname = body.dataset.userNickname || '';
    const pageSize = parseInt(body.dataset.pageSize || '20', 10);
    const maxLength = parseInt(body.dataset.maxLength || '500', 10);
    const heartbeatSeconds = parseInt(body.dataset.heartbeat || '25', 10);

    const els = {
        friendList: document.getElementById('friendList'),
        messageList: document.getElementById('messageList'),
        sendForm: document.getElementById('sendForm'),
        messageInput: document.getElementById('messageInput'),
        sendBtn: document.getElementById('sendBtn'),
        chatTitle: document.getElementById('chatTitle'),
        peerStatus: document.getElementById('peerStatus'),
        peerAvatar: document.getElementById('peerAvatar'),
        loadMoreBar: document.getElementById('loadMoreBar'),
        loadMoreBtn: document.getElementById('loadMoreBtn'),
        wsState: document.getElementById('wsState'),
        userSearch: document.getElementById('userSearch'),
        searchResults: document.getElementById('searchResults'),
        counter: document.getElementById('counter'),
        msgSearchBox: document.getElementById('msgSearchBox'),
        msgSearchInput: document.getElementById('msgSearchInput'),
        msgSearchBtn: document.getElementById('msgSearchBtn'),
        msgSearchClear: document.getElementById('msgSearchClear'),
        lobbyBtn: document.getElementById('lobbyBtn'),
        lobbyUnread: document.getElementById('lobbyUnread'),
        roomPanel: document.getElementById('roomPanel'),
        memberList: document.getElementById('memberList'),
        memberCount: document.getElementById('memberCount'),
        myUserId: document.getElementById('myUserId'),
        copyIdBtn: document.getElementById('copyIdBtn'),
        addByIdForm: document.getElementById('addByIdForm'),
        friendIdInput: document.getElementById('friendIdInput'),
        idSearchResult: document.getElementById('idSearchResult'),
        scrollBottomBtn: document.getElementById('scrollBottomBtn')
    };

    /** 当前私聊状态；mode=lobby 时右侧区域显示公共大厅。 */
    const current = {
        mode: 'lobby',
        friendId: null,
        conversationId: null,
        nickname: '',
        online: false,
        nextCursor: null,
        hasMore: false,
        loading: false
    };

    /** 大厅独立维护自己的翻页状态，切到私聊再回来不会串游标。 */
    const lobby = {
        nextCursor: null,
        hasMore: false,
        loading: false,
        unread: 0,
        members: []
    };

    /* ---------------- 工具函数 ---------------- */

    function escapeHtml(value) {
        return String(value === null || value === undefined ? '' : value)
            .replace(/&/g, '&amp;')
            .replace(/</g, '&lt;')
            .replace(/>/g, '&gt;')
            .replace(/"/g, '&quot;')
            .replace(/'/g, '&#39;');
    }

    function initialOf(name) {
        const text = (name || '').trim();
        return text ? text.charAt(0) : '?';
    }

    let toastTimer = null;

    function toast(message) {
        let node = document.querySelector('.toast');
        if (!node) {
            node = document.createElement('div');
            node.className = 'toast';
            document.body.appendChild(node);
        }
        node.textContent = message;
        node.classList.remove('hidden');
        clearTimeout(toastTimer);
        toastTimer = setTimeout(() => node.classList.add('hidden'), 2600);
    }

    async function api(url, options) {
        const config = Object.assign({
            headers: {
                'Content-Type': 'application/json',
                'X-Requested-With': 'XMLHttpRequest'
            },
            credentials: 'same-origin'
        }, options || {});

        const response = await fetch(url, config);
        if (response.status === 401) {
            window.location.href = '/login';
            throw new Error('登录状态已失效');
        }
        let payload = null;
        try {
            payload = await response.json();
        } catch (e) {
            throw new Error('服务器响应异常');
        }
        if (!payload || payload.code !== 0) {
            throw new Error((payload && payload.message) || '请求失败');
        }
        return payload.data;
    }

    /* ---------------- WebSocket 连接 ---------------- */

    let socket = null;
    let reconnectDelay = 1000;
    let heartbeatTimer = null;

    function setWsState(online) {
        els.wsState.textContent = online ? '实时连接已建立' : '实时连接已断开，正在重连…';
        els.wsState.classList.toggle('offline', !online);
    }

    function connect() {
        const scheme = window.location.protocol === 'https:' ? 'wss' : 'ws';
        socket = new WebSocket(scheme + '://' + window.location.host + '/ws/chat');

        socket.onopen = function () {
            reconnectDelay = 1000;
            setWsState(true);
            startHeartbeat();
            refreshMembers();
            if (current.mode === 'private' && current.conversationId) {
                markRead(true);
            }
        };

        socket.onmessage = function (event) {
            let data = null;
            try {
                data = JSON.parse(event.data);
            } catch (e) {
                return;
            }
            handleWsMessage(data);
        };

        socket.onclose = function () {
            setWsState(false);
            stopHeartbeat();
            window.setTimeout(connect, reconnectDelay);
            reconnectDelay = Math.min(reconnectDelay * 2, 15000);
        };

        socket.onerror = function () {
            if (socket && socket.readyState === WebSocket.OPEN) {
                socket.close();
            }
        };
    }

    function isSocketOpen() {
        return socket && socket.readyState === WebSocket.OPEN;
    }

    function sendWs(payload) {
        if (isSocketOpen()) {
            socket.send(JSON.stringify(payload));
            return true;
        }
        return false;
    }

    function startHeartbeat() {
        stopHeartbeat();
        heartbeatTimer = window.setInterval(function () {
            if (isSocketOpen()) {
                socket.send(JSON.stringify({type: 'PING'}));
            } else {
                api('/api/users/heartbeat', {method: 'POST'}).catch(function () {
                });
            }
        }, heartbeatSeconds * 1000);
    }

    function stopHeartbeat() {
        if (heartbeatTimer) {
            window.clearInterval(heartbeatTimer);
            heartbeatTimer = null;
        }
    }

    function handleWsMessage(payload) {
        switch (payload.type) {
            case 'LOBBY_MESSAGE':
                onLobbyMessage(payload.data);
                break;
            case 'LOBBY_MEMBERS':
                renderMembers(payload.data || []);
                break;
            case 'MESSAGE':
                onIncomingMessage(payload.data);
                break;
            case 'SENT':
                if (current.mode === 'private' && payload.data
                    && payload.data.conversationId === current.conversationId) {
                    appendMessage(payload.data);
                    scrollToBottom();
                }
                updateFriendPreview(payload.data, false);
                break;
            case 'ERROR':
                toast(payload.message || '发送失败');
                break;
            case 'PRESENCE':
                onPresence(payload.data);
                break;
            case 'READ':
                if (current.mode === 'private') {
                    markMineRead();
                }
                break;
            default:
                break;
        }
    }

    /* ---------------- 公共大厅 ---------------- */

    async function openLobby() {
        current.mode = 'lobby';
        current.friendId = null;
        current.conversationId = null;
        current.nextCursor = null;
        current.hasMore = false;
        lobby.unread = 0;
        updateLobbyUnread();

        document.querySelectorAll('.friend-item').forEach(function (item) {
            item.classList.remove('active');
        });
        els.chatTitle.textContent = '公共大厅';
        els.peerAvatar.textContent = '大厅';
        els.peerStatus.textContent = '在线 ' + lobby.members.length + ' 人 · 所有在线用户都能看到消息';
        els.lobbyBtn.classList.add('hidden');
        els.roomPanel.classList.remove('hidden');
        els.msgSearchBox.classList.add('hidden');
        els.msgSearchClear.classList.add('hidden');
        els.messageInput.placeholder = '向公共大厅发言，Enter 发送，Shift + Enter 换行';
        els.messageList.classList.add('lobby');
        els.messageList.innerHTML = '';
        els.messageList.classList.add('empty');
        els.loadMoreBar.classList.add('hidden');

        await loadLobbyHistory(true);
        scrollToBottom();
        els.messageInput.focus();
    }

    function buildLobbyRow(message) {
        const mine = message.senderId === userId;
        const name = mine ? myNickname : (message.senderNickname || message.senderUsername || '用户');
        const row = document.createElement('div');
        row.className = 'msg-row lobby-msg ' + (mine ? 'mine' : 'other');
        row.dataset.messageId = message.id;
        const sender = mine ? '' :
            '<span class="sender-name">' + escapeHtml(name) + '</span>' +
            '<span class="sender-id" title="点击右侧成员可复制 ID">' + escapeHtml(message.senderId) + '</span>';
        row.innerHTML =
            '<div class="avatar sm">' + escapeHtml(initialOf(name)) + '</div>' +
            '<div><div class="msg-bubble">' + escapeHtml(message.content) + '</div>' +
            '<div class="msg-meta">' + sender +
            '<span>' + escapeHtml(message.sendTimeText || '') + '</span></div></div>';
        return row;
    }

    function appendLobbyMessage(message) {
        if (!message || els.messageList.querySelector('[data-message-id="' + message.id + '"]')) {
            return;
        }
        els.messageList.classList.remove('empty');
        els.messageList.appendChild(buildLobbyRow(message));
    }

    function renderLobbyMessages(items) {
        els.messageList.innerHTML = '';
        els.messageList.classList.toggle('empty', !items || items.length === 0);
        (items || []).forEach(function (m) {
            els.messageList.appendChild(buildLobbyRow(m));
        });
    }

    function onLobbyMessage(message) {
        if (!message) {
            return;
        }
        if (current.mode === 'lobby') {
            const shouldStick = isNearBottom();
            appendLobbyMessage(message);
            if (shouldStick) {
                scrollToBottom();
            }
        } else {
            lobby.unread++;
            updateLobbyUnread();
        }
    }

    function updateLobbyUnread() {
        els.lobbyUnread.textContent = String(lobby.unread);
        els.lobbyUnread.classList.toggle('hidden', lobby.unread <= 0);
    }

    async function loadLobbyHistory(reset) {
        if (lobby.loading || (!reset && !lobby.hasMore)) {
            return;
        }
        lobby.loading = true;
        els.loadMoreBtn.disabled = true;
        try {
            let url = '/api/lobby/messages?size=' + pageSize;
            if (!reset && lobby.nextCursor) {
                url += '&cursor=' + encodeURIComponent(lobby.nextCursor);
            }
            const page = await api(url);
            if (current.mode !== 'lobby') {
                return;
            }
            const items = page.items || [];
            if (reset) {
                renderLobbyMessages(items);
            } else {
                const anchor = els.messageList.firstChild;
                const fragment = document.createDocumentFragment();
                items.forEach(function (m) {
                    fragment.appendChild(buildLobbyRow(m));
                });
                els.messageList.insertBefore(fragment, anchor);
                els.messageList.classList.remove('empty');
                if (items.length) {
                    els.messageList.scrollTop = 60;
                }
            }
            lobby.nextCursor = page.nextCursor;
            lobby.hasMore = !!page.hasMore;
            els.loadMoreBar.classList.toggle('hidden', !lobby.hasMore);
        } catch (e) {
            toast(e.message);
        } finally {
            lobby.loading = false;
            els.loadMoreBtn.disabled = false;
        }
    }

    async function refreshMembers() {
        try {
            renderMembers(await api('/api/lobby/members'));
        } catch (e) {
            /* 成员名单也会随 WebSocket 上下线广播更新 */
        }
    }

    function renderMembers(members) {
        lobby.members = members || [];
        els.memberCount.textContent = String(lobby.members.length);
        els.memberList.innerHTML = lobby.members.map(function (m) {
            const self = m.id === userId;
            return '<li class="member-item' + (self ? ' self' : '') + '" data-member-id="' +
                escapeHtml(m.id) + '" title="' + escapeHtml(m.id) + '">' +
                '<div class="avatar sm">' + escapeHtml(initialOf(m.nickname)) +
                '<span class="dot online"></span></div>' +
                '<div class="member-info"><div class="member-name">' + escapeHtml(m.nickname) +
                (self ? '（我）' : '') + '</div><div class="member-id">' + escapeHtml(m.id) + '</div></div></li>';
        }).join('');
        if (current.mode === 'lobby') {
            els.peerStatus.textContent = '在线 ' + lobby.members.length + ' 人 · 所有在线用户都能看到消息';
        }
    }

    async function sendLobbyMessage(content) {
        if (!sendWs({type: 'LOBBY_TEXT', content: content})) {
            // WebSocket 未连接时走 HTTP；广播仍由服务端发出，本窗口也会收到
            await api('/api/lobby/messages', {
                method: 'POST',
                body: JSON.stringify({content: content})
            });
        }
    }

    /* ---------------- 好友列表与状态 ---------------- */

    function findFriendItem(friendId) {
        if (!els.friendList) {
            return null;
        }
        return els.friendList.querySelector('.friend-item[data-friend-id="' + friendId + '"]');
    }

    function setBadge(friendId, count) {
        const item = findFriendItem(friendId);
        if (!item) {
            return;
        }
        const badge = item.querySelector('.badge');
        if (!badge) {
            return;
        }
        badge.textContent = String(count);
        badge.classList.toggle('hidden', count <= 0);
    }

    function setOnlineDot(friendId, online) {
        const item = findFriendItem(friendId);
        if (!item) {
            return;
        }
        const dot = item.querySelector('.dot');
        if (dot) {
            dot.classList.toggle('online', !!online);
        }
        if (current.mode === 'private' && current.friendId === friendId) {
            current.online = !!online;
            els.peerStatus.textContent = online ? '在线' : '离线';
        }
    }

    function updateFriendPreview(message, incoming) {
        if (!message) {
            return;
        }
        const item = findFriendItem(message.senderId === userId ? message.receiverId : message.senderId);
        if (!item) {
            refreshFriends();
            return;
        }
        const preview = item.querySelector('.preview');
        if (preview) {
            preview.textContent = message.content;
        }
        const time = item.querySelector('.time');
        if (time) {
            time.textContent = message.sendTimeText || '';
        }
        if (incoming && (current.mode !== 'private' || message.conversationId !== current.conversationId)) {
            const badge = item.querySelector('.badge');
            const count = badge ? parseInt(badge.textContent || '0', 10) + 1 : 1;
            setBadge(item.dataset.friendId, count);
        }
        if (els.friendList && els.friendList.firstElementChild !== item) {
            els.friendList.insertBefore(item, els.friendList.firstElementChild);
        }
    }

    async function refreshFriends() {
        try {
            renderFriends(await api('/api/friends'));
        } catch (e) {
            /* 下次操作或刷新页面时恢复 */
        }
    }

    function renderFriends(friends) {
        if (!els.friendList) {
            return;
        }
        els.friendList.innerHTML = (friends || []).map(function (f) {
            const active = current.mode === 'private' && f.userId === current.friendId ? ' active' : '';
            const unread = f.unreadCount > 0 ? '' : ' hidden';
            return '<li class="friend-item' + active + '" data-friend-id="' + escapeHtml(f.userId) +
                '" data-conversation-id="' + escapeHtml(f.conversationId || '') +
                '" data-nickname="' + escapeHtml(f.nickname) + '">' +
                '<div class="avatar">' + escapeHtml(initialOf(f.nickname)) +
                '<span class="dot' + (f.online ? ' online' : '') + '"></span></div>' +
                '<div class="body"><div class="line1">' +
                '<span class="nickname">' + escapeHtml(f.nickname) + '</span>' +
                '<span class="time">' + escapeHtml(f.lastMessageTimeText || '') + '</span></div>' +
                '<div class="line1"><span class="preview">' +
                escapeHtml(f.lastMessageContent || '还没有聊天记录') + '</span>' +
                '<span class="badge' + unread + '">' + (f.unreadCount || 0) + '</span>' +
                '</div></div></li>';
        }).join('');
    }

    function onPresence(data) {
        if (data) {
            setOnlineDot(data.userId, data.online);
        }
    }

    /* ---------------- 私聊消息渲染 ---------------- */

    function buildRow(message) {
        const mine = message.senderId === userId;
        const row = document.createElement('div');
        row.className = 'msg-row ' + (mine ? 'mine' : 'other');
        row.dataset.messageId = message.id;
        const readFlag = mine
            ? '<span class="read-flag">' + (message.readStatus ? '已读' : '未读') + '</span>'
            : '';
        row.innerHTML =
            '<div class="avatar sm">' + escapeHtml(initialOf(mine ? myNickname : current.nickname)) + '</div>' +
            '<div><div class="msg-bubble">' + escapeHtml(message.content) + '</div>' +
            '<div class="msg-meta"><span>' + escapeHtml(message.sendTimeText || '') + '</span>' + readFlag + '</div></div>';
        return row;
    }

    function appendMessage(message) {
        if (!message || els.messageList.querySelector('[data-message-id="' + message.id + '"]')) {
            return;
        }
        els.messageList.classList.remove('empty');
        els.messageList.appendChild(buildRow(message));
    }

    function renderMessages(items) {
        els.messageList.innerHTML = '';
        els.messageList.classList.toggle('empty', !items || items.length === 0);
        (items || []).forEach(function (m) {
            els.messageList.appendChild(buildRow(m));
        });
    }

    function markMineRead() {
        els.messageList.querySelectorAll('.msg-row.mine .read-flag').forEach(function (flag) {
            flag.textContent = '已读';
        });
    }

    function scrollToBottom() {
        els.messageList.scrollTop = els.messageList.scrollHeight;
        if (els.scrollBottomBtn) {
            els.scrollBottomBtn.classList.add('hidden');
        }
    }

    function isNearBottom() {
        const el = els.messageList;
        return el.scrollHeight - el.scrollTop - el.clientHeight < 120;
    }

    function onIncomingMessage(message) {
        if (!message) {
            return;
        }
        if (current.mode === 'private' && current.conversationId
            && message.conversationId === current.conversationId) {
            const shouldStick = isNearBottom();
            appendMessage(message);
            if (shouldStick) {
                scrollToBottom();
            }
            markRead(true);
        } else {
            updateFriendPreview(message, true);
            const item = findFriendItem(message.senderId);
            const name = item ? item.dataset.nickname : '好友';
            toast('收到来自 ' + name + ' 的私聊消息');
        }
        if (!findFriendItem(message.senderId)) {
            refreshFriends();
        }
    }

    /* ---------------- 私聊会话加载 ---------------- */

    async function openConversation(friendId, nickname) {
        try {
            const conversation = await api('/api/conversations/with/' + encodeURIComponent(friendId));
            current.mode = 'private';
            current.friendId = friendId;
            current.conversationId = conversation.conversationId;
            current.nickname = conversation.peerNickname || nickname || '';
            current.online = !!conversation.peerOnline;
            current.nextCursor = null;
            current.hasMore = false;

            document.querySelectorAll('.friend-item').forEach(function (item) {
                item.classList.toggle('active', item.dataset.friendId === friendId);
            });

            els.chatTitle.textContent = current.nickname;
            els.peerStatus.textContent = current.online ? '在线' : '离线';
            els.peerAvatar.textContent = initialOf(current.nickname);
            els.lobbyBtn.classList.remove('hidden');
            els.roomPanel.classList.add('hidden');
            els.msgSearchBox.classList.remove('hidden');
            els.msgSearchClear.classList.add('hidden');
            els.messageList.classList.remove('lobby');
            els.messageList.innerHTML = '';
            els.messageList.classList.add('empty');
            els.messageInput.placeholder = '私聊 ' + current.nickname + '，Enter 发送';

            await loadHistory(true);
            markRead(true);
            scrollToBottom();
            els.messageInput.focus();
        } catch (e) {
            toast(e.message);
        }
    }

    async function loadHistory(reset) {
        if (current.mode !== 'private' || !current.conversationId || current.loading) {
            return;
        }
        if (!reset && !current.hasMore) {
            return;
        }
        const requestedConversation = current.conversationId;
        current.loading = true;
        els.loadMoreBtn.disabled = true;
        try {
            let url = '/api/conversations/' + encodeURIComponent(requestedConversation)
                + '/messages?size=' + pageSize;
            if (!reset && current.nextCursor) {
                url += '&cursor=' + encodeURIComponent(current.nextCursor);
            }
            const page = await api(url);
            if (current.mode !== 'private' || current.conversationId !== requestedConversation) {
                return;
            }
            const items = page.items || [];
            if (reset) {
                renderMessages(items);
            } else {
                const anchor = els.messageList.firstChild;
                const fragment = document.createDocumentFragment();
                items.forEach(function (m) {
                    fragment.appendChild(buildRow(m));
                });
                els.messageList.insertBefore(fragment, anchor);
                els.messageList.classList.remove('empty');
                if (items.length) {
                    els.messageList.scrollTop = 60;
                }
            }
            current.nextCursor = page.nextCursor;
            current.hasMore = !!page.hasMore;
            els.loadMoreBar.classList.toggle('hidden', !current.hasMore);
        } catch (e) {
            toast(e.message);
        } finally {
            current.loading = false;
            els.loadMoreBtn.disabled = false;
        }
    }

    async function markRead(silent) {
        if (current.mode !== 'private' || !current.conversationId) {
            return;
        }
        setBadge(current.friendId, 0);
        const sent = sendWs({type: 'READ', conversationId: current.conversationId});
        if (!sent) {
            try {
                await api('/api/conversations/' + encodeURIComponent(current.conversationId) + '/read',
                    {method: 'POST'});
            } catch (e) {
                if (!silent) {
                    toast(e.message);
                }
            }
        }
        markMineRead();
    }

    /* ---------------- 发送消息（按当前模式分流） ---------------- */

    async function sendMessage() {
        const content = els.messageInput.value.trim();
        if (!content) {
            return;
        }
        if (current.mode === 'private' && !current.friendId) {
            toast('请先选择好友');
            return;
        }
        if (content.length > maxLength) {
            toast('消息长度不能超过 ' + maxLength + ' 字');
            return;
        }
        els.sendBtn.disabled = true;
        try {
            if (current.mode === 'lobby') {
                await sendLobbyMessage(content);
            } else if (!sendWs({type: 'TEXT', receiverId: current.friendId, content: content})) {
                const view = await api('/api/messages', {
                    method: 'POST',
                    body: JSON.stringify({receiverId: current.friendId, content: content})
                });
                appendMessage(view);
                updateFriendPreview(view, false);
                scrollToBottom();
            }
            els.messageInput.value = '';
            updateCounter();
            els.messageInput.style.height = 'auto';
        } catch (e) {
            toast(e.message);
        } finally {
            els.sendBtn.disabled = false;
        }
    }

    function updateCounter() {
        els.counter.textContent = els.messageInput.value.length + '/' + maxLength;
    }

    /* ---------------- 用户搜索与按唯一 ID 加好友 ---------------- */

    let searchTimer = null;

    function searchUsers(keyword) {
        window.clearTimeout(searchTimer);
        if (!keyword) {
            els.searchResults.classList.add('hidden');
            els.searchResults.innerHTML = '';
            return;
        }
        searchTimer = window.setTimeout(async function () {
            try {
                renderSearchResults(await api('/api/users/search?keyword=' + encodeURIComponent(keyword)));
            } catch (e) {
                toast(e.message);
            }
        }, 280);
    }

    function userActionHtml(user) {
        if (user.friend) {
            return '<button class="btn btn-sm btn-ghost js-open-found" data-user-id="' +
                escapeHtml(user.id) + '" data-nickname="' + escapeHtml(user.nickname) + '">私聊</button>';
        }
        if (user.requestPending) {
            return '<span class="tag admin">待处理</span>';
        }
        return '<button class="btn btn-sm js-add-friend" data-user-id="' +
            escapeHtml(user.id) + '">加好友</button>';
    }

    function renderSearchResults(users) {
        if (!users || !users.length) {
            els.searchResults.innerHTML = '<div class="empty-tip">没有找到匹配的用户</div>';
            els.searchResults.classList.remove('hidden');
            return;
        }
        els.searchResults.innerHTML = users.map(function (u) {
            return '<div class="search-item"><div class="avatar sm">' + escapeHtml(initialOf(u.nickname)) +
                '</div><div class="info"><div class="n">' + escapeHtml(u.nickname) +
                '</div><div class="u">@' + escapeHtml(u.username) + ' · ' + escapeHtml(u.id) +
                '</div></div>' + userActionHtml(u) + '</div>';
        }).join('');
        els.searchResults.classList.remove('hidden');
    }

    async function lookupUserById(id) {
        const targetId = (id || '').trim();
        if (!targetId) {
            toast('请输入对方唯一 ID');
            return;
        }
        els.idSearchResult.classList.remove('hidden');
        els.idSearchResult.innerHTML = '<div class="empty-tip">正在查找…</div>';
        try {
            const user = await api('/api/users/by-id/' + encodeURIComponent(targetId));
            els.idSearchResult.innerHTML =
                '<div class="search-item"><div class="avatar sm">' + escapeHtml(initialOf(user.nickname)) +
                '</div><div class="info"><div class="n">' + escapeHtml(user.nickname) + '</div>' +
                '<div class="u">@' + escapeHtml(user.username) + '</div></div>' + userActionHtml(user) + '</div>';
        } catch (e) {
            els.idSearchResult.innerHTML = '<div class="empty-tip error-text">' + escapeHtml(e.message) + '</div>';
        }
    }

    async function addFriend(button) {
        try {
            await api('/api/friends/requests', {
                method: 'POST',
                body: JSON.stringify({toUserId: button.dataset.userId})
            });
            button.outerHTML = '<span class="tag admin">待处理</span>';
            toast('好友申请已发送');
        } catch (e) {
            toast(e.message);
        }
    }

    /* ---------------- 事件绑定 ---------------- */

    els.friendList.addEventListener('click', function (event) {
        const item = event.target.closest('.friend-item');
        if (item) {
            openConversation(item.dataset.friendId, item.dataset.nickname);
        }
    });

    els.lobbyBtn.addEventListener('click', openLobby);

    els.memberList.addEventListener('click', function (event) {
        const item = event.target.closest('.member-item');
        if (!item) {
            return;
        }
        if (item.dataset.memberId === userId) {
            toast('这是你自己的 ID：' + userId);
            return;
        }
        els.friendIdInput.value = item.dataset.memberId;
        lookupUserById(item.dataset.memberId);
    });

    els.addByIdForm.addEventListener('submit', function (event) {
        event.preventDefault();
        lookupUserById(els.friendIdInput.value);
    });

    els.idSearchResult.addEventListener('click', function (event) {
        const add = event.target.closest('.js-add-friend');
        if (add) {
            addFriend(add);
            return;
        }
        const open = event.target.closest('.js-open-found');
        if (open) {
            openConversation(open.dataset.userId, open.dataset.nickname);
        }
    });

    els.copyIdBtn.addEventListener('click', async function () {
        try {
            await navigator.clipboard.writeText(userId);
            toast('我的 ID 已复制：' + userId);
        } catch (e) {
            els.friendIdInput.value = userId;
            els.friendIdInput.select();
            toast('已选中 ID，请按 Ctrl+C 复制');
        }
    });

    document.querySelectorAll('.js-accept').forEach(function (button) {
        button.addEventListener('click', async function () {
            const box = button.closest('[data-request-id]');
            try {
                await api('/api/friends/requests/' + encodeURIComponent(box.dataset.requestId) + '/accept',
                    {method: 'POST'});
                toast('已添加好友，可以开始私聊');
                window.setTimeout(function () {
                    window.location.reload();
                }, 600);
            } catch (e) {
                toast(e.message);
            }
        });
    });

    document.querySelectorAll('.js-reject').forEach(function (button) {
        button.addEventListener('click', async function () {
            const box = button.closest('[data-request-id]');
            try {
                await api('/api/friends/requests/' + encodeURIComponent(box.dataset.requestId) + '/reject',
                    {method: 'POST'});
                box.remove();
            } catch (e) {
                toast(e.message);
            }
        });
    });

    els.userSearch.addEventListener('input', function () {
        searchUsers(els.userSearch.value.trim());
    });

    els.searchResults.addEventListener('click', function (event) {
        const add = event.target.closest('.js-add-friend');
        if (add) {
            addFriend(add);
            return;
        }
        const open = event.target.closest('.js-open-found');
        if (open) {
            els.searchResults.classList.add('hidden');
            openConversation(open.dataset.userId, open.dataset.nickname);
        }
    });

    document.addEventListener('click', function (event) {
        if (!els.searchResults.contains(event.target) && event.target !== els.userSearch) {
            els.searchResults.classList.add('hidden');
        }
    });

    els.sendForm.addEventListener('submit', function (event) {
        event.preventDefault();
        sendMessage();
    });

    els.messageInput.addEventListener('keydown', function (event) {
        if (event.key === 'Enter' && !event.shiftKey) {
            event.preventDefault();
            sendMessage();
        }
    });

    els.messageInput.addEventListener('input', function () {
        updateCounter();
        els.messageInput.style.height = 'auto';
        els.messageInput.style.height = Math.min(els.messageInput.scrollHeight, 120) + 'px';
    });

    els.loadMoreBtn.addEventListener('click', function () {
        if (current.mode === 'lobby') {
            loadLobbyHistory(false);
        } else {
            loadHistory(false);
        }
    });

    els.messageList.addEventListener('scroll', function () {
        if (els.scrollBottomBtn) {
            els.scrollBottomBtn.classList.toggle('hidden', isNearBottom());
        }
        if (els.messageList.scrollTop >= 30) {
            return;
        }
        if (current.mode === 'lobby' && lobby.hasMore && !lobby.loading) {
            loadLobbyHistory(false);
        } else if (current.mode === 'private' && current.hasMore && !current.loading) {
            loadHistory(false);
        }
    });

    if (els.scrollBottomBtn) {
        els.scrollBottomBtn.addEventListener('click', scrollToBottom);
    }

    els.msgSearchBtn.addEventListener('click', async function () {
        const keyword = els.msgSearchInput.value.trim();
        if (!keyword || current.mode !== 'private' || !current.conversationId) {
            return;
        }
        try {
            const results = await api('/api/conversations/' + encodeURIComponent(current.conversationId)
                + '/messages/search?keyword=' + encodeURIComponent(keyword));
            renderMessages(results);
            if (!results.length) {
                toast('没有匹配的聊天记录');
            }
            els.msgSearchClear.classList.remove('hidden');
        } catch (e) {
            toast(e.message);
        }
    });

    els.msgSearchClear.addEventListener('click', async function () {
        els.msgSearchInput.value = '';
        els.msgSearchClear.classList.add('hidden');
        await loadHistory(true);
        scrollToBottom();
    });

    /* ---------------- 初始化：登录即进入公共大厅 ---------------- */

    updateCounter();
    connect();
    openLobby();

    window.addEventListener('beforeunload', function () {
        if (isSocketOpen()) {
            socket.close();
        }
    });
})();
