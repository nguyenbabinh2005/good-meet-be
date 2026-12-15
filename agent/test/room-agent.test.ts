import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

const h = vi.hoisted(() => {
  const logger = { info: vi.fn(), warn: vi.fn(), debug: vi.fn() };
  const config = {
    flagsIntervalMs: 3000,
    sttModel: 'nova-3',
    sttLanguage: 'vi',
    sttEndpointingMs: 500,
  };
  const backend = { fetchFlags: vi.fn(), sendSegment: vi.fn() };
  const assistants: FakeAssistant[] = [];
  const transcribers: FakeTranscriber[] = [];
  const stts: FakeStt[] = [];

  class FakeAssistant {
    active = false;
    readonly enable = vi.fn(async () => {
      this.active = true;
    });
    readonly disable = vi.fn(async () => {
      this.active = false;
    });
    readonly hear = vi.fn();

    constructor(readonly room: unknown) {
      assistants.push(this);
    }
  }

  class FakeTranscriber {
    readonly start = vi.fn();
    readonly stop = vi.fn();

    constructor(
      readonly speechToText: unknown,
      readonly identity: string,
      readonly name: string,
      readonly onFinal: (transcript: unknown) => void,
    ) {
      transcribers.push(this);
    }
  }

  class FakeStt {
    readonly handlers = new Map<string, (event: unknown) => void>();
    readonly close = vi.fn().mockResolvedValue(undefined);

    constructor(readonly options: unknown) {
      stts.push(this);
    }

    on(event: string, handler: (event: unknown) => void): void {
      this.handlers.set(event, handler);
    }
  }

  class FakeBackendClient {
    fetchFlags = backend.fetchFlags;
    sendSegment = backend.sendSegment;
  }

  return { logger, config, backend, assistants, transcribers, stts, FakeAssistant, FakeTranscriber, FakeStt, FakeBackendClient };
});

vi.mock('@livekit/agents', () => ({ log: () => h.logger }));
vi.mock('@livekit/agents-plugin-deepgram', () => ({ STT: h.FakeStt }));
vi.mock('@livekit/rtc-node', () => ({
  RoomEvent: {
    TrackSubscribed: 'trackSubscribed',
    TrackUnsubscribed: 'trackUnsubscribed',
    ParticipantDisconnected: 'participantDisconnected',
  },
  TrackKind: { KIND_AUDIO: 1, KIND_VIDEO: 2 },
  TrackSource: { SOURCE_MICROPHONE: 2, SOURCE_CAMERA: 1 },
}));
vi.mock('../src/config.js', () => ({ config: h.config }));
vi.mock('../src/assistant.js', () => ({ Assistant: h.FakeAssistant }));
vi.mock('../src/backend.js', () => ({ BackendClient: h.FakeBackendClient }));
vi.mock('../src/participant-transcriber.js', () => ({ ParticipantTranscriber: h.FakeTranscriber }));

import { RoomAgent } from '../src/room-agent.js';

const AUDIO = 1;
const VIDEO = 2;
const MICROPHONE = 2;
const CAMERA = 1;

type Flags = {
  publicCode: string;
  captionsEnabled: boolean;
  notesEnabled: boolean;
  assistantEnabled: boolean;
};

function flags(overrides: Partial<Flags> = {}): Flags {
  return {
    publicCode: 'gm-abcd-efgh',
    captionsEnabled: false,
    notesEnabled: true,
    assistantEnabled: false,
    ...overrides,
  };
}

function publication(sid: string | undefined, source = MICROPHONE, track?: unknown) {
  return { sid, source, track };
}

function audioTrack(kind = AUDIO) {
  return { kind };
}

function participant(identity: string, name = '', publications: unknown[] = []) {
  return {
    identity,
    name,
    trackPublications: new Map(publications.map((item, index) => [String(index), item])),
  };
}

function setup(roomName: string | null = 'meeting-1') {
  const listeners = new Map<string, (...args: never[]) => void>();
  const room = {
    on: vi.fn((event: string, listener: (...args: never[]) => void) => {
      listeners.set(event, listener);
    }),
    remoteParticipants: new Map<string, unknown>(),
  };
  const shutdownCallbacks: Array<() => Promise<void>> = [];
  const ctx = {
    job: { room: roomName === null ? undefined : { name: roomName } },
    room,
    connect: vi.fn().mockResolvedValue(undefined),
    shutdown: vi.fn(),
    addShutdownCallback: vi.fn((callback: () => Promise<void>) => {
      shutdownCallbacks.push(callback);
    }),
  };
  const agent = new RoomAgent(ctx as never);
  const emit = (event: string, ...args: unknown[]) =>
    (listeners.get(event) as (...a: unknown[]) => void)(...args);
  return { agent, ctx, room, listeners, emit, shutdownCallbacks };
}

function assistant() {
  const instance = h.assistants[h.assistants.length - 1];
  if (!instance) {
    throw new Error('no assistant');
  }
  return instance;
}

describe('RoomAgent', () => {
  beforeEach(() => {
    vi.useFakeTimers();
    h.assistants.length = 0;
    h.transcribers.length = 0;
    h.stts.length = 0;
    h.backend.fetchFlags.mockReset();
    h.backend.sendSegment.mockReset();
    h.backend.sendSegment.mockResolvedValue(undefined);
    h.logger.info.mockClear();
    h.logger.warn.mockClear();
  });

  afterEach(() => {
    vi.useRealTimers();
  });

  describe('construction', () => {
    it('creates the speech to text client from the configuration', () => {
      setup();

      expect(h.stts).toHaveLength(1);
      expect(h.stts[0]?.options).toEqual({
        model: 'nova-3',
        language: 'vi',
        interimResults: false,
        endpointing: 500,
      });
    });

    it('creates the assistant for the room of the job', () => {
      const { room } = setup();

      expect(assistant().room).toBe(room);
    });

    it('logs speech to text errors', () => {
      setup();

      h.stts[0]?.handlers.get('error')?.({ error: new Error('x'), recoverable: true });

      expect(h.logger.warn).toHaveBeenCalledWith(
        { error: expect.any(Error), recoverable: true },
        'speech to text error',
      );
    });
  });

  describe('run', () => {
    it('asks the backend for the flags of the livekit room', async () => {
      h.backend.fetchFlags.mockResolvedValue(flags());
      const { agent } = setup('meeting-42');

      await agent.run();

      expect(h.backend.fetchFlags).toHaveBeenCalledWith('meeting-42');
    });

    it('uses an empty room name when the job has no room', async () => {
      h.backend.fetchFlags.mockResolvedValue(flags());
      const { agent } = setup(null);

      await agent.run();

      expect(h.backend.fetchFlags).toHaveBeenCalledWith('');
    });

    it('leaves rooms that do not belong to a meeting', async () => {
      h.backend.fetchFlags.mockResolvedValue(null);
      const { agent, ctx, room } = setup();

      await agent.run();

      expect(ctx.shutdown).toHaveBeenCalledWith('not a meeting room');
      expect(ctx.connect).not.toHaveBeenCalled();
      expect(room.on).not.toHaveBeenCalled();
    });

    it('connects and listens to track and participant events', async () => {
      h.backend.fetchFlags.mockResolvedValue(flags());
      const { agent, ctx, listeners } = setup();

      await agent.run();

      expect(ctx.connect).toHaveBeenCalledTimes(1);
      expect([...listeners.keys()].sort()).toEqual([
        'participantDisconnected',
        'trackSubscribed',
        'trackUnsubscribed',
      ]);
    });

    it('registers its cleanup as a shutdown callback', async () => {
      h.backend.fetchFlags.mockResolvedValue(flags());
      const { agent, ctx } = setup();

      await agent.run();

      expect(ctx.addShutdownCallback).toHaveBeenCalledTimes(1);
    });

    it('transcribes microphones that were already published when it joined', async () => {
      h.backend.fetchFlags.mockResolvedValue(flags());
      const { agent, room } = setup();
      const track = audioTrack();
      room.remoteParticipants.set(
        'p1',
        participant('user_1', 'An', [publication('TR_1', MICROPHONE, track)]),
      );

      await agent.run();

      expect(h.transcribers).toHaveLength(1);
      expect(h.transcribers[0]?.identity).toBe('user_1');
      expect(h.transcribers[0]?.start).toHaveBeenCalledWith(track);
    });

    it('skips published tracks that are not subscribed yet', async () => {
      h.backend.fetchFlags.mockResolvedValue(flags());
      const { agent, room } = setup();
      room.remoteParticipants.set('p1', participant('user_1', 'An', [publication('TR_1')]));

      await agent.run();

      expect(h.transcribers).toHaveLength(0);
    });

    it('enables the assistant when the flag is on', async () => {
      h.backend.fetchFlags.mockResolvedValue(flags({ assistantEnabled: true }));
      const { agent } = setup();

      await agent.run();

      expect(assistant().enable).toHaveBeenCalledTimes(1);
    });

    it('keeps the assistant off when the flag is off', async () => {
      h.backend.fetchFlags.mockResolvedValue(flags({ assistantEnabled: false }));
      const { agent } = setup();

      await agent.run();

      expect(assistant().enable).not.toHaveBeenCalled();
      expect(assistant().disable).not.toHaveBeenCalled();
    });
  });

  describe('track handling', () => {
    async function started() {
      h.backend.fetchFlags.mockResolvedValue(flags());
      const context = setup();
      await context.agent.run();
      return context;
    }

    it('starts a transcriber when a microphone of a user is subscribed', async () => {
      const { emit } = await started();
      const track = audioTrack();

      emit('trackSubscribed', track, publication('TR_1'), participant('user_1', 'An'));

      expect(h.transcribers).toHaveLength(1);
      expect(h.transcribers[0]?.identity).toBe('user_1');
      expect(h.transcribers[0]?.name).toBe('An');
      expect(h.transcribers[0]?.start).toHaveBeenCalledWith(track);
    });

    it('starts a transcriber for guests too', async () => {
      const { emit } = await started();

      emit('trackSubscribed', audioTrack(), publication('TR_1'), participant('guest_1', 'Khách'));

      expect(h.transcribers).toHaveLength(1);
    });

    it('uses the identity as name when the participant has no name', async () => {
      const { emit } = await started();

      emit('trackSubscribed', audioTrack(), publication('TR_1'), participant('user_1', ''));

      expect(h.transcribers[0]?.name).toBe('user_1');
    });

    it('shares one speech to text client between all transcribers', async () => {
      const { emit } = await started();

      emit('trackSubscribed', audioTrack(), publication('TR_1'), participant('user_1', 'An'));
      emit('trackSubscribed', audioTrack(), publication('TR_2'), participant('user_2', 'Bình'));

      expect(h.transcribers[0]?.speechToText).toBe(h.stts[0]);
      expect(h.transcribers[1]?.speechToText).toBe(h.stts[0]);
    });

    it('ignores identities that are not users or guests, such as other agents', async () => {
      const { emit } = await started();

      emit('trackSubscribed', audioTrack(), publication('TR_1'), participant('agent-AI', 'AI'));

      expect(h.transcribers).toHaveLength(0);
    });

    it('ignores video tracks', async () => {
      const { emit } = await started();

      emit('trackSubscribed', audioTrack(VIDEO), publication('TR_1'), participant('user_1', 'An'));

      expect(h.transcribers).toHaveLength(0);
    });

    it('ignores audio that is not a microphone, such as screen share audio', async () => {
      const { emit } = await started();

      emit(
        'trackSubscribed',
        audioTrack(),
        publication('TR_1', CAMERA),
        participant('user_1', 'An'),
      );

      expect(h.transcribers).toHaveLength(0);
    });

    it('ignores publications without a sid', async () => {
      const { emit } = await started();

      emit('trackSubscribed', audioTrack(), publication(undefined), participant('user_1', 'An'));

      expect(h.transcribers).toHaveLength(0);
    });

    it('does not start a second transcriber for the same track', async () => {
      const { emit } = await started();
      const user = participant('user_1', 'An');

      emit('trackSubscribed', audioTrack(), publication('TR_1'), user);
      emit('trackSubscribed', audioTrack(), publication('TR_1'), user);

      expect(h.transcribers).toHaveLength(1);
    });

    it('stops the transcriber when its track is unsubscribed', async () => {
      const { emit } = await started();
      emit('trackSubscribed', audioTrack(), publication('TR_1'), participant('user_1', 'An'));

      emit('trackUnsubscribed', audioTrack(), publication('TR_1'));

      expect(h.transcribers[0]?.stop).toHaveBeenCalledTimes(1);
    });

    it('can transcribe the same track again after it was unsubscribed', async () => {
      const { emit } = await started();
      const user = participant('user_1', 'An');
      emit('trackSubscribed', audioTrack(), publication('TR_1'), user);
      emit('trackUnsubscribed', audioTrack(), publication('TR_1'));

      emit('trackSubscribed', audioTrack(), publication('TR_1'), user);

      expect(h.transcribers).toHaveLength(2);
    });

    it('ignores unsubscribing tracks that were never transcribed', async () => {
      const { emit } = await started();

      expect(() => emit('trackUnsubscribed', audioTrack(), publication('TR_9'))).not.toThrow();
      expect(() => emit('trackUnsubscribed', audioTrack(), publication(undefined))).not.toThrow();
    });

    it('stops the transcribers of a participant who disconnects', async () => {
      const { emit } = await started();
      const first = participant('user_1', 'An');
      emit('trackSubscribed', audioTrack(), publication('TR_1'), first);
      emit('trackSubscribed', audioTrack(), publication('TR_2'), participant('user_2', 'Bình'));
      const leaving = participant('user_1', 'An', [publication('TR_1')]);

      emit('participantDisconnected', leaving);

      expect(h.transcribers[0]?.stop).toHaveBeenCalledTimes(1);
      expect(h.transcribers[1]?.stop).not.toHaveBeenCalled();
    });
  });

  describe('final transcripts', () => {
    async function transcribing(overrides: Partial<Flags> = {}) {
      h.backend.fetchFlags.mockResolvedValue(flags(overrides));
      const context = setup();
      await context.agent.run();
      context.emit('trackSubscribed', audioTrack(), publication('TR_1'), participant('user_1', 'An'));
      const transcriber = h.transcribers[0];
      if (!transcriber) {
        throw new Error('no transcriber');
      }
      const say = (text: string, language: string | null = 'vi') =>
        transcriber.onFinal({ identity: 'user_1', name: 'An', text, language });
      return { ...context, say };
    }

    it('sends the transcript to the backend when notes are enabled', async () => {
      const { say } = await transcribing({ notesEnabled: true });

      say('xin chào', 'vi');

      expect(h.backend.sendSegment).toHaveBeenCalledWith('gm-abcd-efgh', 'user_1', 'xin chào', 'vi');
    });

    it('does not send anything when notes are disabled', async () => {
      const { say } = await transcribing({ notesEnabled: false });

      say('xin chào');

      expect(h.backend.sendSegment).not.toHaveBeenCalled();
    });

    it('lets the assistant hear the transcript when the assistant is enabled', async () => {
      const { say } = await transcribing({ assistantEnabled: true });

      say('trợ lý ơi');

      expect(assistant().hear).toHaveBeenCalledWith('An', 'trợ lý ơi');
    });

    it('does not let the assistant hear anything when it is disabled', async () => {
      const { say } = await transcribing({ assistantEnabled: false });

      say('trợ lý ơi');

      expect(assistant().hear).not.toHaveBeenCalled();
    });

    it('feeds the assistant even when notes are disabled', async () => {
      const { say } = await transcribing({ notesEnabled: false, assistantEnabled: true });

      say('trợ lý ơi');

      expect(assistant().hear).toHaveBeenCalledTimes(1);
      expect(h.backend.sendSegment).not.toHaveBeenCalled();
    });

    it('logs a failure to send the segment without throwing', async () => {
      const failure = new Error('backend down');
      h.backend.sendSegment.mockRejectedValue(failure);
      const { say } = await transcribing({ notesEnabled: true });

      say('xin chào');
      await Promise.resolve();
      await Promise.resolve();

      expect(h.logger.warn).toHaveBeenCalledWith(
        { error: failure, identity: 'user_1' },
        'failed to send segment',
      );
    });

    it('uses the flags of the latest poll', async () => {
      const { say } = await transcribing({ notesEnabled: false });
      h.backend.fetchFlags.mockResolvedValue(flags({ notesEnabled: true, publicCode: 'gm-new-code' }));

      await vi.advanceTimersByTimeAsync(3000);
      say('xin chào');

      expect(h.backend.sendSegment).toHaveBeenCalledWith('gm-new-code', 'user_1', 'xin chào', 'vi');
    });
  });

  describe('flag polling', () => {
    async function started(initial: Partial<Flags> = {}) {
      h.backend.fetchFlags.mockResolvedValue(flags(initial));
      const context = setup();
      await context.agent.run();
      h.backend.fetchFlags.mockClear();
      return context;
    }

    it('refreshes the flags every configured interval', async () => {
      await started();

      await vi.advanceTimersByTimeAsync(3000);
      expect(h.backend.fetchFlags).toHaveBeenCalledTimes(1);
      await vi.advanceTimersByTimeAsync(3000);
      expect(h.backend.fetchFlags).toHaveBeenCalledTimes(2);
      expect(h.backend.fetchFlags).toHaveBeenCalledWith('meeting-1');
    });

    it('enables the assistant when the flag turns on', async () => {
      await started({ assistantEnabled: false });
      h.backend.fetchFlags.mockResolvedValue(flags({ assistantEnabled: true }));

      await vi.advanceTimersByTimeAsync(3000);

      expect(assistant().enable).toHaveBeenCalledTimes(1);
    });

    it('does not enable the assistant again while it is already active', async () => {
      await started({ assistantEnabled: true });
      h.backend.fetchFlags.mockResolvedValue(flags({ assistantEnabled: true }));

      await vi.advanceTimersByTimeAsync(9000);

      expect(assistant().enable).toHaveBeenCalledTimes(1);
    });

    it('disables the assistant when the flag turns off', async () => {
      await started({ assistantEnabled: true });
      h.backend.fetchFlags.mockResolvedValue(flags({ assistantEnabled: false }));

      await vi.advanceTimersByTimeAsync(3000);

      expect(assistant().disable).toHaveBeenCalledTimes(1);
    });

    it('leaves the room when the meeting no longer exists', async () => {
      const { ctx } = await started();
      h.backend.fetchFlags.mockResolvedValue(null);

      await vi.advanceTimersByTimeAsync(3000);

      expect(ctx.shutdown).toHaveBeenCalledWith('meeting room not found');
    });

    it('logs a failed refresh and keeps polling', async () => {
      await started();
      const failure = new Error('timeout');
      h.backend.fetchFlags.mockRejectedValueOnce(failure);

      await vi.advanceTimersByTimeAsync(3000);

      expect(h.logger.warn).toHaveBeenCalledWith({ error: failure }, 'failed to refresh agent flags');
      h.backend.fetchFlags.mockResolvedValue(flags({ assistantEnabled: true }));
      await vi.advanceTimersByTimeAsync(3000);
      expect(assistant().enable).toHaveBeenCalledTimes(1);
    });

    it('does not start a new refresh while the previous one is still running', async () => {
      await started();
      h.backend.fetchFlags.mockReturnValue(new Promise(() => undefined));

      await vi.advanceTimersByTimeAsync(12000);

      expect(h.backend.fetchFlags).toHaveBeenCalledTimes(1);
    });
  });

  describe('shutdown', () => {
    async function started(initial: Partial<Flags> = {}) {
      h.backend.fetchFlags.mockResolvedValue(flags(initial));
      const context = setup();
      await context.agent.run();
      const shutdown = context.shutdownCallbacks[0];
      if (!shutdown) {
        throw new Error('no shutdown callback');
      }
      return { ...context, shutdown };
    }

    it('stops every transcriber', async () => {
      const { emit, shutdown } = await started();
      emit('trackSubscribed', audioTrack(), publication('TR_1'), participant('user_1', 'An'));
      emit('trackSubscribed', audioTrack(), publication('TR_2'), participant('user_2', 'Bình'));

      await shutdown();

      expect(h.transcribers[0]?.stop).toHaveBeenCalledTimes(1);
      expect(h.transcribers[1]?.stop).toHaveBeenCalledTimes(1);
    });

    it('disables the assistant and closes the speech to text client', async () => {
      const { shutdown } = await started();

      await shutdown();

      expect(assistant().disable).toHaveBeenCalledTimes(1);
      expect(h.stts[0]?.close).toHaveBeenCalledTimes(1);
    });

    it('stops polling the backend', async () => {
      const { shutdown } = await started();
      h.backend.fetchFlags.mockClear();

      await shutdown();
      await vi.advanceTimersByTimeAsync(9000);

      expect(h.backend.fetchFlags).not.toHaveBeenCalled();
    });

    it('only cleans up once', async () => {
      const { shutdown } = await started();

      await shutdown();
      await shutdown();

      expect(assistant().disable).toHaveBeenCalledTimes(1);
      expect(h.stts[0]?.close).toHaveBeenCalledTimes(1);
    });

    it('ignores a failure while closing the speech to text client', async () => {
      const { shutdown } = await started();
      h.stts[0]?.close.mockRejectedValue(new Error('already closed'));

      await expect(shutdown()).resolves.toBeUndefined();
    });
  });
});
