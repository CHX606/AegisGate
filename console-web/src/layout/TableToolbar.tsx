import type { ReactNode } from 'react';
import { Input } from 'antd';
import { Search } from 'lucide-react';

interface Props {
  value: string;
  onChange: (value: string) => void;
  placeholder: string;
  children?: ReactNode;
}

export function TableToolbar({ value, onChange, placeholder, children }: Props) {
  return (
    <div className="table-toolbar">
      <Input
        allowClear
        prefix={<Search size={16} />}
        placeholder={placeholder}
        value={value}
        onChange={(event) => onChange(event.target.value)}
      />
      <span className="muted">{children}</span>
    </div>
  );
}
