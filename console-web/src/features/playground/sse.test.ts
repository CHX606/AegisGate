import { describe, expect, it } from 'vitest';
import { SseDecoder } from './sse';

describe('SSE stream boundaries', () => {
  it('preserves partial frames and combines usage with a completion marker', () => {
    const decoder = new SseDecoder();
    expect(decoder.push('data: {"choices":[{"delta":{"content":"你')).toEqual([]);
    expect(
      decoder.push(
        '好"}}]}\n\ndata: {"choices":[],"usage":{"prompt_tokens":3,"completion_tokens":2,"total_tokens":5}}\n\n',
      ),
    ).toEqual([
      { text: '你好', done: false },
      { text: '', usage: { prompt_tokens: 3, completion_tokens: 2, total_tokens: 5 }, done: false },
    ]);
    expect(decoder.push('data: [DONE]\n\n')).toEqual([{ text: '', done: true }]);
    expect(decoder.finish()).toEqual([]);
  });

  it('supports CRLF split between transport chunks and ignores comments', () => {
    const decoder = new SseDecoder();
    expect(decoder.push(': keepalive\r\n\r')).toEqual([]);
    expect(decoder.push('\ndata: {"choices":[{"delta":{"content":"ok"}}]}\r\n\r\n')).toEqual([
      { text: 'ok', done: false },
    ]);
  });

  it('rejects a truncated event instead of presenting it as a completed response', () => {
    const decoder = new SseDecoder();
    decoder.push('data: {"choices":');
    expect(() => decoder.finish()).toThrow('中断');
  });

  it('surfaces malformed or error events', () => {
    expect(() => new SseDecoder().push('data: malformed\n\n')).toThrow();
    expect(() => new SseDecoder().push('data: {"error":{"message":"private upstream error"}}\n\n')).toThrow('流式错误');
  });
});
