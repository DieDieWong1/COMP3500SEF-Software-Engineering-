
// Message alert widget: bell button, unread badge and alert panel.
(async function () {
  var session = await SR.getSession();
  if (!session || session.role !== 'customer') return;

  // Customers only, and only on pages that have the site header.
  var header = document.querySelector('.site-header');
  if (!header) return;

  // Bell is added into the header so it sits next to the menu.
  var bell = document.createElement('button');
  bell.type = 'button';
  bell.id = 'notify-bell';
  bell.className = 'notify-bell';
  bell.setAttribute('aria-label', 'Message alerts');
  bell.innerHTML =
    '<span class="notify-icon">\uD83D\uDD14</span>' +
    '<span class="notify-count" id="notify-count" hidden></span>';
  header.appendChild(bell);

  // Panel is fixed-position, so no extra markup is needed per page.
  var panel = document.createElement('div');
  panel.className = 'notify-panel';
  panel.id = 'notify-panel';
  panel.hidden = true;
  panel.style.cssText = "position: fixed; top: 70px; right: 20px; width: 320px; max-height: 460px; background-color: #ffffff; border: 1px solid #d8dee6; border-radius: 8px; box-shadow: 0 10px 25px rgba(0,0,0,0.15); z-index: 9999; overflow: auto; text-align: left;";
  panel.innerHTML =
    '<div class="notify-head">' +
      '<strong>Message alerts</strong>' +
      '<button type="button" class="notify-link" id="notify-read-all">Mark all read</button>' +
    '</div>' +
    '<div class="notify-list" id="notify-list"></div>';
  document.body.appendChild(panel);

  var countBadge = document.getElementById('notify-count');
  var listEl = document.getElementById('notify-list');
  var readAllBtn = document.getElementById('notify-read-all');

  // Badge shows the unread count, capped at 99+.
  function setCount(count) {
    if (count > 0) {
      countBadge.hidden = false;
      countBadge.textContent = count > 99 ? '99+' : count;
    } else {
      countBadge.hidden = true;
    }
  }

  // Poll the unread count so the bell badge stays current.
  async function refreshCount() {
    setCount(await SR.notificationUnread());
  }

  // Each row links to the tracking page of its shipment.
  function renderList(items) {
    listEl.innerHTML = '';
    if (!items.length) {
      var empty = document.createElement('p');
      empty.className = 'notify-empty';
      empty.textContent = 'No alerts yet.';
      listEl.appendChild(empty);
      return;
    }

    items.forEach(function (item) {
      var isRead = !!(item.isRead || item.read);
      item.isRead = isRead;

      var row = document.createElement('div');
      row.className = 'notify-item' + (isRead ? '' : ' is-unread');
      row.style.cssText = "padding: 12px 16px; border-bottom: 1px solid #d8dee6; cursor: pointer; " + (isRead ? "" : "box-shadow: inset 3px 0 0 #1f6aad;");

      var title = document.createElement('div');
      title.className = 'notify-item-title';
      title.textContent = item.title;

      var body = document.createElement('div');
      body.className = 'notify-item-body';
      body.textContent = item.body;

      var meta = document.createElement('div');
      meta.className = 'notify-item-meta';
      meta.textContent =
        SR.formatWhen(item.createdAt) +
        (item.trackingNumber ? ' \u00B7 ' + item.trackingNumber : '');

      row.appendChild(title);
      row.appendChild(body);
      row.appendChild(meta);

      row.addEventListener('click', async function () {
        if (!item.isRead) {
          await SR.markNotificationRead(item.id);
          item.isRead = true;
          row.classList.remove('is-unread');
          row.style.boxShadow = '';
          await refreshCount();
        }
        var trackKey = item.trackingNumber || item.shipmentId;
        if (trackKey) {
          window.open('/track?id=' + encodeURIComponent(trackKey), '_blank');
        }
      });

      listEl.appendChild(row);
    });
  }

  async function loadList() {
    renderList(await SR.getNotifications());
  }

  // Opening the panel always reloads the list.
  async function togglePanel() {
    var open = panel.hidden;
    panel.hidden = !open;
    bell.classList.toggle('is-open', open);
    if (open) await loadList();
  }

  bell.addEventListener('click', function (event) {
    event.stopPropagation();
    togglePanel();
  });

  panel.addEventListener('click', function (event) {
    event.stopPropagation();
  });

  // Clicking anywhere else closes the panel.
  document.addEventListener('click', function () {
    if (!panel.hidden) {
      panel.hidden = true;
      bell.classList.remove('is-open');
    }
  });

  // Mark all, then refresh the badge and the list.
  readAllBtn.addEventListener('click', async function () {
    await SR.markAllNotificationsRead();
    await refreshCount();
    await loadList();
  });

  await refreshCount();
  // Refresh the badge on load and every 15 seconds.
  setInterval(refreshCount, 15000);
})();
