import { Card, Empty } from 'antd';
import { PageHeader } from '../../layout/PageHeader';

export default function StorePage() {
  return (
    <>
      <PageHeader title="商城" description="商品与限量活动。" />
      <Card styles={{ body: { minHeight: 360, display: 'grid', placeItems: 'center' } }}>
        <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="暂无商品" />
      </Card>
    </>
  );
}
