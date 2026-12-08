export async function exportRequests(query: string) {
  const response = await fetch(`/api/admin/requests/export?${query}`, { credentials: 'same-origin' });
  if (!response.ok) {
    const body = await response.json().catch(() => ({ error: '导出失败' }));
    if (response.status === 401) window.dispatchEvent(new Event('session-expired'));
    throw new Error(body.error || '导出失败');
  }
  const url = URL.createObjectURL(await response.blob());
  const link = document.createElement('a');
  link.href = url;
  link.download = `aegisgate-requests-${new Date().toISOString().slice(0, 10)}.csv`;
  document.body.appendChild(link);
  link.click();
  link.remove();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}
