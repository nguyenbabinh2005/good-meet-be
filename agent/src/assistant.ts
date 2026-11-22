import { type Room } from '@livekit/rtc-node';
import { log, voice } from '@livekit/agents';
import * as google from '@livekit/agents-plugin-google';
import { config } from './config.js';
import { MeetingContext } from './meeting-context.js';

type PendingQuestion = {
  speaker: string;
  parts: string[];
  timer: NodeJS.Timeout;
};

function fold(word: string): string {
  return word
    .toLowerCase()
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .replace(/đ/g, 'd')
    .replace(/y/g, 'i');
}

const BASE_INSTRUCTIONS = `Bạn là trợ lý AI đang tham gia một cuộc họp trực tuyến và trò chuyện với những người trong cuộc họp.
Hãy trả lời tự nhiên và hữu ích như một cuộc trò chuyện bình thường, dùng toàn bộ kiến thức của bạn.
Bên dưới có nội dung cuộc họp đến nay để bạn tham khảo khi câu hỏi liên quan, bạn không bắt buộc phải bám vào nó.
Câu trả lời sẽ được đọc thành tiếng nên hãy nói gọn, thường một đến hai câu, bằng ngôn ngữ ${config.replyLanguage}, không dùng ký hiệu định dạng, danh sách, in đậm hay emoji.`;

function currentTime(): string {
  return new Intl.DateTimeFormat('vi-VN', {
    dateStyle: 'full',
    timeStyle: 'short',
    timeZone: config.timeZone,
  }).format(new Date());
}

export class Assistant {
  private readonly logger = log();
  private readonly room: Room;
  private readonly context = new MeetingContext(config.maxContextChars);
  private session?: voice.AgentSession;
  private agent?: voice.Agent;
  private pending?: PendingQuestion;
  private busy = false;
  private readonly wakePhrases = config.wakeWords.map((phrase) =>
    phrase
      .split(/\s+/)
      .filter((word) => word.length > 0)
      .map(fold),
  );

  constructor(room: Room) {
    this.room = room;
  }

  get active(): boolean {
    return this.session !== undefined;
  }

  async enable(): Promise<void> {
    if (this.session) {
      return;
    }
    this.context.clear();
    const agent = voice.Agent.create({ instructions: BASE_INSTRUCTIONS });
    const session = new voice.AgentSession({
      turnHandling: { turnDetection: null },
      userAwayTimeout: null,
      connOptions: {
        llmConnOptions: { timeoutMs: config.apiTimeoutMs },
        ttsConnOptions: { timeoutMs: config.apiTimeoutMs },
      },
      llm: new google.LLM({ model: config.llmModel, apiKey: config.geminiApiKey }),
      tts: new google.beta.TTS({
        model: config.ttsModel,
        voiceName: config.ttsVoice,
        apiKey: config.geminiApiKey,
      }),
    });
    session.on(voice.AgentSessionEventTypes.Error, (event) => {
      this.logger.warn({ error: event.error }, 'assistant session error');
    });
    await session.start({
      agent,
      room: this.room,
      inputOptions: { audioEnabled: false, textEnabled: false, closeOnDisconnect: false },
    });
    this.agent = agent;
    this.session = session;
    this.logger.info('assistant enabled');
  }

  async disable(): Promise<void> {
    if (!this.session) {
      return;
    }
    const session = this.session;
    this.session = undefined;
    this.agent = undefined;
    if (this.pending) {
      clearTimeout(this.pending.timer);
      this.pending = undefined;
    }
    this.context.clear();
    await session.close().catch(() => undefined);
    this.logger.info('assistant disabled');
  }

  hear(speaker: string, text: string): void {
    if (!this.session) {
      return;
    }
    if (this.pending && this.pending.speaker === speaker) {
      this.pending.parts.push(text);
      this.schedule(this.pending);
      return;
    }
    this.context.add(speaker, text);
    const question = this.extractQuestion(text);
    if (question === null) {
      return;
    }
    this.logger.info({ speaker, question }, 'assistant was addressed');
    const pending: PendingQuestion = {
      speaker,
      parts: question.length > 0 ? [question] : [],
      timer: setTimeout(() => undefined, 0),
    };
    this.pending = pending;
    this.schedule(pending);
  }

  private schedule(pending: PendingQuestion): void {
    clearTimeout(pending.timer);
    pending.timer = setTimeout(() => {
      if (this.pending === pending) {
        this.pending = undefined;
      }
      void this.answer(pending.speaker, pending.parts.join(' ').trim());
    }, config.questionWindowMs);
  }

  private extractQuestion(text: string): string | null {
    const words = text.split(/\s+/).filter((word) => word.length > 0);
    const folded = words.map((word) => fold(word.replace(/[^\p{L}\p{N}]/gu, '')));
    for (const phrase of this.wakePhrases) {
      for (let start = 0; start + phrase.length <= folded.length; start += 1) {
        const matches = phrase.every((word, offset) => folded[start + offset] === word);
        if (matches) {
          let end = start + phrase.length;
          if (folded[end] === 'oi') {
            end += 1;
          }
          return [...words.slice(0, start), ...words.slice(end)]
            .join(' ')
            .replace(/^[\s,.:;!?-]+/, '')
            .trim();
        }
      }
    }
    return null;
  }

  private async answer(speaker: string, question: string): Promise<void> {
    const session = this.session;
    const agent = this.agent;
    if (!session || !agent) {
      return;
    }
    if (this.busy) {
      this.logger.info({ speaker, question }, 'assistant is busy, question dropped');
      return;
    }
    this.busy = true;
    try {
      const prompt = question.length > 0 ? question : 'Hãy hỏi tôi cần giúp gì.';
      await agent.updateInstructions(
        `${BASE_INSTRUCTIONS}\n\nBây giờ là ${currentTime()}.\n\nNội dung cuộc họp đến nay:\n${this.context.render()}`,
      );
      this.logger.info({ speaker, prompt }, 'assistant is answering');
      const handle = session.generateReply({ userInput: `${speaker}: ${prompt}` });
      await handle.waitForPlayout();
      this.logger.info('assistant finished answering');
    } catch (error) {
      this.logger.warn({ error }, 'assistant failed to answer');
    } finally {
      this.busy = false;
    }
  }
}
