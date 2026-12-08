import { Alert, Modal, Typography } from 'antd';

export function SecretDialog({ apiKey, onClose }: { apiKey: string; onClose: () => void }) {
  return (
    <Modal
      title="保存你的 API Key"
      open={!!apiKey}
      onCancel={onClose}
      onOk={onClose}
      okText="已妥善保存"
      cancelButtonProps={{ style: { display: 'none' } }}
      destroyOnHidden
    >
      <Alert
        type="warning"
        showIcon
        message="此密钥仅显示一次"
        description="关闭后无法重新读取。需要时可以再次轮换生成新密钥。"
        className="mb-24"
      />
      <Typography.Paragraph className="secret-value" copyable={{ text: apiKey }}>
        {apiKey}
      </Typography.Paragraph>
      <p className="form-hint">将其用于客户端 Authorization: Bearer 请求头。不要放入前端代码或公共仓库。</p>
    </Modal>
  );
}
