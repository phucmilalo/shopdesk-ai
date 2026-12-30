import { startConversations } from './conversations.js';
import { loadDocuments } from './documents.js';
import { loadOrders } from './orders.js';
import { api, currentUser, logout } from './session.js';
import { loadStaff } from './staff.js';
import { loadStats } from './stats.js';
import { $, run, showError, takeGoogleResult } from './ui.js';

const GOOGLE_ERRORS = {
  taken: 'Tài khoản Google này đã nối với một chủ shop khác. Hãy chọn tài khoản Google khác.',
  failed: 'Chưa nối được tài khoản Google. Hãy bấm nối lại.',
};

/** Hàm chạy mỗi khi mở tab. Hội thoại tự cập nhật qua WebSocket nên không cần tải lại. */
const TABS = {
  conversations: () => {},
  documents: loadDocuments,
  orders: loadOrders,
  staff: loadStaff,
  stats: loadStats,
};

function showTab() {
  const requested = location.hash.slice(1);
  // Nhân viên chỉ có tab hội thoại. API cũng tự chặn, đây chỉ là để khỏi hiện màn hình lỗi.
  const active = currentUser().isOwner && Object.hasOwn(TABS, requested) ? requested : 'conversations';
  for (const name of Object.keys(TABS)) $(name).hidden = name !== active;
  $('tabs').querySelectorAll('a').forEach(link => {
    if (link.hash === `#${active}`) link.setAttribute('aria-current', 'page');
    else link.removeAttribute('aria-current');
  });
  showError(null);
  TABS[active]();
}

try {
  const shop = await api('/api/shop');
  $('shop-name').textContent = shop.name;
  $('copy-link').addEventListener('click', () => run($('copy-link'), async () => {
    await navigator.clipboard.writeText(new URL(`chat.html?shop=${shop.publicKey}`, location.href).href);
    $('copy-link').textContent = 'Đã chép';
    setTimeout(() => { $('copy-link').textContent = 'Chép link chat'; }, 2000);
  }));
  $('bot-enabled').checked = shop.botEnabled;
  $('bot-enabled').addEventListener('change', ({ target }) => run(target, async () => {
    try {
      await api('/api/shop/bot', { method: 'PUT', body: { enabled: target.checked } });
    } catch (error) {
      target.checked = !target.checked; // chưa lưu được thì công tắc phải trở về như cũ
      throw error;
    }
  }));
  $('logout').addEventListener('click', () => run($('logout'), logout));
  $('tabs').hidden = !currentUser().isOwner;
  addEventListener('hashchange', showTab);
  showTab();
  showError(GOOGLE_ERRORS[takeGoogleResult()]);
  startConversations();
} catch (error) {
  showError(error.message);
}
