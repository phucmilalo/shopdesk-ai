import { startConversations } from './conversations.js';
import { api, logout } from './session.js';
import { $, run, showError } from './ui.js';

try {
  const shop = await api('/api/shop');
  $('shop-name').textContent = shop.name;
  $('copy-link').addEventListener('click', () => run($('copy-link'), async () => {
    await navigator.clipboard.writeText(new URL(`chat.html?shop=${shop.publicKey}`, location.href).href);
    $('copy-link').textContent = 'Đã chép';
    setTimeout(() => { $('copy-link').textContent = 'Chép link chat'; }, 2000);
  }));
  $('logout').addEventListener('click', () => run($('logout'), logout));
  startConversations();
} catch (error) {
  showError(error.message);
}
