import { listen } from './realtime.js';
import { accessToken, api, currentUser } from './session.js';
import { $, element, formatTime, run, showError, showMessage, submitOnEnter, trackReceipts } from './ui.js';

const PAGE_SIZE = 50;
const EMPTY_TEXT = {
  WAITING: 'Không có khách nào đang chờ. Bấm "Chép link chat" rồi gửi link cho khách để họ nhắn tới.',
  BOT: 'Trợ lý tự động không đang trả lời khách nào.',
  ASSIGNED: 'Chưa có hội thoại nào đang hỗ trợ. Nhận một khách từ hàng chờ để bắt đầu.',
  CLOSED: 'Chưa có hội thoại nào kết thúc.',
};
const unread = new Set();
let filter = 'WAITING';
let openId = null;
let shownFilter = null;
let loadFailed = false;
/** Lúc từng phiếu xuất hiện trong danh sách đang xem, 0 là có sẵn từ đầu. */
const arrivedAt = new Map();
const receipts = trackReceipts($('messages'));
/** Tin mới nhất của khách trong hội thoại đang mở. */
let lastFromCustomer = 0;

export function startConversations() {
  listen(`/topic/shops/${currentUser().shopId}`, {
    getHeaders: async () => ({ Authorization: `Bearer ${await accessToken()}` }),
    onConnected: refresh,
    onUpdate: ({ conversationId, status, message, receipt }) => {
      if (receipt) {
        if (conversationId === openId && receipt.reader === 'CUSTOMER') {
          receipts.update({ [receipt.seen ? 'seen' : 'delivered']: receipt.messageId });
        }
        return;
      }
      if (message && conversationId === openId) show(message);
      else if (message?.sender === 'CUSTOMER') unread.add(conversationId);
      if (message?.sender === 'CUSTOMER') acknowledge();
      if (status && conversationId === openId) loadThread();
      loadList();
    },
  });
  addEventListener('hashchange', acknowledge); // từ tab khác quay lại thì hội thoại đang mở mới hiện ra
}

/** Báo cho khách biết shop đã nhận, hoặc đã xem nếu hội thoại đang hiện. Lỗi thì bỏ qua: lần tải lại sau sẽ báo lại. */
function acknowledge() {
  const isReading = lastFromCustomer && !document.hidden && $('messages').offsetParent;
  if (isReading) {
    api(`/api/conversations/${openId}/seen`, { method: 'POST', body: { messageId: lastFromCustomer } }).catch(() => {});
  }
  api('/api/conversations/delivered', { method: 'POST' }).catch(() => {});
}

function refresh() {
  acknowledge();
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
    if (filter !== shownFilter) arrivedAt.clear();
    for (const { id } of list.content) {
      if (!arrivedAt.has(id)) arrivedAt.set(id, filter === shownFilter ? Date.now() : 0);
    }
    shownFilter = filter;
    const total = list.page.totalElements;
    $('waiting-count').textContent = waiting.page.totalElements || '';
    $('conversation-list').replaceChildren(...list.content.map(toRow));
    $('conversation-note').textContent = total === 0 ? EMPTY_TEXT[status]
      : total > PAGE_SIZE ? `Đang hiện ${PAGE_SIZE} trên tổng số ${total} hội thoại.` : '';
    if (loadFailed) showError(null); // chỉ xóa lỗi do chính hàm này báo, không xóa lỗi gửi tin
    loadFailed = false;
  } catch (error) {
    showError(error.message);
    loadFailed = true;
  }
}

function toRow({ id, status, assignedTo, updatedAt }) {
  const owner = assignedTo === currentUser().userId ? 'Bạn phụ trách' : 'Đồng nghiệp phụ trách';
  const note = { WAITING: 'Đang chờ nhân viên', BOT: 'Trợ lý đang trả lời', ASSIGNED: owner, CLOSED: 'Đã kết thúc' }[status];
  const needsReading = unread.has(id) && status !== 'BOT'; // trợ lý đang lo thì nhân viên chưa cần đọc
  const button = element('button', { className: `ticket ${status}` },
    element('strong', { text: `#${id}` }),
    element('span', {},
      element('span', needsReading ? { className: 'unread', text: 'Có tin mới' } : { text: note }),
      element('time', { text: formatTime(updatedAt) })));
  button.type = 'button';
  // Một khách mới gây ra vài lần vẽ lại danh sách liền nhau, nên phải chạy tiếp hiệu ứng chứ không chạy lại từ đầu
  const age = Date.now() - arrivedAt.get(id);
  if (age < 400) {
    button.classList.add('arriving');
    button.style.animationDelay = `-${age}ms`;
  }
  button.setAttribute('aria-current', id === openId);
  button.addEventListener('click', () => openThread(id));
  return element('li', {}, button);
}

function openThread(id) {
  openId = id;
  lastFromCustomer = 0;
  $('messages').replaceChildren();
  receipts.reset();
  $('content').value = '';
  $('thread-title').textContent = `Khách #${id}`;
  $('thread').hidden = false;
  showError(null);
  loadThread();
}

async function loadThread() {
  const id = openId;
  try {
    const { status, assignedToMe, receipts: read, messages } = await api(`/api/conversations/${id}/messages`);
    if (id !== openId) return; // đã mở hội thoại khác trong lúc chờ
    unread.delete(id);
    $('claim').hidden = status !== 'WAITING' && status !== 'BOT';
    $('close').hidden = status !== 'ASSIGNED';
    $('composer').hidden = !assignedToMe || status !== 'ASSIGNED';
    $('thread-note').textContent = status === 'CLOSED' ? 'Hội thoại đã kết thúc.'
      : status === 'ASSIGNED' && !assignedToMe ? 'Đồng nghiệp đang phụ trách hội thoại này.' : '';
    messages.forEach(show); // sau khi hiện ô nhập, vì ô nhập làm khung tin thấp đi và che tin cuối
    receipts.update(read);
    acknowledge();
    loadList();
  } catch (error) {
    showError(error.message);
  }
}

function show(message) {
  showMessage($('messages'), message, message.sender !== 'CUSTOMER');
  if (message.sender === 'CUSTOMER') lastFromCustomer = Math.max(lastFromCustomer, message.id);
  receipts.update();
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
  lastFromCustomer = 0;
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
