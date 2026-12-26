/** Gọi API và đổi mọi loại lỗi thành Error có thông báo đọc được. error.status là mã HTTP nếu máy chủ có trả lời. */
export async function request(path, { method = 'GET', body, headers = {} } = {}) {
  const isJson = body !== undefined && !(body instanceof FormData);
  const response = await fetch(path, {
    method,
    headers: { ...(isJson && { 'Content-Type': 'application/json' }), ...headers },
    body: isJson ? JSON.stringify(body) : body,
  }).catch(() => {
    throw new Error('Không có kết nối mạng, hãy thử lại');
  });
  const data = await response.json().catch(() => null);
  if (!response.ok) {
    const details = Object.values(data?.errors ?? {});
    const message = [data?.detail ?? 'Có lỗi xảy ra, hãy thử lại', ...details].join('. ');
    throw Object.assign(new Error(message), { status: response.status });
  }
  return data;
}
