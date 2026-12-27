import { api } from './session.js';
import { $, element, formatTime, run, showError } from './ui.js';

const STATUS_TEXT = Object.fromEntries([...$('order-status').options].map(option => [option.value, option.text]));
const MAX_ERRORS_SHOWN = 20;
let page = 0;

export async function loadOrders() {
  const status = $('order-status').value;
  try {
    const result = await api(`/api/orders?page=${page}${status && `&status=${status}`}`);
    const { totalElements, totalPages } = result.page;
    $('order-rows').replaceChildren(...result.content.map(order => element('tr', {},
      element('td', { text: order.code }),
      element('td', { text: order.customerPhone }),
      element('td', {}, element('span', { className: `status ${order.status}`, text: STATUS_TEXT[order.status] })),
      element('td', { text: formatTime(order.updatedAt) }))));
    $('order-page').textContent = totalElements
      ? `Trang ${page + 1}/${totalPages}, tổng ${totalElements} đơn` : 'Không có đơn hàng nào.';
    $('order-prev').disabled = page === 0;
    $('order-next').disabled = page + 1 >= totalPages;
  } catch (error) {
    showError(error.message);
  }
}

function goTo(newPage) {
  page = newPage;
  return loadOrders();
}

$('import-form').addEventListener('submit', event => {
  event.preventDefault();
  const form = event.target;
  $('import-result').replaceChildren();
  run(event.submitter, async () => {
    const { imported, errors } = await api('/api/orders/import', { method: 'POST', body: new FormData(form) });
    const hidden = errors.length - MAX_ERRORS_SHOWN;
    $('import-result').replaceChildren(
      element('p', { text: `Đã nhập ${imported} đơn, ${errors.length} dòng lỗi.` }),
      element('ul', {}, ...errors.slice(0, MAX_ERRORS_SHOWN)
        .map(({ line, message }) => element('li', { text: `Dòng ${line}: ${message}` }))),
      ...(hidden > 0 ? [element('p', { text: `Còn ${hidden} dòng lỗi khác.` })] : []));
    form.reset();
    await goTo(0);
  });
});

$('order-status').addEventListener('change', () => goTo(0));
$('order-prev').addEventListener('click', () => goTo(page - 1));
$('order-next').addEventListener('click', () => goTo(page + 1));
