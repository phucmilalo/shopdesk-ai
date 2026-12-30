/**
 * Nghe một kênh qua WebSocket, tự kết nối lại khi mất mạng.
 * Chỉ dùng ba lệnh STOMP (CONNECT, SUBSCRIBE, MESSAGE) nên không cần thêm thư viện.
 *
 * getHeaders được gọi lại mỗi lần kết nối, vì access token có thể đã đổi. Hàm này được phép bất đồng bộ.
 * onConnected chạy sau mỗi lần kết nối, để tải lại những gì bị lỡ lúc mất mạng.
 */
export function listen(topic, { getHeaders, onConnected, onUpdate }) {
  let socket;
  let retryTimer;
  let stopped = false;
  let retryDelay = 1000;

  function connect() {
    const scheme = location.protocol === 'https:' ? 'wss' : 'ws';
    socket = new WebSocket(`${scheme}://${location.host}/ws`, 'v12.stomp');
    socket.onopen = () => send('CONNECT', { 'accept-version': '1.2', host: location.host });
    socket.onmessage = event => receive(event.data);
    const openedAt = Date.now();
    socket.onclose = () => {
      if (stopped) return;
      // Chỉ thử lại nhanh khi kết nối trước đã chạy ổn. Bị từ chối ngay thì chờ lâu dần.
      if (Date.now() - openedAt > 10000) retryDelay = 1000;
      retryTimer = setTimeout(connect, retryDelay);
      retryDelay = Math.min(retryDelay * 2, 30000);
    };
  }

  /** Mạng điện thoại có thể rớt mà trình duyệt không biết, nên mở lại tab thì bỏ kết nối cũ, nối lại từ đầu. */
  function reconnect() {
    if (document.hidden) return;
    clearTimeout(retryTimer);
    // Kết nối chết có thể rất lâu mới báo đóng, nên gỡ hết sự kiện thay vì chờ nó
    socket.onopen = socket.onmessage = socket.onclose = null;
    socket.close();
    connect();
  }

  function send(command, headers) {
    const lines = Object.entries(headers).map(([name, value]) => `${name}:${value}`);
    socket.send([command, ...lines, '', '\0'].join('\n'));
  }

  async function receive(frame) {
    if (frame.startsWith('CONNECTED')) {
      const connected = socket;
      const headers = await Promise.resolve(getHeaders()).catch(() => null);
      if (socket !== connected) return; // đã nối lại trong lúc chờ token
      if (!headers) return socket.close(); // không lấy được token thì đóng để thử lại sau
      send('SUBSCRIBE', { id: '0', destination: topic, ...headers });
      onConnected();
      // Máy chủ không báo lúc nào đăng ký kênh xong. Thay đổi đúng lúc đó có thể bị lỡ, nên tải lại thêm một lần.
      setTimeout(() => { if (!stopped) onConnected(); }, 1000);
    } else if (frame.startsWith('MESSAGE')) {
      onUpdate(JSON.parse(frame.slice(frame.indexOf('\n\n') + 2).replace(/\0\n*$/, '')));
    }
  }

  connect();
  document.addEventListener('visibilitychange', reconnect);
  return function stop() {
    stopped = true;
    document.removeEventListener('visibilitychange', reconnect);
    clearTimeout(retryTimer);
    socket.close();
  };
}
