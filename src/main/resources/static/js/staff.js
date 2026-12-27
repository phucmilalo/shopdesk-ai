import { api } from './session.js';
import { $, element, run, showError } from './ui.js';

export async function loadStaff() {
  try {
    const staff = await api('/api/staff');
    $('staff-list').replaceChildren(...staff.map(({ fullName, email, role }) => element('li', {},
      element('div', {},
        element('strong', { text: fullName }),
        element('small', { text: email })),
      element('span', { className: 'status', text: role === 'OWNER' ? 'Chủ shop' : 'Nhân viên' }))));
  } catch (error) {
    showError(error.message);
  }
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
