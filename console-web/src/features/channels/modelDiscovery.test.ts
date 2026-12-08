import { afterEach, describe, expect, it, vi } from 'vitest';
import { discoverChannelModels, importChannelModels, importPayload } from './modelDiscovery';

afterEach(() => vi.unstubAllGlobals());

describe('channel model discovery and import', () => {
  it('fetches the saved channel model list without receiving or sending its secret', async () => {
    const result = { models: [{ id: 'provider/model-a', ownedBy: 'provider' }], count: 1, latencyMs: 15 };
    const fetchMock = vi.fn().mockResolvedValue(new Response(JSON.stringify(result)));
    vi.stubGlobal('fetch', fetchMock);
    await expect(discoverChannelModels('42')).resolves.toEqual(result);
    expect(fetchMock.mock.calls[0][0]).toBe('/api/admin/channels/42/models');
    expect(fetchMock.mock.calls[0][1].headers.has('Authorization')).toBe(false);
  });

  it('distinguishes a valid empty list from an upstream failure or malformed response', async () => {
    vi.stubGlobal(
      'fetch',
      vi
        .fn()
        .mockResolvedValueOnce(new Response('{"models":[],"count":0,"latencyMs":1}'))
        .mockResolvedValueOnce(new Response('{"error":"Upstream models unavailable"}', { status: 502 }))
        .mockResolvedValueOnce(new Response('{}')),
    );
    await expect(discoverChannelModels('1')).resolves.toMatchObject({ models: [], count: 0 });
    await expect(discoverChannelModels('1')).rejects.toThrow('Upstream models unavailable');
    await expect(discoverChannelModels('1')).rejects.toThrow('模型列表格式异常');
  });

  it('limits each import to 200 distinct selected models', () => {
    const prices = { inputPrice: '0', outputPrice: '0' };
    expect(() => importPayload([], prices)).toThrow('1–200');
    expect(
      importPayload(
        Array.from({ length: 200 }, (_, i) => `model-${i}`),
        prices,
      ).modelIds,
    ).toHaveLength(200);
    expect(() =>
      importPayload(
        Array.from({ length: 201 }, (_, i) => `model-${i}`),
        prices,
      ),
    ).toThrow('1–200');
    expect(importPayload(['same-model', 'same-model'], prices).modelIds).toEqual(['same-model']);
  });

  it('preserves explicit free pricing and precise custom input/output rates', () => {
    expect(importPayload(['model'], { inputPrice: '0', outputPrice: '0' })).toMatchObject({
      inputPrice: '0',
      outputPrice: '0',
    });
    expect(importPayload(['model'], { inputPrice: '1.234567', outputPrice: '2.5' })).toMatchObject({
      inputPrice: '1.234567',
      outputPrice: '2.5',
    });
    expect(() => importPayload(['model'], { inputPrice: '-1', outputPrice: '0' })).toThrow('单价');
    expect(() => importPayload(['model'], { inputPrice: '1.1234567', outputPrice: '0' })).toThrow('单价');
  });

  it('submits only chosen IDs and prices and preserves skip results for existing aliases', async () => {
    const result = { importedCount: 1, skippedCount: 1, imported: ['new-model'], skipped: ['existing-model'] };
    const fetchMock = vi.fn().mockResolvedValue(new Response(JSON.stringify(result)));
    vi.stubGlobal('fetch', fetchMock);
    await expect(
      importChannelModels('42', ['new-model', 'existing-model'], { inputPrice: '1', outputPrice: '2' }),
    ).resolves.toEqual(result);
    expect(fetchMock.mock.calls[0][0]).toBe('/api/admin/channels/42/models/import');
    expect(JSON.parse(fetchMock.mock.calls[0][1].body)).toEqual({
      modelIds: ['new-model', 'existing-model'],
      inputPrice: '1',
      outputPrice: '2',
    });
  });
});
