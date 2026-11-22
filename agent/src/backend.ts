import { log } from '@livekit/agents';
import { config } from './config.js';

export type AgentFlags = {
  publicCode: string;
  captionsEnabled: boolean;
  notesEnabled: boolean;
  assistantEnabled: boolean;
};

export class BackendClient {
  private readonly logger = log();

  async fetchFlags(roomName: string): Promise<AgentFlags | null> {
    const response = await fetch(
      `${config.backendUrl}/internal/media-rooms/${encodeURIComponent(roomName)}/agent-flags`,
    );
    if (response.status === 404) {
      return null;
    }
    if (!response.ok) {
      throw new Error(`Fetching agent flags failed with status ${response.status}`);
    }
    return (await response.json()) as AgentFlags;
  }

  async sendSegment(
    publicCode: string,
    participantIdentity: string,
    content: string,
    language: string | null,
  ): Promise<void> {
    const response = await fetch(
      `${config.backendUrl}/internal/meetings/${encodeURIComponent(publicCode)}/transcript-segments`,
      {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ participantIdentity, content, language }),
      },
    );
    if (!response.ok) {
      this.logger.warn(
        { status: response.status, participantIdentity },
        'backend rejected transcript segment',
      );
    }
  }
}
