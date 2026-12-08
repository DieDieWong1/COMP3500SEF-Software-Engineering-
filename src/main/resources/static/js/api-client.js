
// Shared fetch helpers used by the chat box and message alert widgets.
(function (global) {
  'use strict';

  // Wrapper around fetch: JSON body in, JSON out, throws the server's message on failure.
  async function req(path, opts) {
    opts = opts || {};
    if (opts.body !== undefined) {
      opts.headers = Object.assign(
        { 'Content-Type': 'application/json; charset=utf-8' },
        opts.headers || {}
      );
      opts.body = JSON.stringify(opts.body);
    }
    const res = await fetch(path, Object.assign({ credentials: 'same-origin' }, opts));
    let data = null;
    try { data = await res.json(); } catch (e) {  }
    // The API replies { ok: false, error } for expected problems, so treat that as an error too.
    if (!res.ok || (data && data.ok === false)) {
      throw new Error((data && data.error) || ('Request failed (' + res.status + ')'));
    }
    return data || {};
  }

  // Session values are injected by the session fragment as window.SR_SESSION.
  function getSession() {
    return Promise.resolve(global.SR_SESSION || null);
  }

  // One place for every endpoint the widgets call.
  global.SR = {
    getSession,

    // Chat endpoints. Read-only helpers fall back to empty so the widget never breaks.
    getChatContacts: () => req('/api/chat/contacts').then(d => d.contacts).catch(() => []),
    openChat: (id) => req('/api/chat/open', { method: 'POST', body: { with: id } }),
    sendMessage: (to, body) => req('/api/chat/send', { method: 'POST', body: { to, body } }),
    pollMessages: (cid, afterId) => req(
      '/api/chat/poll?conversation_id=' + encodeURIComponent(cid) +
      '&after_id=' + encodeURIComponent(afterId || 0)
    ),
    markChatRead: (cid, lastId) => req('/api/chat/read', {
      method: 'POST',
      body: { conversation_id: cid, last_message_id: lastId }
    }).catch(() => {}),
    chatUnread: () => req('/api/chat/unread').then(d => d.unread).catch(() => 0),
    transferChat: (cid, toId, note) => req('/api/chat/transfer', {
      method: 'POST',
      body: { conversation_id: cid, to_user_id: toId, note: note || '' }
    }),

    // Alert endpoints.
    getNotifications: () => req('/api/notifications/list')
      .then(d => d.notifications).catch(() => []),
    notificationUnread: () => req('/api/notifications/unread')
      .then(d => d.unread).catch(() => 0),
    markNotificationRead: (id) => req('/api/notifications/read', {
      method: 'POST', body: { id }
    }).catch(() => {}),
    markAllNotificationsRead: () => req('/api/notifications/read-all', {
      method: 'POST'
    }).catch(() => {}),

    // Shared by the widgets; keeps dates in one format.
    formatWhen: (iso) => {
      if (!iso) return '';
      try {
        const d = new Date(iso);
        if (isNaN(d.getTime())) return iso;
        const p = (n) => String(n).padStart(2, '0');
        return d.getFullYear() + '/' + p(d.getMonth() + 1) + '/' + p(d.getDate()) +
               ' ' + p(d.getHours()) + ':' + p(d.getMinutes()) + ':' + p(d.getSeconds());
      } catch (e) { return iso; }
    }
  };
})(window);
