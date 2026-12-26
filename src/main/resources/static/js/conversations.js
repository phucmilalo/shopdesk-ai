import { listen } from './realtime.js';
import { accessToken, api, currentUser } from './session.js';
import { $, element, formatTime, run, showError, showMessage, submitOnEnter } from './ui.js';

const PAGE_SIZE = 50;
const unread = new Set();
let filter = 'WAITING';
let openId = null;

export function startConversations() {
  listen(`/topic/shops/${currentUser().shopId}`, {
    getHeaders: async () => ({ Authorization: `Bearer ${await accessToken()}` }),
    onConnected: refresh,
    onUpdate: ({ conversationId, status, message }) => {
      if (message && conversationId === openId) show(message);
      else if (message?.sender === 'CUSTOMER') unread.add(conversationId);
      if (status && conversationId === openId) loadThread();
      loadList();
    },
  });
}

function refresh() {
  loadList();
  if (openId) loadThread();
}

async function loadList() {
  const status = filter;
  try {
    const [list, waiting] = await Promise.all([
      api(`/api/conversations?status=${status}&size=${PAGE_SIZE}`),
      api('/api/conversations?status=WAITING&size=1'),
    ]);
    if (status !== filter) return; // người dùng đã chuyển sang danh sách khác trong lúc chờ
    const total = list.page.totalElements;
    $('waiting-count').textContent = waiting.page.totalElements || '';
    $('conversation-list').replaceChildren(...list.content.map(toRow));
    $('conversation-note').textContent = total === 0 ? 'Không có hội thoại nào.'
      : total > PAGE_SIZE ? `Đang hiện ${PAGE_SIZE} trên tổng số ${total} hội thoại.` : '';
  } catch (error) {
    showError(error.message);
  }
}

function toRow({ id, status, assignedTo, updatedAt }) {
  const mine = assignedTo === currentUser().userId;
  const button = element('button', {},
    element('strong', { text: `Khách #${id}` }),
    element('time', { text: formatTime(updatedAt) }),
    element('span', { text: unread.has(id) ? 'Có tin mới' : status === 'ASSIGNED' && mine ? 'Bạn phụ trách' : '' }));
  button.type = 'button';
  button.className = unread.has(id) ? 'unread' : '';
  button.setAttribute('aria-current', id === openId);
  button.addEventListener('click', () => openThread(id));
  return element('li', {}, button);
}

function openThread(id) {
  openId = id;
  $('messages').replaceChildren();
  $('content').value = '';
  $('thread-title').textContent = `Khách #${id}`;
  $('thread').hidden = false;
  showError(null);
  loadThread();
}

async function loadThread() {
  const id = openId;
  try {
    const { status, assignedToMe, messages } = await api(`/api/conversations/${id}/messages`);
    if (id !== openId) return; // đã mở hội thoại khác trong lúc chờ
    unread.delete(id);
    messages.forEach(show);
    $('claim').hidden = status !== 'WAITING' && status !== 'BOT';
    $('close').hidden = status !== 'ASSIGNED';
    $('composer').hidden = !assignedToMe || status !== 'ASSIGNED';
    $('thread-note').textContent = status === 'CLOSED' ? 'Hội thoại đã kết thúc.'
      : status === 'ASSIGNED' && !assignedToMe ? 'Đồng nghiệp đang phụ trách hội thoại này.' : '';
    loadList();
  } catch (error) {
    showError(error.message);
  }
}

function show(message) {
  showMessage($('messages'), message, message.sender !== 'CUSTOMER');
}

$('filters').addEventListener('click', event => {
  const button = event.target.closest('button');
  if (!button) return;
  filter = button.dataset.status;
  $('filters').querySelectorAll('button').forEach(other => other.setAttribute('aria-pressed', other === button));
  loadList();
});

$('back').addEventListener('click', () => {
  openId = null;
  $('thread').hidden = true;
  loadList();
});

$('claim').addEventListener('click', () => run($('claim'), async () => {
  try {
    await api(`/api/conversations/${openId}/claim`, { method: 'POST' });
  } finally {
    await loadThread(); // người khác nhận trước thì cũng phải hiện trạng thái mới
  }
}));

$('close').addEventListener('click', () => {
  if (!confirm('Kết thúc hội thoại này?')) return;
  run($('close'), async () => {
    await api(`/api/conversations/${openId}/close`, { method: 'POST' });
    await loadThread();
  });
});

$('composer').addEventListener('submit', event => {
  event.preventDefault();
  const content = $('content').value.trim();
  const id = openId;
  if (!content) return;
  run($('send'), async () => {
    const message = await api(`/api/conversations/${id}/messages`, { method: 'POST', body: { content } });
    if (id !== openId) return;
    show(message);
    $('content').value = '';
    $('content').focus();
  });
});
submitOnEnter($('content'));

document.addEventListener('visibilitychange', () => {
  if (!document.hidden && currentUser()) refresh();
});
