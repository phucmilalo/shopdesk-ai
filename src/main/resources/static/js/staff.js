import { api, currentUser } from './session.js';
import { $, element, run, showError } from './ui.js';

export async function loadStaff() {
  try {
    const [staff, google] = await Promise.all([api('/api/staff'), api('/api/auth/google')]);
    $('staff-list').replaceChildren(...staff.map(({ id, fullName, email, role, googleLinked }) => element('li', {},
      element('div', {},
        element('strong', { text: fullName }),
        element('small', { text: email }),
        ...(google.enabled && googleLinked ? [element('small', { text: 'Đã nối tài khoản Google' })] : [])),
      element('span', { className: 'status', text: role === 'OWNER' ? 'Chủ shop' : 'Nhân viên' }),
      ...(google.enabled && id === currentUser().userId ? [googleButton(googleLinked)] : []))));
  } catch (error) {
    showError(error.message);
  }
}

function googleButton(linked) {
  const button = element('button', { text: linked ? 'Đổi tài khoản Google' : 'Nối Google' });
  button.addEventListener('click', () => run(button, async () => {
    location.assign((await api('/api/auth/google/link', { method: 'POST' })).url);
  }));
  return button;
}

$('staff-form').addEventListener('submit', event => {
  event.preventDefault();
  const form = event.target;
  run(event.submitter, async () => {
    await api('/api/staff', { method: 'POST', body: Object.fromEntries(new FormData(form)) });
    form.reset();
    await loadStaff();
  });
});
