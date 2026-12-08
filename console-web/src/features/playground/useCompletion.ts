import { useEffect, useRef, useState } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import { complete, type CompletionInput, type CompletionResult } from './completion';

export function useCompletion() {
  const controller = useRef<AbortController>();
  const [text, setText] = useState('');
  const [pending, setPending] = useState(false);
  const [error, setError] = useState('');
  const [result, setResult] = useState<CompletionResult>();
  const client = useQueryClient();
  useEffect(() => () => controller.current?.abort(), []);
  const run = async (input: CompletionInput) => {
    controller.current = new AbortController();
    setText('');
    setError('');
    setResult(undefined);
    setPending(true);
    try {
      setResult(await complete(input, (chunk) => setText((value) => value + chunk), controller.current.signal));
    } catch (failure) {
      setError(
        (failure as Error).name === 'AbortError' ? '已停止生成；已产生的用量仍可能计费。' : (failure as Error).message,
      );
    } finally {
      setPending(false);
      client.invalidateQueries({ queryKey: ['overview'] });
      client.invalidateQueries({ queryKey: ['recent-requests'] });
    }
  };
  return {
    text,
    pending,
    error,
    result,
    run,
    stop: () => controller.current?.abort(),
    clear: () => {
      setText('');
      setError('');
      setResult(undefined);
    },
  };
}
