import { listen } from './realtime.js';

const shopKey = new URLSearchParams(location.search).get('shop') ?? '';
const storageKey = `chat:${shopKey}`;
const STATUS_TEXT = {
  BOT: 'Trợ lý tự động đang trả lời',
  WAITING: 'Đang chờ nhân viên',
  ASSIGNED: 'Nhân viên đang hỗ trợ bạn',
  CLOSED: 'Cuộc trò chuyện đã kết thúc',
};

const $ = id => document.getElementById(id);

/** { id, token } của hội thoại đang mở. Giữ trong localStorage để tải lại trang vẫn chat tiếp được. */
let conversation = JSON.parse(localStorage.getItem(storageKey));
let stopListening = () => {};

async function api(path, options = {}) {
  const response = await fetch(`/api/public${path}`, {
    ...options,
    headers: { 'Content-Type': 'application/json', 'X-Visitor-Token': conversation?.token ?? '' },
  }).catch(() => {
    throw new Error('Không có kết nối mạng, hãy thử lại');
  });
  const body = await response.json().catch(() => null);
  if (!response.ok) {
    throw Object.assign(new Error(body?.detail ?? 'Có lỗi xảy ra, hãy thử lại'), { status: response.status });
  }
  return body;
}

const conversationApi = (action, options) => api(`/conversations/${conversation.id}/${action}`, options);

function showError(message) {
  $('error').textContent = message ?? '';
  $('error').hidden = !message;
}

function showStatus(status) {
  $('status').textContent = STATUS_TEXT[status] ?? '';
  $('handoff').hidden = status !== 'BOT';
  $('close').hidden = !status || status === 'CLOSED';
  $('composer').hidden = status === 'CLOSED';
  $('restart').hidden = status !== 'CLOSED';
}

/** Một tin có thể tới hai lần (từ REST và từ WebSocket), nên bỏ qua tin đã hiện. */
function showMessage({ id, sender, content, createdAt }) {
  if (document.getElementById(`m${id}`)) return;
  const bubble = document.createElement('div');
  bubble.id = `m${id}`;
  bubble.className = sender === 'CUSTOMER' ? 'message mine' : 'message';
  // textContent chứ không phải innerHTML, để tin chứa mã HTML không chạy được
  bubble.textContent = content;
  const time = document.createElement('time');
  time.dateTime = createdAt;
  time.textContent = new Date(createdAt).toLocaleTimeString('vi-VN', { hour: '2-digit', minute: '2-digit' });
  bubble.append(time);
  $('messages').append(bubble);
  $('messages').scrollTop = $('messages').scrollHeight;
}

async function reload() {
  try {
    const history = await conversationApi('messages');
    showStatus(history.status);
    history.messages.forEach(showMessage);
  } catch (error) {
    if (error.status === 404) reset();
    else showError(error.message);
  }
}

function open() {
  stopListening = listen(`/topic/conversations/${conversation.id}`, {
    getHeaders: () => ({ 'X-Visitor-Token': conversation.token }),
    onConnected: reload,
    onUpdate: update => {
      if (update.status) showStatus(update.status);
      if (update.message) showMessage(update.message);
    },
  });
}

function reset() {
  stopListening();
  conversation = null;
  localStorage.removeItem(storageKey);
  $('messages').replaceChildren();
  showStatus(null);
  showError(null);
}

/** Chỉ tạo hội thoại khi khách gửi tin đầu tiên, để hàng chờ không đầy hội thoại trống. */
async function ensureConversation() {
  if (conversation) return;
  const started = await api(`/shops/${encodeURIComponent(shopKey)}/conversations`, { method: 'POST' });
  conversation = { id: started.id, token: started.visitorToken };
  localStorage.setItem(storageKey, JSON.stringify(conversation));
  showStatus(started.status);
  open();
}

/** Khóa nút trong lúc chờ, để bấm hai lần không gửi hai lần. */
async function run(button, action) {
  if (button.disabled) return;
  button.disabled = true;
  showError(null);
  try {
    await action();
  } catch (error) {
    showError(error.message);
  } finally {
    button.disabled = false;
  }
}

$('composer').addEventListener('submit', event => {
  event.preventDefault();
  const content = $('content').value.trim();
  if (!content) return;
  run($('send'), async () => {
    await ensureConversation();
    showMessage(await conversationApi('messages', { method: 'POST', body: JSON.stringify({ content }) }));
    $('content').value = '';
    $('content').focus();
  });
});

$('content').addEventListener('keydown', event => {
  // isComposing: đang gõ dở dấu tiếng Việt thì Enter chỉ để chốt chữ
  if (event.key === 'Enter' && !event.shiftKey && !event.isComposing) {
    event.preventDefault();
    $('composer').requestSubmit();
  }
});

$('handoff').addEventListener('click', () => run($('handoff'), async () => {
  await conversationApi('handoff', { method: 'POST' });
  await reload();
}));

$('close').addEventListener('click', () => {
  if (!confirm('Kết thúc cuộc trò chuyện này?')) return;
  run($('close'), async () => {
    await conversationApi('close', { method: 'POST' });
    showStatus('CLOSED');
  });
});

$('restart').addEventListener('click', reset);

// Điện thoại hay ngắt kết nối khi tắt màn hình, nên mở lại trang thì tải lại cho chắc
document.addEventListener('visibilitychange', () => {
  if (!document.hidden && conversation) reload();
});

try {
  const shop = await api(`/shops/${encodeURIComponent(shopKey)}`);
  $('shop-name').textContent = shop.name;
  document.title = `Chat với ${shop.name}`;
  if (conversation) open();
} catch (error) {
  $('composer').hidden = true;
  showError(error.status === 404 ? 'Link chat không đúng, hãy xin lại link từ shop' : error.message);
}
