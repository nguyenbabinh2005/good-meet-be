import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

const mocks = vi.hoisted(() => ({
  logger: { info: vi.fn(), warn: vi.fn(), debug: vi.fn() },
}));

vi.mock('@livekit/agents', () => ({ log: () => mocks.logger }));
vi.mock('../src/config.js', () => ({ config: { backendUrl: 'http://backend.test' } }));

import { BackendClient } from '../src/backend.js';

const flags = {
  publicCode: 'gm-abcd-efgh',
  captionsEnabled: false,
  notesEnabled: true,
  assistantEnabled: false,
};

function jsonResponse(status: number, body: unknown): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

describe('BackendClient', () => {
  const fetchMock = vi.fn();
  const client = new BackendClient();

  beforeEach(() => {
    fetchMock.mockReset();
    mocks.logger.warn.mockClear();
    vi.stubGlobal('fetch', fetchMock);
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  describe('fetchFlags', () => {
    it('requests the flags of the media room', async () => {
      fetchMock.mockResolvedValue(jsonResponse(200, flags));

      await client.fetchFlags('meeting-1');

      expect(fetchMock).toHaveBeenCalledWith(
        'http://backend.test/internal/media-rooms/meeting-1/agent-flags',
      );
    });

    it('url-encodes the room name', async () => {
      fetchMock.mockResolvedValue(jsonResponse(200, flags));

      await client.fetchFlags('room/with space');

      expect(fetchMock).toHaveBeenCalledWith(
        'http://backend.test/internal/media-rooms/room%2Fwith%20space/agent-flags',
      );
    });

    it('returns the flags from the response body', async () => {
      fetchMock.mockResolvedValue(jsonResponse(200, flags));

      await expect(client.fetchFlags('meeting-1')).resolves.toEqual(flags);
    });

    it('returns null when the room does not belong to a meeting', async () => {
      fetchMock.mockResolvedValue(jsonResponse(404, { message: 'Meeting room not found' }));

      await expect(client.fetchFlags('breakout-1')).resolves.toBeNull();
    });

    it('throws for other error statuses', async () => {
      fetchMock.mockResolvedValue(jsonResponse(500, {}));

      await expect(client.fetchFlags('meeting-1')).rejects.toThrow(
        'Fetching agent flags failed with status 500',
      );
    });

    it('propagates network failures', async () => {
      fetchMock.mockRejectedValue(new Error('connect ECONNREFUSED'));

      await expect(client.fetchFlags('meeting-1')).rejects.toThrow('connect ECONNREFUSED');
    });
  });

  describe('sendSegment', () => {
    it('posts the segment as json to the meeting', async () => {
      fetchMock.mockResolvedValue(new Response(null, { status: 204 }));

      await client.sendSegment('gm-abcd-efgh', 'user_1', 'xin chào', 'vi');

      expect(fetchMock).toHaveBeenCalledTimes(1);
      const [url, init] = fetchMock.mock.calls[0] as [string, RequestInit];
      expect(url).toBe('http://backend.test/internal/meetings/gm-abcd-efgh/transcript-segments');
      expect(init.method).toBe('POST');
      expect(init.headers).toEqual({ 'Content-Type': 'application/json' });
      expect(JSON.parse(init.body as string)).toEqual({
        participantIdentity: 'user_1',
        content: 'xin chào',
        language: 'vi',
      });
    });

    it('sends a null language as null', async () => {
      fetchMock.mockResolvedValue(new Response(null, { status: 204 }));

      await client.sendSegment('gm-abcd-efgh', 'user_1', 'hi', null);

      const [, init] = fetchMock.mock.calls[0] as [string, RequestInit];
      expect(JSON.parse(init.body as string).language).toBeNull();
    });

    it('does not warn when the backend accepts the segment', async () => {
      fetchMock.mockResolvedValue(new Response(null, { status: 204 }));

      await client.sendSegment('gm-abcd-efgh', 'user_1', 'hi', 'vi');

      expect(mocks.logger.warn).not.toHaveBeenCalled();
    });

    it('warns instead of throwing when the backend rejects the segment', async () => {
      fetchMock.mockResolvedValue(new Response(null, { status: 400 }));

      await expect(client.sendSegment('gm-abcd-efgh', 'user_1', 'hi', 'vi')).resolves.toBeUndefined();

      expect(mocks.logger.warn).toHaveBeenCalledWith(
        { status: 400, participantIdentity: 'user_1' },
        'backend rejected transcript segment',
      );
    });

    it('propagates network failures', async () => {
      fetchMock.mockRejectedValue(new Error('network down'));

      await expect(client.sendSegment('gm-abcd-efgh', 'user_1', 'hi', 'vi')).rejects.toThrow(
        'network down',
      );
    });
  });
});
