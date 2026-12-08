import { Button } from 'antd';
import { Trash2 } from 'lucide-react';
import { PageHeader } from '../../layout/PageHeader';
import { QueryError } from '../../layout/QueryError';
import { ResponsePanel } from './ResponsePanel';
import { RequestPanel } from './RequestPanel';
import { usePlayground } from './usePlayground';

export default function PlaygroundPage() {
  const { form, query, completion, models, copy } = usePlayground();
  const clear = (
    <Button icon={<Trash2 size={16} />} disabled={completion.pending} onClick={completion.clear}>
      清空响应
    </Button>
  );
  const request = {
    form,
    models,
    loading: query.isLoading,
    pending: completion.pending,
    onSend: completion.run,
    onStop: completion.stop,
  };
  const response = {
    text: completion.text,
    pending: completion.pending,
    error: completion.error,
    result: completion.result,
    onCopy: copy,
  };
  return (
    <>
      <PageHeader
        title="模型体验"
        description="通过真实网关发起调用，观察流式响应、路由与 Token 用量。"
        actions={clear}
      />
      <QueryError error={query.error} retry={query.refetch} />
      <div className="playground-grid">
        <RequestPanel {...request} />
        <ResponsePanel {...response} />
      </div>
    </>
  );
}
