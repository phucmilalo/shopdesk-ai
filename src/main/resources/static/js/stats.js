import { api } from './session.js';
import { $, element, showError } from './ui.js';

export async function loadStats() {
  try {
    const stats = await api('/api/stats');
    const { conversations, resolvedByBot, handedOff, customerMessages, aiRepliesToday, aiRepliesPerDay } = stats;
    // Chưa có hội thoại nào thì chưa có tỷ lệ, hiện 0% sẽ bị hiểu là trợ lý làm hỏng hết
    const percent = count => conversations ? `${Math.round(count * 100 / conversations)}%` : '–';
    $('stats-list').replaceChildren(
      toItem('Hội thoại', conversations),
      toItem('Trợ lý tự xử lý xong', percent(resolvedByBot), `${resolvedByBot} hội thoại`),
      toItem('Chuyển nhân viên', percent(handedOff), `${handedOff} hội thoại`),
      toItem('Tin nhắn của khách', customerMessages),
      toItem('Lượt trợ lý hôm nay', `${aiRepliesToday} / ${aiRepliesPerDay}`));
  } catch (error) {
    showError(error.message);
  }
}

function toItem(label, value, note = '') {
  return element('div', {},
    element('dt', { text: label }),
    element('dd', { text: value }, element('small', { text: note })));
}
