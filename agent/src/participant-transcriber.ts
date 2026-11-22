import { log, stt } from '@livekit/agents';
import type { STT } from '@livekit/agents-plugin-deepgram';
import { AudioStream, type RemoteTrack } from '@livekit/rtc-node';
import { AudioRecorder } from './audio-recorder.js';
import { config } from './config.js';

export type FinalTranscript = {
  identity: string;
  name: string;
  text: string;
  language: string | null;
};

const SAMPLE_RATE = 16000;

export class ParticipantTranscriber {
  private readonly logger = log();
  private readonly identity: string;
  private readonly name: string;
  private readonly onFinal: (transcript: FinalTranscript) => void;
  private readonly speechToText: STT;
  private stream?: stt.SpeechStream;
  private audio?: AudioStream;
  private recorder?: AudioRecorder;
  private stopped = false;

  constructor(
    speechToText: STT,
    identity: string,
    name: string,
    onFinal: (transcript: FinalTranscript) => void,
  ) {
    this.speechToText = speechToText;
    this.identity = identity;
    this.name = name;
    this.onFinal = onFinal;
  }

  start(track: RemoteTrack): void {
    this.logger.info({ identity: this.identity, name: this.name }, 'transcriber started');
    this.stream = this.speechToText.stream();
    this.audio = new AudioStream(track, { sampleRate: SAMPLE_RATE, numChannels: 1 });
    this.startRecorder();
    void this.pumpAudio(this.stream, this.audio);
    void this.consumeEvents(this.stream);
  }

  stop(): void {
    this.stopped = true;
    this.stream?.close();
    this.stream = undefined;
    this.audio?.cancel().catch(() => undefined);
    this.audio = undefined;
    this.recorder?.close();
    this.recorder = undefined;
  }

  private startRecorder(): void {
    if (config.debugAudioDir.length === 0) {
      return;
    }
    const stamp = new Date().toISOString().replace(/[:.]/g, '-');
    const safeIdentity = this.identity.replace(/[^a-zA-Z0-9_-]/g, '_');
    const fileName = `${stamp}_${safeIdentity}.wav`;
    try {
      this.recorder = new AudioRecorder(config.debugAudioDir, fileName, SAMPLE_RATE, 1);
      this.logger.info({ identity: this.identity, fileName }, 'recording debug audio');
    } catch (error) {
      this.logger.warn({ error }, 'could not start debug audio recording');
    }
  }

  private async pumpAudio(stream: stt.SpeechStream, audio: AudioStream): Promise<void> {
    try {
      for await (const frame of audio) {
        if (this.stopped) {
          return;
        }
        stream.pushFrame(frame);
        this.recorder?.write(frame.data);
      }
    } catch (error) {
      if (!this.stopped) {
        this.logger.warn({ error, identity: this.identity }, 'audio pump stopped');
      }
    }
  }

  private async consumeEvents(stream: stt.SpeechStream): Promise<void> {
    try {
      for await (const event of stream) {
        if (event.type === stt.SpeechEventType.START_OF_SPEECH) {
          this.logger.debug({ identity: this.identity }, 'speech started');
          continue;
        }
        if (event.type === stt.SpeechEventType.END_OF_SPEECH) {
          this.logger.debug({ identity: this.identity }, 'speech ended');
          continue;
        }
        if (event.type !== stt.SpeechEventType.FINAL_TRANSCRIPT) {
          continue;
        }
        const alternative = event.alternatives?.[0];
        const text = alternative?.text.trim() ?? '';
        if (text.length === 0) {
          continue;
        }
        const language = alternative?.language ? String(alternative.language) : null;
        this.logger.debug({ identity: this.identity, text, language }, 'final transcript');
        this.onFinal({ identity: this.identity, name: this.name, text, language });
      }
      if (!this.stopped) {
        this.logger.warn({ identity: this.identity }, 'speech stream ended unexpectedly');
      }
    } catch (error) {
      if (!this.stopped) {
        this.logger.warn({ error, identity: this.identity }, 'speech stream stopped');
      }
    }
  }
}
