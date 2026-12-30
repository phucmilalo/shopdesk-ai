// Không phải module để chạy ngay trong <head>, trước khi trang được vẽ. Nhờ vậy chế độ tối không bị nháy trắng.
{
  const root = document.documentElement;
  // Chưa chọn lần nào thì theo cài đặt của máy
  root.dataset.theme = localStorage.getItem('theme')
    ?? (matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light');

  addEventListener('DOMContentLoaded', () => {
    const toggle = document.getElementById('theme');
    if (!toggle) return; // trang chat của khách không có nút này
    const show = () => toggle.setAttribute('aria-checked', root.dataset.theme === 'dark');
    show();
    toggle.addEventListener('click', () => {
      root.dataset.theme = root.dataset.theme === 'dark' ? 'light' : 'dark';
      localStorage.setItem('theme', root.dataset.theme);
      show();
    });
  });
}
