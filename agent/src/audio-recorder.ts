import { closeSync, mkdirSync, openSync, writeSync } from 'node:fs';
import { join } from 'node:path';

const HEADER_SIZE = 44;
const HEADER_REFRESH_BYTES = 160000;

export class AudioRecorder {
  private readonly fd: number;
  private readonly sampleRate: number;
  private readonly channels: number;
  private dataBytes = 0;
  private bytesSinceHeader = 0;
  private closed = false;

  constructor(directory: string, fileName: string, sampleRate: number, channels: number) {
    mkdirSync(directory, { recursive: true });
    this.fd = openSync(join(directory, fileName), 'w');
    this.sampleRate = sampleRate;
    this.channels = channels;
    this.writeHeader();
  }

  write(samples: Int16Array): void {
    if (this.closed) {
      return;
    }
    const chunk = Buffer.from(samples.buffer, samples.byteOffset, samples.byteLength);
    writeSync(this.fd, chunk, 0, chunk.length, HEADER_SIZE + this.dataBytes);
    this.dataBytes += chunk.length;
    this.bytesSinceHeader += chunk.length;
    if (this.bytesSinceHeader >= HEADER_REFRESH_BYTES) {
      this.writeHeader();
    }
  }

  close(): void {
    if (this.closed) {
      return;
    }
    this.writeHeader();
    this.closed = true;
    closeSync(this.fd);
  }

  private writeHeader(): void {
    const header = Buffer.alloc(HEADER_SIZE);
    header.write('RIFF', 0);
    header.writeUInt32LE(36 + this.dataBytes, 4);
    header.write('WAVE', 8);
    header.write('fmt ', 12);
    header.writeUInt32LE(16, 16);
    header.writeUInt16LE(1, 20);
    header.writeUInt16LE(this.channels, 22);
    header.writeUInt32LE(this.sampleRate, 24);
    header.writeUInt32LE(this.sampleRate * this.channels * 2, 28);
    header.writeUInt16LE(this.channels * 2, 32);
    header.writeUInt16LE(16, 34);
    header.write('data', 36);
    header.writeUInt32LE(this.dataBytes, 40);
    writeSync(this.fd, header, 0, HEADER_SIZE, 0);
    this.bytesSinceHeader = 0;
  }
}
