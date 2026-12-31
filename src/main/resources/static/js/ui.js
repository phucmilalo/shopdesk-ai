export const $ = id => document.getElementById(id);

export function showError(message) {
  $('error').textContent = message ?? '';
  $('error').hidden = !message;
}

/** Khóa nút trong lúc chờ, để bấm hai lần không gửi hai lần. Lỗi thì hiện ở #error. */
export async function run(button, action) {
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

/** Kết quả mà máy chủ ghi vào URL sau khi từ Google quay về. Đọc xong thì xóa, để tải lại trang không báo lần nữa. */
export function takeGoogleResult() {
  const result = new URLSearchParams(location.search).get('google');
  if (result) history.replaceState(null, '', location.pathname + location.hash);
  return result;
}

/** Tạo phần tử với chữ thuần. Không dùng innerHTML ở đâu cả, để dữ liệu chứa mã HTML không chạy được. */
export function element(tag, { className = '', text = '' } = {}, ...children) {
  const node = document.createElement(tag);
  node.className = className;
  node.textContent = text;
  node.append(...children);
  return node;
}

export function formatTime(iso) {
  const date = new Date(iso);
  const isToday = date.toDateString() === new Date().toDateString();
  return date.toLocaleString('vi-VN', {
    hour: '2-digit', minute: '2-digit', ...(!isToday && { day: '2-digit', month: '2-digit' }),
  });
}

/** Một tin có thể tới hai lần (từ REST và từ WebSocket), nên bỏ qua tin đã hiện. */
export function showMessage(container, { id, content, sources, createdAt }, isMine) {
  if ($(`m${id}`)) return;
  const time = element('time', { text: formatTime(createdAt) });
  time.dateTime = createdAt;
  const bubble = element('div', { className: isMine ? 'message mine' : 'message', text: content });
  if (sources?.length) bubble.append(element('small', { text: `Nguồn: ${sources.join(', ')}` }));
  bubble.append(time);
  if (isMine) bubble.append(element('span', { className: 'receipt', text: 'Đã gửi' }));
  bubble.id = `m${id}`;
  container.append(bubble);
  container.scrollTop = container.scrollHeight;
}

/**
 * Bên kia đã nhận và đã xem tới tin số mấy. Chỉ tăng, vì tin báo và lần tải lại có thể tới sai thứ tự.
 * CSS chỉ hiện trạng thái khi tin của mình là tin cuối: bên kia đã trả lời thì không cần nữa.
 */
export function trackReceipts(container) {
  let delivered = 0;
  let seen = 0;
  return {
    reset() {
      delivered = seen = 0;
    },
    update(news = {}) {
      delivered = Math.max(delivered, news.delivered ?? 0);
      seen = Math.max(seen, news.seen ?? 0);
      const last = container.lastElementChild;
      const label = last?.querySelector('.receipt');
      if (!label) return;
      const id = Number(last.id.slice(1));
      label.textContent = id <= seen ? 'Đã xem' : id <= delivered ? 'Đã nhận' : 'Đã gửi';
    },
  };
}

/** Enter để gửi, Shift+Enter để xuống dòng. */
export function submitOnEnter(textarea) {
  textarea.addEventListener('keydown', event => {
    // isComposing: đang gõ dở dấu tiếng Việt thì Enter chỉ để chốt chữ
    if (event.key === 'Enter' && !event.shiftKey && !event.isComposing) {
      event.preventDefault();
      textarea.form.requestSubmit();
    }
  });
}
