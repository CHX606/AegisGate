export const count = (value: number | string = 0) => Number(value).toLocaleString('zh-CN');
export const money = (value: number | string = 0) => `$${Number(value).toFixed(6)}`;
export const compact = (value: number = 0) => new Intl.NumberFormat('zh-CN', { notation: 'compact' }).format(value);
export const duration = (value: number = 0) =>
  value < 1000 ? `${Math.round(value)} ms` : `${(value / 1000).toFixed(2)} s`;
export const dateTime = (value: string) =>
  new Date(value.endsWith('Z') ? value : `${value}Z`).toLocaleString('zh-CN', { hour12: false });
