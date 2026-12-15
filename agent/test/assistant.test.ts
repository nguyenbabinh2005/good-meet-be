import type { Room } from '@livekit/rtc-node';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

const h = vi.hoisted(() => {
  const logger = { info: vi.fn(), warn: vi.fn(), debug: vi.fn() };
  const sessions: FakeSession[] = [];
  const agent = { updateInstructions: vi.fn() };
  const createAgent = vi.fn();

  class FakeSession {
    readonly options: Record<string, unknown>;
    readonly handlers = new Map<string, (event: unknown) => void>();
    readonly start = vi.fn().mockResolvedValue(undefined);
    readonly close = vi.fn().mockResolvedValue(undefined);
    readonly generateReply = vi.fn(() => ({ waitForPlayout: () => Promise.resolve() }));

    constructor(options: Record<string, unknown>) {
      this.options = options;
      sessions.push(this);
    }

    on(event: string, handler: (event: unknown) => void): void {
      this.handlers.set(event, handler);
    }
  }

  class FakeLlm {
    constructor(readonly options: unknown) {}
  }

  class FakeTts {
    constructor(readonly options: unknown) {}
  }

  return { logger, sessions, agent, createAgent, FakeSession, FakeLlm, FakeTts };
});

vi.mock('@livekit/agents', () => ({
  log: () => h.logger,
  voice: {
    Agent: { create: h.createAgent },
    AgentSession: h.FakeSession,
    AgentSessionEventTypes: { Error: 'error' },
  },
}));

vi.mock('@livekit/agents-plugin-google', () => ({
  LLM: h.FakeLlm,
  beta: { TTS: h.FakeTts },
}));

vi.mock('@livekit/rtc-node', () => ({}));

vi.mock('../src/config.js', () => ({
  config: {
    wakeWords: ['trợ lý', 'chợ lý', 'lý ơi', 'assistant'],
    replyLanguage: 'Vietnamese',
    timeZone: 'Asia/Ho_Chi_Minh',
    maxContextChars: 12000,
    questionWindowMs: 1500,
    apiTimeoutMs: 30000,
    llmModel: 'test-llm',
    ttsModel: 'test-tts',
    ttsVoice: 'Kore',
    geminiApiKey: 'test-key',
  },
}));

import { Assistant } from '../src/assistant.js';

type Internals = { extractQuestion(text: string): string | null };

const room = { name: 'room' } as unknown as Room;

function extract(text: string): string | null {
  return (new Assistant(room) as unknown as Internals).extractQuestion(text);
}

async function flush(): Promise<void> {
  for (let i = 0; i < 10; i += 1) {
    await Promise.resolve();
  }
}

function lastSession() {
  const session = h.sessions[h.sessions.length - 1];
  if (!session) {
    throw new Error('no session was created');
  }
  return session;
}

function lastInstructions(): string {
  const calls = h.agent.updateInstructions.mock.calls;
  return String(calls[calls.length - 1]?.[0]);
}

describe('Assistant wake word detection', () => {
  it('returns null when nobody addresses the assistant', () => {
    expect(extract('hôm nay chúng ta họp về tiến độ')).toBeNull();
  });

  it('returns null for empty text', () => {
    expect(extract('')).toBeNull();
    expect(extract('   ')).toBeNull();
  });

  it('removes the wake word and returns the question', () => {
    expect(extract('Trợ lý hôm nay mấy giờ')).toBe('hôm nay mấy giờ');
  });

  it('also removes the polite particle after the wake word', () => {
    expect(extract('Trợ lý ơi hôm nay mấy giờ')).toBe('hôm nay mấy giờ');
  });

  it('returns an empty question when only the wake word was said', () => {
    expect(extract('trợ lý')).toBe('');
    expect(extract('Trợ lý ơi')).toBe('');
  });

  it('ignores case and missing diacritics', () => {
    expect(extract('TRO LY oi giup toi')).toBe('giup toi');
    expect(extract('tro ly giup toi')).toBe('giup toi');
  });

  it('accepts the usual speech to text mistakes', () => {
    expect(extract('Chợ lý cho tôi hỏi')).toBe('cho tôi hỏi');
    expect(extract('Lý ơi thời tiết thế nào')).toBe('thời tiết thế nào');
  });

  it('accepts the english wake word with punctuation', () => {
    expect(extract('Assistant, what time is it')).toBe('what time is it');
  });

  it('finds the wake word in the middle of a sentence and keeps the other words', () => {
    expect(extract('Bạn ơi trợ lý tóm tắt giúp tôi')).toBe('Bạn ơi tóm tắt giúp tôi');
  });

  it('finds the wake word at the end of a sentence', () => {
    expect(extract('cho hỏi với trợ lý')).toBe('cho hỏi với');
  });

  it('strips leading punctuation left behind', () => {
    expect(extract('Trợ lý , hãy tóm tắt')).toBe('hãy tóm tắt');
    expect(extract('Trợ lý: hãy tóm tắt')).toBe('hãy tóm tắt');
  });

  it('does not match a partial wake phrase', () => {
    expect(extract('trợ')).toBeNull();
    expect(extract('trợ giúp tôi với')).toBeNull();
    expect(extract('lý do là gì')).toBeNull();
  });
});

describe('Assistant lifecycle and answering', () => {
  beforeEach(() => {
    vi.useFakeTimers();
    h.sessions.length = 0;
    h.logger.info.mockClear();
    h.logger.warn.mockClear();
    h.agent.updateInstructions.mockReset();
    h.agent.updateInstructions.mockResolvedValue(undefined);
    h.createAgent.mockReset();
    h.createAgent.mockReturnValue(h.agent);
  });

  afterEach(() => {
    vi.useRealTimers();
  });

  async function enabled(): Promise<Assistant> {
    const assistant = new Assistant(room);
    await assistant.enable();
    return assistant;
  }

  it('is inactive until enabled', () => {
    expect(new Assistant(room).active).toBe(false);
  });

  it('becomes active after enable and starts a voice session once', async () => {
    const assistant = await enabled();
    await assistant.enable();

    expect(assistant.active).toBe(true);
    expect(h.sessions).toHaveLength(1);
    expect(lastSession().start).toHaveBeenCalledWith({
      agent: h.agent,
      room,
      inputOptions: { audioEnabled: false, textEnabled: false, closeOnDisconnect: false },
    });
  });

  it('configures the session with the gemini models and without turn detection', async () => {
    await enabled();

    const options = lastSession().options as {
      turnHandling: unknown;
      userAwayTimeout: unknown;
      connOptions: unknown;
      llm: { options: unknown };
      tts: { options: unknown };
    };
    expect(options.turnHandling).toEqual({ turnDetection: null });
    expect(options.userAwayTimeout).toBeNull();
    expect(options.connOptions).toEqual({
      llmConnOptions: { timeoutMs: 30000 },
      ttsConnOptions: { timeoutMs: 30000 },
    });
    expect(options.llm.options).toEqual({ model: 'test-llm', apiKey: 'test-key' });
    expect(options.tts.options).toEqual({
      model: 'test-tts',
      voiceName: 'Kore',
      apiKey: 'test-key',
    });
  });

  it('creates the agent with the reply language in its instructions', async () => {
    await enabled();

    const options = h.createAgent.mock.calls[0]?.[0] as { instructions: string };
    expect(options.instructions).toContain('Vietnamese');
  });

  it('logs session errors', async () => {
    await enabled();
    const error = new Error('tts failed');

    lastSession().handlers.get('error')?.({ error });

    expect(h.logger.warn).toHaveBeenCalledWith({ error }, 'assistant session error');
  });

  it('ignores speech while disabled', async () => {
    const assistant = new Assistant(room);

    assistant.hear('An', 'trợ lý mấy giờ rồi');
    await vi.advanceTimersByTimeAsync(5000);

    expect(h.agent.updateInstructions).not.toHaveBeenCalled();
  });

  it('answers a question after the question window', async () => {
    const assistant = await enabled();

    assistant.hear('An', 'Trợ lý ơi mấy giờ rồi');
    await vi.advanceTimersByTimeAsync(1499);
    expect(lastSession().generateReply).not.toHaveBeenCalled();
    await vi.advanceTimersByTimeAsync(1);
    await flush();

    expect(lastSession().generateReply).toHaveBeenCalledTimes(1);
    expect(lastSession().generateReply).toHaveBeenCalledWith({ userInput: 'An: mấy giờ rồi' });
  });

  it('gives the model the current time and the meeting so far', async () => {
    const assistant = await enabled();
    assistant.hear('An', 'chúng ta chốt hạn ngày mai');
    assistant.hear('Bình', 'ok');

    assistant.hear('Chi', 'Trợ lý ơi ai chốt hạn');
    await vi.advanceTimersByTimeAsync(1500);
    await flush();

    const instructions = lastInstructions();
    expect(instructions).toContain('Vietnamese');
    expect(instructions).toContain('Bây giờ là');
    expect(instructions).toContain(
      'Nội dung cuộc họp đến nay:\nAn: chúng ta chốt hạn ngày mai\nBình: ok\nChi: Trợ lý ơi ai chốt hạn',
    );
  });

  it('does not answer speech that does not address the assistant', async () => {
    const assistant = await enabled();

    assistant.hear('An', 'chúng ta họp về tiến độ');
    await vi.advanceTimersByTimeAsync(5000);
    await flush();

    expect(lastSession().generateReply).not.toHaveBeenCalled();
  });

  it('joins follow-up sentences of the same speaker into one question', async () => {
    const assistant = await enabled();

    assistant.hear('An', 'Trợ lý');
    await vi.advanceTimersByTimeAsync(1000);
    assistant.hear('An', 'cho tôi biết');
    await vi.advanceTimersByTimeAsync(1000);
    assistant.hear('An', 'thời tiết hôm nay');
    await vi.advanceTimersByTimeAsync(1000);
    expect(lastSession().generateReply).not.toHaveBeenCalled();
    await vi.advanceTimersByTimeAsync(500);
    await flush();

    expect(lastSession().generateReply).toHaveBeenCalledTimes(1);
    expect(lastSession().generateReply).toHaveBeenCalledWith({
      userInput: 'An: cho tôi biết thời tiết hôm nay',
    });
  });

  it('asks how to help when only the wake word was said', async () => {
    const assistant = await enabled();

    assistant.hear('An', 'Trợ lý ơi');
    await vi.advanceTimersByTimeAsync(1500);
    await flush();

    expect(lastSession().generateReply).toHaveBeenCalledWith({
      userInput: 'An: Hãy hỏi tôi cần giúp gì.',
    });
  });

  it('answers questions one after another', async () => {
    const assistant = await enabled();

    assistant.hear('An', 'trợ lý một');
    await vi.advanceTimersByTimeAsync(1500);
    await flush();
    assistant.hear('Bình', 'trợ lý hai');
    await vi.advanceTimersByTimeAsync(1500);
    await flush();

    expect(lastSession().generateReply).toHaveBeenCalledTimes(2);
    expect(lastSession().generateReply).toHaveBeenLastCalledWith({ userInput: 'Bình: hai' });
  });

  it('drops a question that arrives while an answer is still playing', async () => {
    const assistant = await enabled();
    lastSession().generateReply.mockReturnValue({ waitForPlayout: () => new Promise(() => undefined) });

    assistant.hear('An', 'trợ lý một');
    await vi.advanceTimersByTimeAsync(1500);
    await flush();
    assistant.hear('Bình', 'trợ lý hai');
    await vi.advanceTimersByTimeAsync(1500);
    await flush();

    expect(lastSession().generateReply).toHaveBeenCalledTimes(1);
    expect(h.logger.info).toHaveBeenCalledWith(
      { speaker: 'Bình', question: 'hai' },
      'assistant is busy, question dropped',
    );
  });

  it('logs a failed answer and keeps answering later questions', async () => {
    const assistant = await enabled();
    const error = new Error('boom');
    h.agent.updateInstructions.mockRejectedValueOnce(error);

    assistant.hear('An', 'trợ lý một');
    await vi.advanceTimersByTimeAsync(1500);
    await flush();
    expect(h.logger.warn).toHaveBeenCalledWith({ error }, 'assistant failed to answer');
    expect(lastSession().generateReply).not.toHaveBeenCalled();

    assistant.hear('Bình', 'trợ lý hai');
    await vi.advanceTimersByTimeAsync(1500);
    await flush();

    expect(lastSession().generateReply).toHaveBeenCalledTimes(1);
  });

  it('closes the session and becomes inactive on disable', async () => {
    const assistant = await enabled();
    const session = lastSession();

    await assistant.disable();

    expect(session.close).toHaveBeenCalledTimes(1);
    expect(assistant.active).toBe(false);
  });

  it('cancels a pending question on disable', async () => {
    const assistant = await enabled();
    const session = lastSession();

    assistant.hear('An', 'trợ lý một');
    await assistant.disable();
    await vi.advanceTimersByTimeAsync(5000);
    await flush();

    expect(session.generateReply).not.toHaveBeenCalled();
  });

  it('forgets the meeting so far on disable', async () => {
    const assistant = await enabled();
    assistant.hear('An', 'nội dung cũ');
    await assistant.disable();

    await assistant.enable();
    assistant.hear('Bình', 'trợ lý ơi hai');
    await vi.advanceTimersByTimeAsync(1500);
    await flush();

    expect(lastInstructions()).not.toContain('nội dung cũ');
    expect(lastInstructions()).toContain('Bình: trợ lý ơi hai');
  });

  it('does nothing when disabled while already disabled', async () => {
    const assistant = new Assistant(room);

    await expect(assistant.disable()).resolves.toBeUndefined();
  });

  it('ignores a failure while closing the session', async () => {
    const assistant = await enabled();
    lastSession().close.mockRejectedValue(new Error('already closed'));

    await expect(assistant.disable()).resolves.toBeUndefined();
    expect(assistant.active).toBe(false);
  });
});
