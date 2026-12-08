import { api, save } from '../../api/client';

export interface DiscoveredModel {
  id: string;
  ownedBy?: string | null;
}
export interface DiscoveredModels {
  models: DiscoveredModel[];
  count: number;
  latencyMs: number;
}
export interface ImportPrices {
  inputPrice: string;
  outputPrice: string;
}
export interface ModelImportResult {
  importedCount: number;
  skippedCount: number;
  imported: string[];
  skipped: string[];
}
export const MAX_IMPORT_MODELS = 200;

export async function discoverChannelModels(channelId: string, signal?: AbortSignal) {
  const result = await api<DiscoveredModels>(`/channels/${encodeURIComponent(channelId)}/models`, { signal });
  if (
    !Array.isArray(result?.models) ||
    result.models.some((model) => !model || typeof model.id !== 'string' || !model.id)
  ) {
    throw new Error('上游模型列表格式异常，请重试或检查渠道配置');
  }
  return result;
}

export function importPayload(modelIds: string[], prices: ImportPrices) {
  const unique = [...new Set(modelIds)];
  if (!unique.length || unique.length > MAX_IMPORT_MODELS) throw new Error('一次请选择 1–200 个模型');
  if (unique.some((id) => !id.trim())) throw new Error('模型名称不能为空');
  validatePrice(prices.inputPrice);
  validatePrice(prices.outputPrice);
  return { modelIds: unique, inputPrice: prices.inputPrice, outputPrice: prices.outputPrice };
}

export function importChannelModels(channelId: string, modelIds: string[], prices: ImportPrices) {
  return save<ModelImportResult>(
    `/channels/${encodeURIComponent(channelId)}/models/import`,
    importPayload(modelIds, prices),
  );
}

function validatePrice(value: string) {
  if (!/^\d+(\.\d{1,6})?$/.test(value) || Number(value) > 100000) {
    throw new Error('输入与输出单价须为 0–100000 USD，最多 6 位小数');
  }
}
