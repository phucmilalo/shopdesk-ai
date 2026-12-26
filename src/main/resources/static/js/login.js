import { request } from './http.js';
import { startSession } from './session.js';
import { $, run, showError } from './ui.js';

for (const action of ['login', 'register']) {
  $(action).addEventListener('submit', event => {
    event.preventDefault();
    const body = Object.fromEntries(new FormData(event.target));
    run(event.submitter, async () => {
      startSession(await request(`/api/auth/${action}`, { method: 'POST', body }));
      location.replace('./');
    });
  });
}

document.querySelectorAll('[data-show]').forEach(button => button.addEventListener('click', () => {
  $('login').hidden = button.dataset.show !== 'login';
  $('register').hidden = button.dataset.show !== 'register';
  showError(null);
}));
