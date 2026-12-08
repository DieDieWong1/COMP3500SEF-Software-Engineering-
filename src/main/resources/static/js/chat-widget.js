
// Chat box widget: contact list, message thread, polling and staff transfer.
(async function () {
  var session = await SR.getSession();
  if (!session || !session.id) return;

  // Customers get chat only; staff and admins also get the transfer button.
  var isStaff = session.role === 'staff' || session.role === 'admin';

  // Markup is injected once, so every page gets the same widget.
  var html = `
    <button id="chat-fab" type="button" aria-label="Open chat">\uD83D\uDCAC<span id="chat-fab-badge" class="chat-fab-badge" hidden></span></button>
    <div id="chat-window" role="dialog" aria-label="Chat">
      <div id="chat-header">
        <button id="chat-back" class="chat-back" type="button" aria-label="Back" hidden>\u2190</button>
        <span id="chat-title">Chat</span>
        <button id="chat-transfer" class="chat-action" type="button" hidden>Transfer</button>
        <button id="chat-close" type="button" aria-label="Close chat">\u00D7</button>
      </div>
      <div id="chat-contacts-panel">
        <div id="chat-search-bar">
          <input id="chat-search-input" type="search" placeholder="Search name, role, or message..." autocomplete="off">
          <button id="chat-search-clear" type="button" aria-label="Clear search" hidden>\u00D7</button>
        </div>
        <div id="chat-contacts"></div>
      </div>
      <div id="chat-messages">
        <div id="msg-list"></div>
      </div>
      <form id="chat-input-row">
        <input id="chat-input" placeholder="Type a message..." autocomplete="off" maxlength="2000">
        <button id="chat-send" type="submit">Send</button>
      </form>
    </div>
  `;

  var shell = document.createElement('div');
  shell.innerHTML = html;
  while (shell.firstChild) document.body.appendChild(shell.firstChild);

  var fab = document.getElementById('chat-fab');
  var fabBadge = document.getElementById('chat-fab-badge');
  var win = document.getElementById('chat-window');
  var closeBtn = document.getElementById('chat-close');
  var backBtn = document.getElementById('chat-back');
  var transferBtn = document.getElementById('chat-transfer');
  var contactsPanel = document.getElementById('chat-contacts-panel');
  var searchInput = document.getElementById('chat-search-input');
  var searchClearBtn = document.getElementById('chat-search-clear');
  var contactsDiv = document.getElementById('chat-contacts');
  var msgDiv = document.getElementById('chat-messages');
  var inputRow = document.getElementById('chat-input-row');
  var msgList = document.getElementById('msg-list');
  var chatTitle = document.getElementById('chat-title');
  var input = document.getElementById('chat-input');

  // Widget state: open thread, transfer mode and the polling timer.
  var active = null;
  var transferMode = false;
  var pollTimer = null;
  var renderedLastId = null;
  var requestToken = 0;
  var allContacts = [];
  var transferCandidates = [];

  // FAB reopens the last thread if there is one, otherwise the contact list.
  fab.addEventListener('click', function () {
    win.classList.toggle('open');
    if (win.classList.contains('open')) {
      if (active && !transferMode) {
        showChatView();
        refreshThread();
        startPolling();
      } else {
        loadContacts();
      }
    }
  });

  // Closing the window stops the timer; the badge is refreshed later.
  closeBtn.addEventListener('click', function () {
    win.classList.remove('open');
    stopPolling();
  });

  backBtn.addEventListener('click', function () {
    if (transferMode) cancelTransfer();
    else showList();
  });

  transferBtn.addEventListener('click', showTransferPicker);

  function resetSearch() {
    searchInput.value = '';
    searchClearBtn.hidden = true;
  }

  // Filter the loaded contacts by name, role or last message preview.
  function applyContactFilter() {
    var keyword = searchInput.value.trim().toLowerCase();
    searchClearBtn.hidden = keyword.length === 0;

    var sourceList = transferMode ? transferCandidates : allContacts;
    if (!keyword) {
      renderContactItems(sourceList, transferMode, false);
      return;
    }

    var filtered = sourceList.filter(function (contact) {
      var name = (contact.name || '').toLowerCase();
      var role = (contact.role || '').toLowerCase();
      var preview = (contact.lastPreview || '').toLowerCase();
      return name.indexOf(keyword) !== -1 ||
             role.indexOf(keyword) !== -1 ||
             preview.indexOf(keyword) !== -1;
    });

    renderContactItems(filtered, transferMode, true);
  }

  searchInput.addEventListener('input', applyContactFilter);

  searchClearBtn.addEventListener('click', function () {
    resetSearch();
    applyContactFilter();
    searchInput.focus();
  });

  // Load once, then filter in the browser as the user types.
  async function loadContacts() {
    allContacts = await SR.getChatContacts();
    transferMode = false;
    renderContacts(allContacts, false);
    if (!active) showList();
  }

  function renderContacts(contacts, forTransfer) {
    renderContactItems(contacts, forTransfer, false);
  }

  // One contact row: name and role, last message preview, unread badge.
  function renderContactItems(contacts, forTransfer, isFiltered) {
    contactsDiv.innerHTML = '';
    if (!contacts.length) {
      var emptyMsg = isFiltered
        ? 'No matching contacts found.'
        : (forTransfer ? 'No other staff to transfer to.' : 'No one to chat with yet.');
      contactsDiv.innerHTML = '<p class="chat-empty">' + emptyMsg + '</p>';
      return;
    }

    contacts.forEach(function (contact) {
      var el = document.createElement('div');
      el.className = 'contact-item';

      var info = document.createElement('div');
      info.className = 'contact-info';

      var topRow = document.createElement('div');
      topRow.className = 'contact-top';

      var name = document.createElement('span');
      name.className = 'contact-name';
      name.textContent = contact.name;

      var role = document.createElement('span');
      role.className = 'contact-role';
      role.textContent = contact.role;

      topRow.appendChild(name);
      topRow.appendChild(role);
      info.appendChild(topRow);

      if (!forTransfer && contact.lastPreview) {
        var preview = document.createElement('div');
        preview.className = 'contact-preview';
        preview.textContent = contact.lastPreview;
        info.appendChild(preview);
      }

      el.appendChild(info);

      if (!forTransfer && contact.unread > 0) {
        var badge = document.createElement('span');
        badge.className = 'contact-unread';
        badge.textContent = contact.unread > 99 ? '99+' : contact.unread;
        el.appendChild(badge);
      }

      el.addEventListener('click', function () {
        if (forTransfer) doTransfer(contact);
        else openChat(contact.id, contact.name);
      });

      contactsDiv.appendChild(el);
    });
  }

  // Back to the list: drop the open thread and stop polling.
  function showList() {
    requestToken++;
    active = null;
    transferMode = false;
    resetSearch();
    stopPolling();
    contactsPanel.classList.add('active');
    msgDiv.classList.remove('active');
    inputRow.classList.remove('active');
    backBtn.hidden = true;
    transferBtn.hidden = true;
    chatTitle.textContent = 'Chats';
    applyContactFilter();
    refreshBadge();
  }

  // Thread view hides the list and enables the input row.
  function showChatView() {
    transferMode = false;
    contactsPanel.classList.remove('active');
    msgDiv.classList.add('active');
    inputRow.classList.add('active');
    backBtn.hidden = false;
    transferBtn.hidden = !isStaff;
    chatTitle.textContent = active.name;
  }

  // Opening a thread also marks it read and starts polling.
  async function openChat(userId, name) {
    var token = ++requestToken;
    active = { userId: userId, conversationId: null, name: name };
    transferMode = false;
    showChatView();

    msgList.innerHTML = '';
    renderedLastId = null;

    try {
      var data = await SR.openChat(userId);
      if (token !== requestToken || !active) return;

      active.conversationId = data.conversation_id;
      renderMessages(data.messages, true);
      var last = data.messages.length ? data.messages[data.messages.length - 1].id : null;
      await SR.markChatRead(data.conversation_id, last);
      refreshBadge();
    } catch (error) {
      if (token !== requestToken) return;
      var p = document.createElement('p');
      p.className = 'chat-empty';
      p.textContent = error.message;
      msgList.appendChild(p);
      return;
    }

    startPolling();
  }

  // Staff pick a colleague to hand the client over to.
  async function showTransferPicker() {
    if (!active) return;

    var contacts = await SR.getChatContacts();
    transferCandidates = contacts.filter(function (c) {
      return c.role !== 'customer' && c.id !== session.id && c.id !== active.userId;
    });

    transferMode = true;
    resetSearch();
    stopPolling();
    msgDiv.classList.remove('active');
    inputRow.classList.remove('active');
    contactsPanel.classList.add('active');
    backBtn.hidden = false;
    transferBtn.hidden = true;
    chatTitle.textContent = 'Transfer ' + active.name + ' to\u2026';

    renderContacts(transferCandidates, true);
  }

  function cancelTransfer() {
    if (active) openChat(active.userId, active.name);
    else showList();
  }

  // Confirm first, then refresh the list after the hand-off.
  async function doTransfer(target) {
    if (!active || !active.conversationId) return;

    var clientName = active.name;
    if (!window.confirm('Transfer ' + clientName + ' to ' + target.name + '?')) {
      return;
    }

    try {
      await SR.transferChat(active.conversationId, target.id);
      active = null;
      transferMode = false;
      await loadContacts();
      window.alert(clientName + ' was transferred to ' + target.name + '.');
    } catch (error) {
      window.alert(error.message);
    }
  }

  // Poll every two seconds while a thread is open.
  function startPolling() {
    stopPolling();
    pollTimer = setInterval(refreshThread, 2000);
  }

  function stopPolling() {
    if (pollTimer) {
      clearInterval(pollTimer);
      pollTimer = null;
    }
  }

  // Pull new messages, render them and move the read pointer.
  async function refreshThread() {
    if (!active || !active.conversationId || transferMode) return;

    var token = requestToken;
    var conversationId = active.conversationId;

    try {
      var data = await SR.pollMessages(conversationId, 0);
      if (token !== requestToken || !active || active.conversationId !== conversationId) return;

      renderMessages(data.messages, false);
      var last = data.messages.length ? data.messages[data.messages.length - 1].id : null;
      if (last) await SR.markChatRead(conversationId, last);
    } catch (error) {
      // keep last view; retry next tick
    }
  }

  // Draws system notices, transfer cards and normal message bubbles.
  function renderMessages(messages, force) {
    var newest = messages.length ? messages[messages.length - 1].id : null;
    if (!force && (!newest || newest === renderedLastId)) return;
    renderedLastId = newest;

    msgList.innerHTML = '';

    if (!messages.length) {
      var empty = document.createElement('p');
      empty.className = 'chat-empty';
      empty.textContent = 'No messages yet. Say hello.';
      msgList.appendChild(empty);
      return;
    }

    messages.forEach(function (message) {
      if (message.kind === 'system') {
        var notice = document.createElement('div');
        notice.className = 'msg-system';
        notice.textContent = message.body;
        msgList.appendChild(notice);
        return;
      }

      if (message.kind === 'transfer') {
        var card = document.createElement('div');
        card.className = 'msg-transfer';

        var text = document.createElement('div');
        text.textContent = message.body;
        card.appendChild(text);

        if (message.transferTo) {
          var button = document.createElement('button');
          button.type = 'button';
          button.textContent = 'Open chat with ' + message.transferTo.name;
          button.addEventListener('click', function () {
            openChat(message.transferTo.id, message.transferTo.name);
          });
          card.appendChild(button);
        }

        msgList.appendChild(card);
        return;
      }

      var bubble = document.createElement('div');
      bubble.className = 'msg-bubble ' + (message.mine ? 'msg-mine' : 'msg-theirs');
      bubble.textContent = message.body;
      bubble.title = SR.formatWhen(message.at);
      msgList.appendChild(bubble);
    });

    msgList.scrollTop = msgList.scrollHeight;
  }

  // Send on Enter and restore the text if the request fails.
  inputRow.addEventListener('submit', async function (e) {
    e.preventDefault();
    if (!active || transferMode) return;

    var text = input.value.trim();
    if (!text) return;

    input.value = '';
    input.disabled = true;

    try {
      var res = await SR.sendMessage(active.userId, text);
      if (res && res.conversation_id) {
        active.conversationId = res.conversation_id;
      }
      await refreshThread();
    } catch (error) {
      input.value = text;
      window.alert(error.message);
    }

    input.disabled = false;
    input.focus();
  });

  // Unread badge on the FAB, capped at 99+.
  async function refreshBadge() {
    var count = await SR.chatUnread();
    if (count > 0) {
      fabBadge.hidden = false;
      fabBadge.textContent = count > 99 ? '99+' : count;
    } else {
      fabBadge.hidden = true;
    }
  }

  refreshBadge();
  setInterval(function () {
    if (!win.classList.contains('open') || !active) refreshBadge();
  }, 10000);
})();
