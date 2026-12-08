export interface CompletionUsage {
  prompt_tokens: number;
  completion_tokens: number;
  total_tokens: number;
}
export interface CompletionEvent {
  text: string;
  usage?: CompletionUsage;
  done: boolean;
}

export class SseDecoder {
  private pending = '';

  push(chunk: string): CompletionEvent[] {
    this.pending += chunk;
    const normalized = this.pending.replace(/\r\n/g, '\n');
    const events = normalized.split('\n\n');
    this.pending = events.pop() || '';
    return events.map(decodeEvent).filter((event): event is CompletionEvent => event !== null);
  }

  finish(): CompletionEvent[] {
    if (!this.pending.trim()) return [];
    throw new Error('SSE 响应在事件结束前中断');
  }
}

function decodeEvent(frame: string): CompletionEvent | null {
  const data = frame
    .split('\n')
    .filter((line) => line.startsWith('data:'))
    .map((line) => line.slice(5).replace(/^ /, ''))
    .join('\n');
  if (!data) return null;
  if (data.trim() === '[DONE]') return { text: '', done: true };
  const payload = JSON.parse(data);
  if (payload.error) throw new Error('上游返回了流式错误，请在请求日志中查看状态');
  const text = payload.choices?.[0]?.delta?.content;
  if (text !== undefined && typeof text !== 'string') throw new Error('当前体验页只支持文本响应');
  return { text: text || '', usage: payload.usage || undefined, done: false };
}
