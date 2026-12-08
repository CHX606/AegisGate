import { useEffect } from 'react';
import { App, Form } from 'antd';
import { useQuery } from '@tanstack/react-query';
import { api } from '../../api/client';
import type { ModelAlias } from '../../api/types';
import type { CompletionInput } from './completion';
import { useCompletion } from './useCompletion';

export function usePlayground() {
  const [form] = Form.useForm<CompletionInput>();
  const query = useQuery({ queryKey: ['models'], queryFn: () => api<ModelAlias[]>('/models') });
  const completion = useCompletion();
  const { message } = App.useApp();
  const models = query.data?.filter((row) => row.enabled) || [];
  useEffect(() => {
    if (!form.getFieldValue('model') && query.data?.some((row) => row.enabled)) {
      form.setFieldValue('model', query.data.find((row) => row.enabled)?.alias);
    }
  }, [query.data, form]);
  const copy = async () => {
    try {
      await navigator.clipboard.writeText(completion.text);
      message.success('响应已复制');
    } catch {
      message.error('浏览器无法访问剪贴板，请手动选择文本复制');
    }
  };
  return { form, query, completion, models, copy };
}
