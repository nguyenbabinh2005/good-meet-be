import { mkdtempSync, readFileSync, rmSync, statSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { AudioRecorder } from '../src/audio-recorder.js';

const HEADER_SIZE = 44;

describe('AudioRecorder', () => {
  let directory: string;

  beforeEach(() => {
    directory = mkdtempSync(join(tmpdir(), 'audio-recorder-'));
  });

  afterEach(() => {
    rmSync(directory, { recursive: true, force: true });
  });

  function read(fileName: string): Buffer {
    return readFileSync(join(directory, fileName));
  }

  function samplesOf(file: Buffer): number[] {
    const values: number[] = [];
    for (let offset = HEADER_SIZE; offset < file.length; offset += 2) {
      values.push(file.readInt16LE(offset));
    }
    return values;
  }

  it('writes a valid mono WAV header on close', () => {
    const recorder = new AudioRecorder(directory, 'a.wav', 16000, 1);

    recorder.write(Int16Array.from([1, 2, 3, 4]));
    recorder.close();

    const file = read('a.wav');
    expect(file.toString('ascii', 0, 4)).toBe('RIFF');
    expect(file.readUInt32LE(4)).toBe(36 + 8);
    expect(file.toString('ascii', 8, 12)).toBe('WAVE');
    expect(file.toString('ascii', 12, 16)).toBe('fmt ');
    expect(file.readUInt32LE(16)).toBe(16);
    expect(file.readUInt16LE(20)).toBe(1);
    expect(file.readUInt16LE(22)).toBe(1);
    expect(file.readUInt32LE(24)).toBe(16000);
    expect(file.readUInt32LE(28)).toBe(32000);
    expect(file.readUInt16LE(32)).toBe(2);
    expect(file.readUInt16LE(34)).toBe(16);
    expect(file.toString('ascii', 36, 40)).toBe('data');
    expect(file.readUInt32LE(40)).toBe(8);
  });

  it('derives byte rate and block align from sample rate and channels', () => {
    const recorder = new AudioRecorder(directory, 'stereo.wav', 48000, 2);

    recorder.close();

    const file = read('stereo.wav');
    expect(file.readUInt16LE(22)).toBe(2);
    expect(file.readUInt32LE(24)).toBe(48000);
    expect(file.readUInt32LE(28)).toBe(48000 * 2 * 2);
    expect(file.readUInt16LE(32)).toBe(4);
  });

  it('writes an empty recording as a header only', () => {
    const recorder = new AudioRecorder(directory, 'empty.wav', 16000, 1);

    recorder.close();

    const file = read('empty.wav');
    expect(file.length).toBe(HEADER_SIZE);
    expect(file.readUInt32LE(4)).toBe(36);
    expect(file.readUInt32LE(40)).toBe(0);
  });

  it('appends consecutive writes contiguously after the header', () => {
    const recorder = new AudioRecorder(directory, 'a.wav', 16000, 1);

    recorder.write(Int16Array.from([1, 2, 3]));
    recorder.write(Int16Array.from([-4, 5]));
    recorder.close();

    const file = read('a.wav');
    expect(samplesOf(file)).toEqual([1, 2, 3, -4, 5]);
    expect(file.readUInt32LE(40)).toBe(10);
  });

  it('writes only the visible window of a subarray', () => {
    const recorder = new AudioRecorder(directory, 'a.wav', 16000, 1);
    const samples = Int16Array.from([9, 9, 1, 2, 3, 9, 9]);

    recorder.write(samples.subarray(2, 5));
    recorder.close();

    expect(samplesOf(read('a.wav'))).toEqual([1, 2, 3]);
  });

  it('creates missing directories', () => {
    const nested = join(directory, 'one', 'two');

    const recorder = new AudioRecorder(nested, 'a.wav', 16000, 1);
    recorder.close();

    expect(statSync(join(nested, 'a.wav')).isFile()).toBe(true);
  });

  it('keeps the header at zero data bytes until enough audio has been written', () => {
    const recorder = new AudioRecorder(directory, 'a.wav', 16000, 1);

    recorder.write(new Int16Array(10));

    const file = read('a.wav');
    expect(file.length).toBe(HEADER_SIZE + 20);
    expect(file.readUInt32LE(40)).toBe(0);
    recorder.close();
  });

  it('refreshes the header once 160000 bytes have been written', () => {
    const recorder = new AudioRecorder(directory, 'a.wav', 16000, 1);

    recorder.write(new Int16Array(80000));

    const file = read('a.wav');
    expect(file.readUInt32LE(40)).toBe(160000);
    expect(file.readUInt32LE(4)).toBe(36 + 160000);
    recorder.close();
  });

  it('ignores writes after close', () => {
    const recorder = new AudioRecorder(directory, 'a.wav', 16000, 1);
    recorder.write(Int16Array.from([1, 2]));
    recorder.close();
    const sizeAfterClose = statSync(join(directory, 'a.wav')).size;

    recorder.write(Int16Array.from([3, 4]));

    expect(statSync(join(directory, 'a.wav')).size).toBe(sizeAfterClose);
    expect(read('a.wav').readUInt32LE(40)).toBe(4);
  });

  it('can be closed more than once', () => {
    const recorder = new AudioRecorder(directory, 'a.wav', 16000, 1);

    recorder.close();

    expect(() => recorder.close()).not.toThrow();
  });
});
