import { mkdtempSync, readdirSync, readFileSync, rmSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

const h = vi.hoisted(() => {
  const logger = { info: vi.fn(), warn: vi.fn(), debug: vi.fn() };
  const audioStreams: FakeAudioStream[] = [];
  const config = { debugAudioDir: '' };

  class FakeAudioStream {
    readonly track: { frames: unknown[] };
    readonly options: unknown;
    readonly cancel = vi.fn().mockResolvedValue(undefined);

    constructor(track: { frames: unknown[] }, options: unknown) {
      this.track = track;
      this.options = options;
      audioStreams.push(this);
    }

    async *[Symbol.asyncIterator](): AsyncGenerator<unknown> {
      for (const frame of this.track.frames) {
        yield frame;
      }
    }
  }

  return { logger, audioStreams, config, FakeAudioStream };
});

vi.mock('@livekit/agents', () => ({
  log: () => h.logger,
  stt: {
    SpeechEventType: {
      START_OF_SPEECH: 'start',
      END_OF_SPEECH: 'end',
      INTERIM_TRANSCRIPT: 'interim',
      FINAL_TRANSCRIPT: 'final',
    },
  },
}));
vi.mock('@livekit/rtc-node', () => ({ AudioStream: h.FakeAudioStream }));
vi.mock('../src/config.js', () => ({ config: h.config }));

import { ParticipantTranscriber } from '../src/participant-transcriber.js';
import type { FinalTranscript } from '../src/participant-transcriber.js';

type SttEvent = { type: string; alternatives?: Array<{ text: string; language?: string }> };

function fakeStream(events: SttEvent[], failure?: Error) {
  return {
    pushFrame: vi.fn(),
    close: vi.fn(),
    async *[Symbol.asyncIterator](): AsyncGenerator<SttEvent> {
      for (const event of events) {
        yield event;
      }
      if (failure) {
        throw failure;
      }
    },
  };
}

function fakeTrack(frames: unknown[] = []) {
  return { frames } as never;
}

async function settle(): Promise<void> {
  await new Promise((resolve) => setTimeout(resolve, 10));
}

function final(text: string, language?: string): SttEvent {
  return { type: 'final', alternatives: [{ text, language }] };
}

describe('ParticipantTranscriber', () => {
  const received: FinalTranscript[] = [];
  const onFinal = (transcript: FinalTranscript) => received.push(transcript);

  function transcriber(stream: ReturnType<typeof fakeStream>) {
    const speechToText = { stream: vi.fn(() => stream) };
    return {
      speechToText,
      instance: new ParticipantTranscriber(speechToText as never, 'user_abc', 'An', onFinal),
    };
  }

  beforeEach(() => {
    received.length = 0;
    h.audioStreams.length = 0;
    h.config.debugAudioDir = '';
    h.logger.info.mockClear();
    h.logger.warn.mockClear();
    h.logger.debug.mockClear();
  });

  it('opens one speech stream and reads the track as 16kHz mono audio', () => {
    const { speechToText, instance } = transcriber(fakeStream([]));
    const track = fakeTrack();

    instance.start(track);

    expect(speechToText.stream).toHaveBeenCalledTimes(1);
    expect(h.audioStreams).toHaveLength(1);
    expect(h.audioStreams[0]?.track).toBe(track);
    expect(h.audioStreams[0]?.options).toEqual({ sampleRate: 16000, numChannels: 1 });
    instance.stop();
  });

  it('forwards every audio frame to the speech stream', async () => {
    const stream = fakeStream([]);
    const frames = [{ data: Int16Array.from([1, 2]) }, { data: Int16Array.from([3, 4]) }];
    const { instance } = transcriber(stream);

    instance.start(fakeTrack(frames));
    await settle();

    expect(stream.pushFrame).toHaveBeenCalledTimes(2);
    expect(stream.pushFrame).toHaveBeenNthCalledWith(1, frames[0]);
    expect(stream.pushFrame).toHaveBeenNthCalledWith(2, frames[1]);
    instance.stop();
  });

  it('reports final transcripts with speaker identity, name, trimmed text and language', async () => {
    const { instance } = transcriber(fakeStream([final('  xin chào  ', 'vi')]));

    instance.start(fakeTrack());
    await settle();

    expect(received).toEqual([
      { identity: 'user_abc', name: 'An', text: 'xin chào', language: 'vi' },
    ]);
    instance.stop();
  });

  it('reports a missing language as null', async () => {
    const { instance } = transcriber(fakeStream([final('hello')]));

    instance.start(fakeTrack());
    await settle();

    expect(received[0]?.language).toBeNull();
    instance.stop();
  });

  it('reports transcripts in the order they arrive', async () => {
    const { instance } = transcriber(fakeStream([final('một', 'vi'), final('hai', 'vi')]));

    instance.start(fakeTrack());
    await settle();

    expect(received.map((transcript) => transcript.text)).toEqual(['một', 'hai']);
    instance.stop();
  });

  it('ignores speech boundaries and interim results', async () => {
    const events: SttEvent[] = [
      { type: 'start' },
      { type: 'interim', alternatives: [{ text: 'đang nói' }] },
      { type: 'end' },
    ];
    const { instance } = transcriber(fakeStream(events));

    instance.start(fakeTrack());
    await settle();

    expect(received).toEqual([]);
    instance.stop();
  });

  it('ignores final results without text', async () => {
    const events: SttEvent[] = [
      final('   ', 'vi'),
      { type: 'final', alternatives: [] },
      { type: 'final' },
    ];
    const { instance } = transcriber(fakeStream(events));

    instance.start(fakeTrack());
    await settle();

    expect(received).toEqual([]);
    instance.stop();
  });

  it('warns when the speech stream ends without being stopped', async () => {
    const { instance } = transcriber(fakeStream([]));

    instance.start(fakeTrack());
    await settle();

    expect(h.logger.warn).toHaveBeenCalledWith(
      { identity: 'user_abc' },
      'speech stream ended unexpectedly',
    );
    instance.stop();
  });

  it('warns when the speech stream fails', async () => {
    const failure = new Error('deepgram down');
    const { instance } = transcriber(fakeStream([], failure));

    instance.start(fakeTrack());
    await settle();

    expect(h.logger.warn).toHaveBeenCalledWith(
      { error: failure, identity: 'user_abc' },
      'speech stream stopped',
    );
    instance.stop();
  });

  it('closes the speech stream and cancels the audio on stop', () => {
    const stream = fakeStream([]);
    const { instance } = transcriber(stream);
    instance.start(fakeTrack());

    instance.stop();

    expect(stream.close).toHaveBeenCalledTimes(1);
    expect(h.audioStreams[0]?.cancel).toHaveBeenCalledTimes(1);
  });

  it('can be stopped twice and before it was started', () => {
    const { instance } = transcriber(fakeStream([]));

    expect(() => instance.stop()).not.toThrow();
    instance.start(fakeTrack());
    instance.stop();
    expect(() => instance.stop()).not.toThrow();
  });

  describe('debug audio recording', () => {
    let directory: string;

    beforeEach(() => {
      directory = mkdtempSync(join(tmpdir(), 'transcriber-'));
    });

    afterEach(() => {
      rmSync(directory, { recursive: true, force: true });
    });

    it('records nothing when no debug directory is configured', async () => {
      const { instance } = transcriber(fakeStream([]));

      instance.start(fakeTrack([{ data: Int16Array.from([1, 2]) }]));
      await settle();
      instance.stop();

      expect(readdirSync(directory)).toEqual([]);
    });

    it('records the received audio into a wav file named after the speaker', async () => {
      h.config.debugAudioDir = directory;
      const instance = new ParticipantTranscriber(
        { stream: () => fakeStream([]) } as never,
        'user_a/b c',
        'An',
        onFinal,
      );

      instance.start(fakeTrack([{ data: Int16Array.from([1, 2, 3]) }, { data: Int16Array.from([4]) }]));
      await settle();
      instance.stop();

      const files = readdirSync(directory);
      expect(files).toHaveLength(1);
      expect(files[0]).toMatch(/^\d{4}-\d{2}-\d{2}T[\d-]+Z_user_a_b_c\.wav$/);
      const wav = readFileSync(join(directory, files[0] as string));
      expect(wav.toString('ascii', 0, 4)).toBe('RIFF');
      expect(wav.readUInt32LE(24)).toBe(16000);
      expect(wav.readUInt32LE(40)).toBe(8);
      expect([44, 46, 48, 50].map((offset) => wav.readInt16LE(offset))).toEqual([1, 2, 3, 4]);
    });
  });
});
