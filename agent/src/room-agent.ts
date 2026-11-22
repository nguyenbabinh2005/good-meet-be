import { type JobContext, log } from '@livekit/agents';
import * as deepgram from '@livekit/agents-plugin-deepgram';
import {
  type RemoteParticipant,
  type RemoteTrack,
  type RemoteTrackPublication,
  RoomEvent,
  TrackKind,
  TrackSource,
} from '@livekit/rtc-node';
import { Assistant } from './assistant.js';
import { type AgentFlags, BackendClient } from './backend.js';
import { config } from './config.js';
import { type FinalTranscript, ParticipantTranscriber } from './participant-transcriber.js';

const SPEAKER_PREFIXES = ['user_', 'guest_'];

function isSpeaker(identity: string): boolean {
  return SPEAKER_PREFIXES.some((prefix) => identity.startsWith(prefix));
}

export class RoomAgent {
  private readonly logger = log();
  private readonly ctx: JobContext;
  private readonly backend = new BackendClient();
  private readonly assistant: Assistant;
  private readonly speechToText: deepgram.STT;
  private readonly transcribers = new Map<string, ParticipantTranscriber>();
  private flags: AgentFlags | null = null;
  private poller?: NodeJS.Timeout;
  private polling = false;
  private closed = false;

  constructor(ctx: JobContext) {
    this.ctx = ctx;
    this.assistant = new Assistant(ctx.room);
    this.speechToText = new deepgram.STT({
      model: config.sttModel,
      language: config.sttLanguage,
      interimResults: false,
      endpointing: config.sttEndpointingMs,
    });
    this.speechToText.on('error', (event) => {
      this.logger.warn(
        { error: event.error, recoverable: event.recoverable },
        'speech to text error',
      );
    });
  }

  async run(): Promise<void> {
    const roomName = this.ctx.job.room?.name ?? '';
    const initial = await this.backend.fetchFlags(roomName);
    if (initial === null) {
      this.logger.info({ roomName }, 'room does not belong to a meeting, leaving');
      this.ctx.shutdown('not a meeting room');
      return;
    }
    this.flags = initial;

    this.ctx.addShutdownCallback(async () => this.close());

    const room = this.ctx.room;
    room.on(RoomEvent.TrackSubscribed, this.onTrackSubscribed);
    room.on(RoomEvent.TrackUnsubscribed, this.onTrackUnsubscribed);
    room.on(RoomEvent.ParticipantDisconnected, this.onParticipantDisconnected);

    await this.ctx.connect();

    for (const participant of room.remoteParticipants.values()) {
      for (const publication of participant.trackPublications.values()) {
        if (publication.track) {
          this.attach(publication.track, publication, participant);
        }
      }
    }

    await this.applyFlags(initial);
    this.poller = setInterval(() => void this.poll(roomName), config.flagsIntervalMs);
  }

  private async poll(roomName: string): Promise<void> {
    if (this.polling || this.closed) {
      return;
    }
    this.polling = true;
    try {
      const flags = await this.backend.fetchFlags(roomName);
      if (flags === null) {
        this.ctx.shutdown('meeting room not found');
        return;
      }
      await this.applyFlags(flags);
    } catch (error) {
      this.logger.warn({ error }, 'failed to refresh agent flags');
    } finally {
      this.polling = false;
    }
  }

  private async applyFlags(flags: AgentFlags): Promise<void> {
    this.flags = flags;
    if (flags.assistantEnabled && !this.assistant.active) {
      await this.assistant.enable();
    } else if (!flags.assistantEnabled && this.assistant.active) {
      await this.assistant.disable();
    }
  }

  private readonly onTrackSubscribed = (
    track: RemoteTrack,
    publication: RemoteTrackPublication,
    participant: RemoteParticipant,
  ): void => {
    this.attach(track, publication, participant);
  };

  private readonly onTrackUnsubscribed = (
    _track: RemoteTrack,
    publication: RemoteTrackPublication,
  ): void => {
    this.detach(publication.sid);
  };

  private readonly onParticipantDisconnected = (participant: RemoteParticipant): void => {
    for (const publication of participant.trackPublications.values()) {
      this.detach(publication.sid);
    }
  };

  private attach(
    track: RemoteTrack,
    publication: RemoteTrackPublication,
    participant: RemoteParticipant,
  ): void {
    const trackSid = publication.sid;
    if (
      !trackSid ||
      track.kind !== TrackKind.KIND_AUDIO ||
      publication.source !== TrackSource.SOURCE_MICROPHONE ||
      !isSpeaker(participant.identity) ||
      this.transcribers.has(trackSid)
    ) {
      return;
    }
    const name = participant.name && participant.name.length > 0 ? participant.name : participant.identity;
    const transcriber = new ParticipantTranscriber(
      this.speechToText,
      participant.identity,
      name,
      this.onFinal,
    );
    this.transcribers.set(trackSid, transcriber);
    transcriber.start(track);
  }

  private detach(trackSid: string | undefined): void {
    if (!trackSid) {
      return;
    }
    const transcriber = this.transcribers.get(trackSid);
    if (transcriber) {
      transcriber.stop();
      this.transcribers.delete(trackSid);
    }
  }

  private readonly onFinal = (transcript: FinalTranscript): void => {
    const flags = this.flags;
    if (!flags) {
      return;
    }
    if (flags.notesEnabled) {
      this.backend
        .sendSegment(flags.publicCode, transcript.identity, transcript.text, transcript.language)
        .catch((error: unknown) =>
          this.logger.warn({ error, identity: transcript.identity }, 'failed to send segment'),
        );
    }
    if (flags.assistantEnabled) {
      this.assistant.hear(transcript.name, transcript.text);
    }
  };

  private async close(): Promise<void> {
    if (this.closed) {
      return;
    }
    this.closed = true;
    if (this.poller) {
      clearInterval(this.poller);
    }
    for (const transcriber of this.transcribers.values()) {
      transcriber.stop();
    }
    this.transcribers.clear();
    await this.assistant.disable();
    await this.speechToText.close().catch(() => undefined);
  }
}
