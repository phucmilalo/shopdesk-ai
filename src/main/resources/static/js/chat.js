import { request } from './http.js';
import { listen } from './realtime.js';
import { $, run, showError, showMessage, submitOnEnter, trackReceipts } from './ui.js';

const shopKey = new URLSearchParams(location.search).get('shop') ?? '';
const shopPath = `/api/public/shops/${encodeURIComponent(shopKey)}`;
const storageKey = `chat:${shopKey}`;
const STATUS_TEXT = {
  BOT: 'Trợ lý tự động',
  WAITING: 'Đang chờ nhân viên',
  ASSIGNED: 'Nhân viên đang hỗ trợ bạn',
  CLOSED: 'Cuộc trò chuyện đã kết thúc',
};

/** { id, token } của hội thoại đang mở. Giữ trong localStorage để tải lại trang vẫn chat tiếp được. */
let conversation = JSON.parse(localStorage.getItem(storageKey));
let stopListening = () => {};
let reloadFailed = false;

const conversationApi = (action, options) => request(`/api/public/conversations/${conversation.id}/${action}`, {
  ...options, headers: { 'X-Visitor-Token': conversation.token },
});

const receipts = trackReceipts($('messages'));

function show(message) {
  showMessage($('messages'), message, message.sender === 'CUSTOMER');
  receipts.update();
}

/** Báo cho shop biết khách đã nhận, hoặc đã xem nếu trang đang mở. Lỗi thì bỏ qua: lần tải lại sau sẽ báo lại. */
function acknowledge(messages) {
  const last = messages.findLast(({ sender }) => sender !== 'CUSTOMER');
  if (!last) return;
  conversationApi('receipts', { method: 'POST', body: { messageId: last.id, seen: !document.hidden } }).catch(() => {});
}

function showStatus(status) {
  $('status').textContent = STATUS_TEXT[status] ?? '';
  $('status').className = `status ${status ?? ''}`;
  $('handoff').hidden = status !== 'BOT';
  $('close').hidden = !status || status === 'CLOSED';
  $('composer').hidden = status === 'CLOSED';
  $('restart').hidden = status !== 'CLOSED';
}

async function reload() {
  try {
    const history = await conversationApi('messages');
    showStatus(history.status);
    history.messages.forEach(show);
    receipts.update(history.receipts);
    acknowledge(history.messages);
    if (reloadFailed) showError(null); // chỉ xóa lỗi do chính hàm này báo, không xóa lỗi gửi tin
    reloadFailed = false;
  } catch (error) {
    if (error.status === 404) return reset();
    showError(error.message);
    reloadFailed = true;
  }
}

function open() {
  stopListening = listen(`/topic/conversations/${conversation.id}`, {
    getHeaders: () => ({ 'X-Visitor-Token': conversation.token }),
    onConnected: reload,
    onUpdate: update => {
      if (update.status) showStatus(update.status);
      if (update.message) {
        show(update.message);
        acknowledge([update.message]);
      }
      if (update.receipt?.reader === 'AGENT') {
        receipts.update({ [update.receipt.seen ? 'seen' : 'delivered']: update.receipt.messageId });
      }
    },
  });
}

function reset() {
  stopListening();
  conversation = null;
  localStorage.removeItem(storageKey);
  $('messages').replaceChildren();
  receipts.reset();
  showStatus(null);
  showError(null);
}

/** Chỉ tạo hội thoại khi khách gửi tin đầu tiên, để hàng chờ không đầy hội thoại trống. */
async function ensureConversation() {
  if (conversation) return;
  const started = await request(`${shopPath}/conversations`, { method: 'POST' });
  conversation = { id: started.id, token: started.visitorToken };
  localStorage.setItem(storageKey, JSON.stringify(conversation));
  showStatus(started.status);
  open();
}

$('composer').addEventListener('submit', event => {
  event.preventDefault();
  const content = $('content').value.trim();
  if (!content) return;
  run($('send'), async () => {
    await ensureConversation();
    show(await conversationApi('messages', { method: 'POST', body: { content } }));
    $('content').value = '';
    $('content').focus();
  });
});
submitOnEnter($('content'));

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
  const shop = await request(shopPath);
  $('shop-name').textContent = shop.name;
  document.title = `Chat với ${shop.name}`;
  if (conversation) open();
} catch (error) {
  $('composer').hidden = true;
  showError(error.status === 404 ? 'Link chat không đúng, hãy xin lại link từ shop' : error.message);
}
