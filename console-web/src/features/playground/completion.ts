import { SseDecoder, type CompletionEvent, type CompletionUsage } from './sse';

export interface CompletionInput {
  apiKey: string;
  model: string;
  prompt: string;
  maxTokens: number;
  stream: boolean;
}
export interface CompletionResult {
  requestId: string;
  upstream: string;
  fallback: boolean;
  elapsedMs: number;
  ttftMs: number;
  usage?: CompletionUsage;
}

export async function complete(
  input: CompletionInput,
  onText: (text: string) => void,
  signal: AbortSignal,
): Promise<CompletionResult> {
  const started = performance.now();
  const response = await fetch('/v1/chat/completions', {
    method: 'POST',
    signal,
    credentials: 'omit',
    headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${input.apiKey}` },
    body: JSON.stringify({
      model: input.model,
      messages: [{ role: 'user', content: input.prompt }],
      max_tokens: input.maxTokens,
      stream: input.stream,
      ...(input.stream ? { stream_options: { include_usage: true } } : {}),
    }),
  });
  if (!response.ok) {
    const body = await response.json().catch(() => null);
    const reason = typeof body?.error === 'string' ? body.error : body?.error?.message;
    throw new Error(reason || `调用失败 (HTTP ${response.status})`);
  }
  const usage = input.stream ? await consumeStream(response, onText) : await consumeJson(response, onText);
  return {
    requestId: response.headers.get('X-Request-ID') || '',
    upstream: response.headers.get('X-Upstream-Node') || '',
    fallback: response.headers.get('X-Fallback-Triggered') === 'true',
    elapsedMs: performance.now() - started,
    ttftMs: Number(response.headers.get('X-TTFT-Ms') || 0),
    usage,
  };
}

async function consumeStream(response: Response, onText: (text: string) => void) {
  if (!response.body) throw new Error('浏览器未提供可读取的响应流');
  const reader = response.body.getReader();
  const text = new TextDecoder();
  const parser = new SseDecoder();
  let usage: CompletionUsage | undefined;
  let done = false;
  const consume = (events: CompletionEvent[]) => {
    for (const event of events) {
      if (event.text) onText(event.text);
      if (event.usage) usage = event.usage;
      if (event.done) done = true;
    }
  };
  try {
    while (!done) {
      const part = await reader.read();
      if (part.done) {
        consume(parser.push(text.decode()));
        consume(parser.finish());
        break;
      }
      consume(parser.push(text.decode(part.value, { stream: true })));
    }
    if (!done) throw new Error('响应流提前结束，未收到完成标记');
    await reader.cancel();
    return usage;
  } finally {
    reader.releaseLock();
  }
}

async function consumeJson(response: Response, onText: (text: string) => void) {
  const payload = await response.json();
  const text = payload.choices?.[0]?.message?.content;
  if (typeof text !== 'string') throw new Error('响应中未包含文本内容');
  onText(text);
  return payload.usage as CompletionUsage | undefined;
}
