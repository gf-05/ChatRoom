/* 轻聊聊天室系统 - 管理后台脚本
   设计文档 2.2 系统管理模块：用户分页查询、封禁/解封、基础统计刷新。 */
(function () {
    'use strict';

    const els = {
        tbody: document.getElementById('userTableBody'),
        keyword: document.getElementById('keyword'),
        refreshBtn: document.getElementById('refreshBtn'),
        prevPage: document.getElementById('prevPage'),
        nextPage: document.getElementById('nextPage'),
        pageInfo: document.getElementById('pageInfo'),
        onlineUsers: document.getElementById('onlineUsers'),
        mongoStatus: document.getElementById('mongoStatus'),
        redisStatus: document.getElementById('redisStatus')
    };

    const state = {page: 0, size: 10, totalPages: 0};

    function escapeHtml(value) {
        return String(value === null || value === undefined ? '' : value)
            .replace(/&/g, '&amp;')
            .replace(/</g, '&lt;')
            .replace(/>/g, '&gt;')
            .replace(/"/g, '&quot;')
            .replace(/'/g, '&#39;');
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
        toastTimer = setTimeout(function () {
            node.classList.add('hidden');
        }, 2600);
    }

    async function api(url, options) {
        const config = Object.assign({
            headers: {'Content-Type': 'application/json', 'X-Requested-With': 'XMLHttpRequest'},
            credentials: 'same-origin'
        }, options || {});
        const response = await fetch(url, config);
        if (response.status === 401) {
            window.location.href = '/login';
            throw new Error('登录状态已失效');
        }
        if (response.status === 403) {
            throw new Error('需要管理员权限');
        }
        const payload = await response.json().catch(function () {
            return {code: 1, message: '服务器响应异常'};
        });
        if (!payload || payload.code !== 0) {
            throw new Error((payload && payload.message) || '请求失败');
        }
        return payload.data;
    }

    function statusTag(status) {
        return status === 'BANNED'
            ? '<span class="tag banned">已封禁</span>'
            : '<span class="tag normal">正常</span>';
    }

    function roleTag(role) {
        return role === 'ADMIN'
            ? '<span class="tag admin">管理员</span>'
            : '<span class="tag">普通用户</span>';
    }

    async function loadUsers() {
        els.tbody.innerHTML = '<tr><td colspan="7" style="color:#98a1ad">加载中…</td></tr>';
        try {
            const keyword = els.keyword.value.trim();
            const data = await api('/api/admin/users?page=' + state.page + '&size=' + state.size
                + (keyword ? '&keyword=' + encodeURIComponent(keyword) : ''));
            state.totalPages = data.totalPages || 0;
            renderRows(data.items || []);
            els.pageInfo.textContent = '第 ' + ((data.page || 0) + 1) + ' / ' + Math.max(1, data.totalPages)
                + ' 页，共 ' + data.totalElements + ' 个用户';
            els.prevPage.disabled = state.page <= 0;
            els.nextPage.disabled = state.page >= state.totalPages - 1;
        } catch (e) {
            els.tbody.innerHTML = '<tr><td colspan="7" style="color:#d94a3d">' + escapeHtml(e.message) + '</td></tr>';
        }
    }

    function renderRows(items) {
        if (!items.length) {
            els.tbody.innerHTML = '<tr><td colspan="7" style="color:#98a1ad">没有匹配的用户</td></tr>';
            return;
        }
        els.tbody.innerHTML = items.map(function (u) {
            const action = u.status === 'BANNED'
                ? '<button class="btn btn-sm btn-ghost js-unban" data-user-id="' + escapeHtml(u.id) + '">解封</button>'
                : '<button class="btn btn-sm btn-danger js-ban" data-user-id="' + escapeHtml(u.id) + '">封禁</button>';
            return '<tr>' +
                '<td>' + escapeHtml(u.id) + '</td>' +
                '<td>' + escapeHtml(u.username) + '</td>' +
                '<td>' + escapeHtml(u.nickname) + '</td>' +
                '<td>' + roleTag(u.role) + '</td>' +
                '<td>' + statusTag(u.status) + '</td>' +
                '<td>' + escapeHtml(u.createTimeText) + '</td>' +
                '<td style="text-align:right">' + action + '</td>' +
                '</tr>';
        }).join('');
    }

    async function refreshStats() {
        try {
            const stats = await api('/api/admin/stats');
            if (els.onlineUsers) {
                els.onlineUsers.textContent = stats.onlineUsers;
            }
            if (els.mongoStatus) {
                els.mongoStatus.textContent = stats.mongoStatus;
                els.mongoStatus.className = 'value ' + (stats.mongoStatus === 'UP' ? 'up' : 'down');
            }
            if (els.redisStatus) {
                els.redisStatus.textContent = stats.redisStatus;
                els.redisStatus.className = 'value ' + (stats.redisStatus === 'UP' ? 'up' : 'down');
            }
        } catch (e) {
            /* 忽略统计刷新失败 */
        }
    }

    els.tbody.addEventListener('click', async function (event) {
        const banBtn = event.target.closest('.js-ban');
        const unbanBtn = event.target.closest('.js-unban');
        const button = banBtn || unbanBtn;
        if (!button) {
            return;
        }
        const action = banBtn ? 'ban' : 'unban';
        if (action === 'ban' && !window.confirm('确认封禁该用户？封禁后该用户无法登录和发送消息。')) {
            return;
        }
        try {
            await api('/api/admin/users/' + encodeURIComponent(button.dataset.userId) + '/' + action,
                {method: 'POST'});
            toast(action === 'ban' ? '已封禁' : '已解封');
            await loadUsers();
            refreshStats();
        } catch (e) {
            toast(e.message);
        }
    });

    els.refreshBtn.addEventListener('click', function () {
        state.page = 0;
        loadUsers();
        refreshStats();
    });

    els.keyword.addEventListener('keydown', function (event) {
        if (event.key === 'Enter') {
            event.preventDefault();
            state.page = 0;
            loadUsers();
        }
    });

    els.prevPage.addEventListener('click', function () {
        if (state.page > 0) {
            state.page -= 1;
            loadUsers();
        }
    });

    els.nextPage.addEventListener('click', function () {
        if (state.page < state.totalPages - 1) {
            state.page += 1;
            loadUsers();
        }
    });

    loadUsers();
    // 运行状态每 20 秒刷新一次，便于观察 MongoDB / Redis 停止后的表现（设计文档 7.4）
    window.setInterval(refreshStats, 20000);
})();
