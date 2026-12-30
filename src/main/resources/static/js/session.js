import { request } from './http.js';

/**
 * Access token sống 15 phút, giữ trong sessionStorage của từng tab. Hết hạn thì xin token mới bằng cookie refresh
 * mà JavaScript không đọc được.
 * Không xin token mới mỗi lần tải trang: refresh token chỉ dùng được một lần, nên tải lại trang
 * trước khi nhận được cookie mới sẽ bị đăng xuất.
 */
let session = JSON.parse(sessionStorage.getItem('session'));
let refreshing = null;

function goToLogin() {
  forgetSession();
  location.replace('login.html');
}

/** Bỏ access token của tab này, để trang chính lấy token mới theo cookie mà lần đăng nhập Google đặt. */
export const forgetSession = () => sessionStorage.removeItem('session');

export function startSession({ accessToken }) {
  const claims = JSON.parse(atob(accessToken.split('.')[1].replace(/-/g, '+').replace(/_/g, '/')));
  session = {
    token: accessToken,
    // Tính theo khoảng thời gian sống chứ không theo giờ máy chủ, vì đồng hồ máy người dùng có thể sai
    expiresAt: Date.now() + (claims.exp - claims.iat) * 1000,
    userId: Number(claims.sub),
    shopId: claims.shop_id,
    isOwner: claims.role === 'OWNER',
  };
  sessionStorage.setItem('session', JSON.stringify(session));
}

async function refresh() {
  const previousUser = session?.userId;
  try {
    // Refresh token chỉ dùng được một lần. Khóa này bắt các tab của cùng trình duyệt lần lượt làm mới,
    // nếu không thì hai tab gửi cùng một token và một tab bị đăng xuất.
    await navigator.locks.request('refresh-token', async () => {
      startSession(await request('/api/auth/refresh', { method: 'POST' }));
    });
    // Tab khác đã đăng nhập tài khoản khác: tải lại để không trộn dữ liệu của hai người
    if (previousUser && previousUser !== session.userId) location.reload();
  } catch (error) {
    if (error.status === 401) goToLogin();
    throw error;
  }
}

/** Token còn dùng được, tự làm mới khi sắp hết hạn. */
export async function accessToken() {
  if (!session || Date.now() > session.expiresAt - 30_000) {
    refreshing ??= refresh().finally(() => { refreshing = null; });
    await refreshing;
  }
  return session.token;
}

export const currentUser = () => session;

export async function api(path, options = {}) {
  const headers = { Authorization: `Bearer ${await accessToken()}` };
  try {
    return await request(path, { ...options, headers });
  } catch (error) {
    if (error.status === 401) goToLogin();
    throw error;
  }
}

export async function logout() {
  await request('/api/auth/logout', { method: 'POST' });
  goToLogin();
}
