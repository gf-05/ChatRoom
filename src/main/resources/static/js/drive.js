/* 轻聊聊天室 - 个人微云盘：配额、上传进度、文件列表与删除。 */
(function () {
    'use strict';

    const els = {
        alert: document.getElementById('driveAlert'),
        quotaPercent: document.getElementById('quotaPercent'),
        quotaFill: document.getElementById('quotaFill'),
        quotaUsed: document.getElementById('quotaUsed'),
        quotaTotal: document.getElementById('quotaTotal'),
        dropzone: document.getElementById('dropzone'),
        fileInput: document.getElementById('fileInput'),
        uploadList: document.getElementById('uploadList'),
        pendingHint: document.getElementById('pendingHint'),
        fileSearch: document.getElementById('fileSearch'),
        refreshBtn: document.getElementById('refreshBtn'),
        tbody: document.getElementById('fileTableBody'),
        pageInfo: document.getElementById('pageInfo'),
        prevPage: document.getElementById('prevPage'),
        nextPage: document.getElementById('nextPage')
    };

    const state = {page: 0, size: 20, totalPages: 0};
    let alertTimer = null;

    function escapeHtml(value) {
        return String(value === null || value === undefined ? '' : value)
            .replace(/&/g, '&amp;')
            .replace(/</g, '&lt;')
            .replace(/>/g, '&gt;')
            .replace(/"/g, '&quot;')
            .replace(/'/g, '&#39;');
    }

    function showAlert(message, isError) {
        els.alert.textContent = message;
        els.alert.classList.remove('hidden');
        els.alert.classList.toggle('alert-error', !!isError);
        els.alert.classList.toggle('alert-success', !isError);
        window.clearTimeout(alertTimer);
        alertTimer = window.setTimeout(function () {
            els.alert.classList.add('hidden');
        }, 4000);
    }

    async function api(url, options) {
        const response = await fetch(url, Object.assign({
            headers: {'Content-Type': 'application/json', 'X-Requested-With': 'XMLHttpRequest'},
            credentials: 'same-origin'
        }, options || {}));
        if (response.status === 401) {
            window.location.href = '/login';
            throw new Error('登录状态已失效');
        }
        const payload = await response.json().catch(function () {
            return {code: 1, message: '服务器响应异常'};
        });
        if (!payload || payload.code !== 0) {
            throw new Error((payload && payload.message) || '请求失败');
        }
        return payload.data;
    }

    async function loadQuota() {
        try {
            const quota = await api('/api/drive/quota');
            els.quotaUsed.textContent = '已用 ' + quota.usedText;
            els.quotaTotal.textContent = '共 ' + quota.quotaText;
            els.quotaPercent.textContent = quota.percent + '%';
            els.quotaFill.style.width = quota.percent + '%';
            els.quotaFill.classList.toggle('warn', quota.percent >= 80 && quota.percent < 100);
            els.quotaFill.classList.toggle('danger', quota.percent >= 100);
        } catch (e) {
            showAlert(e.message, true);
        }
    }

    async function loadFiles() {
        try {
            const keyword = els.fileSearch.value.trim();
            const url = '/api/drive/files?page=' + state.page + '&size=' + state.size
                + (keyword ? '&keyword=' + encodeURIComponent(keyword) : '');
            const page = await api(url);
            state.totalPages = page.totalPages;
            renderRows(page.items);
            els.pageInfo.textContent = '第 ' + (page.page + 1) + ' / '
                + Math.max(1, page.totalPages) + ' 页，共 ' + page.totalElements + ' 个文件';
            els.prevPage.disabled = state.page <= 0;
            els.nextPage.disabled = state.page >= state.totalPages - 1;
        } catch (e) {
            els.tbody.innerHTML = '<tr><td colspan="5" class="error-text">'
                + escapeHtml(e.message) + '</td></tr>';
        }
    }

    function renderRows(items) {
        if (!items || !items.length) {
            els.tbody.innerHTML = '<tr><td colspan="5" style="color:#96a1b6">还没有文件，上传一个试试</td></tr>';
            return;
        }
        els.tbody.innerHTML = items.map(function (file) {
            return '<tr>' +
                '<td class="file-name" title="' + escapeHtml(file.filename) + '">' + escapeHtml(file.filename) + '</td>' +
                '<td>' + escapeHtml(file.sizeText) + '</td>' +
                '<td><span class="tag">' + escapeHtml(file.contentType || '未知') + '</span></td>' +
                '<td>' + escapeHtml(file.uploadTimeText) + '</td>' +
                '<td style="text-align:right;white-space:nowrap">' +
                '<button class="btn btn-sm btn-ghost js-download" data-file-id="' + escapeHtml(file.fileId) + '">下载</button> ' +
                '<button class="btn btn-sm btn-danger js-delete" data-file-id="' + escapeHtml(file.fileId) + '">删除</button>' +
                '</td></tr>';
        }).join('');
    }

    function makeUploadRow(name) {
        const row = document.createElement('div');
        row.className = 'upload-row';
        row.innerHTML =
            '<div class="up-meta"><span class="up-name">' + escapeHtml(name) +
            '</span><span class="up-state">等待中</span></div>' +
            '<div class="up-track"><div class="up-fill"></div></div>';
        els.uploadList.appendChild(row);
        return {
            fill: row.querySelector('.up-fill'),
            state: row.querySelector('.up-state')
        };
    }

    function uploadOne(file, row) {
        return new Promise(function (resolve) {
            const xhr = new XMLHttpRequest();
            xhr.open('POST', '/api/drive/files');
            xhr.upload.onprogress = function (event) {
                if (!event.lengthComputable) {
                    return;
                }
                const percent = Math.min(100, Math.round(event.loaded * 100 / event.total));
                row.fill.style.width = percent + '%';
                row.state.textContent = percent + '%';
            };
            xhr.onload = function () {
                let payload = null;
                try {
                    payload = JSON.parse(xhr.responseText);
                } catch (e) {
                    payload = null;
                }
                if (payload && payload.code === 0) {
                    row.fill.style.width = '100%';
                    row.fill.classList.add('done');
                    row.state.textContent = '完成';
                    resolve(true);
                } else {
                    row.fill.classList.add('failed');
                    row.state.textContent = '失败';
                    showAlert((payload && payload.message) || '上传失败：' + file.name, true);
                    resolve(false);
                }
            };
            xhr.onerror = function () {
                row.fill.classList.add('failed');
                row.state.textContent = '失败';
                showAlert('上传失败：' + file.name, true);
                resolve(false);
            };
            const form = new FormData();
            form.append('file', file);
            xhr.send(form);
        });
    }

    async function uploadFiles(files) {
        if (!files || !files.length) {
            return;
        }
        els.pendingHint.textContent = '正在上传 ' + files.length + ' 个文件，服务端按用户排队处理…';
        const rows = Array.prototype.map.call(files, function (file) {
            return {file: file, row: makeUploadRow(file.name)};
        });
        const results = await Promise.allSettled(rows.map(function (item) {
            return uploadOne(item.file, item.row);
        }));
        const succeeded = results.filter(function (r) {
            return r.status === 'fulfilled' && r.value;
        }).length;
        els.pendingHint.textContent = '完成 ' + succeeded + ' / ' + files.length
            + ' 个文件 · 同一用户的多个文件由服务端队列串行处理';
        els.fileInput.value = '';
        await loadQuota();
        state.page = 0;
        await loadFiles();
    }

    els.dropzone.addEventListener('click', function () {
        els.fileInput.click();
    });
    els.fileInput.addEventListener('change', function () {
        uploadFiles(els.fileInput.files);
    });
    ['dragenter', 'dragover'].forEach(function (type) {
        els.dropzone.addEventListener(type, function (event) {
            event.preventDefault();
            els.dropzone.classList.add('dragover');
        });
    });
    ['dragleave', 'drop'].forEach(function (type) {
        els.dropzone.addEventListener(type, function (event) {
            event.preventDefault();
            els.dropzone.classList.remove('dragover');
        });
    });
    els.dropzone.addEventListener('drop', function (event) {
        uploadFiles(event.dataTransfer.files);
    });

    els.tbody.addEventListener('click', async function (event) {
        const download = event.target.closest('.js-download');
        if (download) {
            window.location.href = '/api/drive/files/'
                + encodeURIComponent(download.dataset.fileId) + '/download';
            return;
        }
        const remove = event.target.closest('.js-delete');
        if (!remove) {
            return;
        }
        if (!window.confirm('确认删除该文件？删除后空间会立即归还。')) {
            return;
        }
        try {
            await api('/api/drive/files/' + encodeURIComponent(remove.dataset.fileId),
                {method: 'DELETE'});
            showAlert('文件已删除', false);
            await loadQuota();
            await loadFiles();
        } catch (e) {
            showAlert(e.message, true);
        }
    });

    els.refreshBtn.addEventListener('click', function () {
        state.page = 0;
        loadQuota();
        loadFiles();
    });
    els.fileSearch.addEventListener('keydown', function (event) {
        if (event.key === 'Enter') {
            event.preventDefault();
            state.page = 0;
            loadFiles();
        }
    });
    els.prevPage.addEventListener('click', function () {
        if (state.page > 0) {
            state.page -= 1;
            loadFiles();
        }
    });
    els.nextPage.addEventListener('click', function () {
        if (state.page < state.totalPages - 1) {
            state.page += 1;
            loadFiles();
        }
    });

    loadQuota();
    loadFiles();
})();
