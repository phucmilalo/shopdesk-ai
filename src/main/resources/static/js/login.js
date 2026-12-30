import { request } from './http.js';
import { forgetSession, startSession } from './session.js';
import { $, run, showError, takeGoogleResult } from './ui.js';

const GOOGLE_ERRORS = {
  'not-linked': 'Tài khoản Google này chưa nối với shop nào. Hãy đăng nhập bằng mật khẩu, mở tab Nhân viên rồi bấm "Nối Google".',
  failed: 'Chưa đăng nhập được bằng Google. Hãy thử lại hoặc dùng mật khẩu.',
};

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

$('google').addEventListener('click', () => {
  forgetSession();
  location.assign('oauth2/authorization/google');
});

showError(GOOGLE_ERRORS[takeGoogleResult()]);
request('/api/auth/google').then(({ enabled }) => { $('google').hidden = !enabled; })
  .catch(() => {}); // không hỏi được thì vẫn đăng nhập bằng mật khẩu
