import { api } from './session.js';
import { $, element, formatTime, run, showError } from './ui.js';

const STATUS_TEXT = { PROCESSING: 'Đang xử lý', READY: 'Sẵn sàng', FAILED: 'Xử lý lỗi' };
const form = $('document-form');

/** id của tài liệu đang sửa, null nghĩa là đang thêm mới. */
let editingId = null;
let refreshTimer;
let processing = false;
let shown = null;

export async function loadDocuments() {
  try {
    const documents = await api('/api/documents');
    processing = documents.some(({ status }) => status === 'PROCESSING');
    render(documents);
  } catch (error) {
    showError(error.message);
  }
  // Tải lỗi vẫn thử tiếp, nếu không thì chữ "Đang xử lý" đứng yên mãi
  clearTimeout(refreshTimer);
  if (processing) refreshTimer = setTimeout(loadDocuments, 2000);
}

/** Vẽ lại làm mất vị trí của người dùng bàn phím, nên chỉ vẽ khi có thay đổi và trả con trỏ về nút cũ. */
function render(documents) {
  const latest = JSON.stringify(documents);
  if (latest === shown) return;
  shown = latest;
  const focusedId = document.activeElement?.id;
  $('document-list').replaceChildren(...documents.map(toRow));
  if (focusedId && document.activeElement.id !== focusedId) $(focusedId)?.focus({ preventScroll: true });
  $('document-note').textContent = documents.length ? '' : 'Chưa có tài liệu nào. Thêm tài liệu đầu tiên, ví dụ chính sách đổi trả.';
}

function toRow({ id, title, status, updatedAt }) {
  const edit = element('button', { text: 'Sửa' });
  edit.id = `edit-${id}`;
  edit.setAttribute('aria-label', `Sửa ${title}`);
  edit.addEventListener('click', () => run(edit, () => startEditing(id)));
  const remove = element('button', { className: 'danger', text: 'Xóa' });
  remove.id = `remove-${id}`;
  remove.setAttribute('aria-label', `Xóa ${title}`);
  remove.addEventListener('click', () => {
    if (!confirm(`Xóa tài liệu "${title}"?`)) return;
    run(remove, async () => {
      await api(`/api/documents/${id}`, { method: 'DELETE' });
      if (id === editingId) stopEditing();
      await loadDocuments();
    });
  });
  const retry = element('button', { text: 'Thử lại' });
  retry.id = `retry-${id}`;
  retry.setAttribute('aria-label', `Thử lại ${title}`);
  retry.hidden = status !== 'FAILED';
  retry.addEventListener('click', () => run(retry, async () => {
    await api(`/api/documents/${id}/retry`, { method: 'POST' });
    await loadDocuments();
  }));
  return element('li', {},
    element('div', {},
      element('strong', { text: title }),
      element('small', { text: `Cập nhật ${formatTime(updatedAt)}` })),
    element('span', { className: `status ${status}`, text: STATUS_TEXT[status] }),
    retry, edit, remove);
}

async function startEditing(id) {
  // Danh sách không kèm nội dung, nên phải tải riêng tài liệu cần sửa
  const { title, content } = await api(`/api/documents/${id}`);
  editingId = id;
  form.elements.title.value = title;
  form.elements.content.value = content;
  $('document-save').textContent = 'Lưu thay đổi';
  $('document-cancel').hidden = false;
  form.elements.title.focus();
}

function stopEditing() {
  editingId = null;
  form.reset();
  $('document-save').textContent = 'Thêm tài liệu';
  $('document-cancel').hidden = true;
}

form.addEventListener('submit', event => {
  event.preventDefault();
  const body = { title: form.elements.title.value, content: form.elements.content.value };
  run($('document-save'), async () => {
    if (editingId) await api(`/api/documents/${editingId}`, { method: 'PUT', body });
    else await api('/api/documents', { method: 'POST', body });
    stopEditing();
    await loadDocuments();
  });
});

$('document-cancel').addEventListener('click', stopEditing);
