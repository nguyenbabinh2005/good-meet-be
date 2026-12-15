import { describe, expect, it } from 'vitest';
import { MeetingContext } from '../src/meeting-context.js';

describe('MeetingContext', () => {
  it('renders nothing when empty', () => {
    expect(new MeetingContext(100).render()).toBe('');
  });

  it('renders lines as "speaker: text" in the order they were added', () => {
    const context = new MeetingContext(100);

    context.add('An', 'xin chào');
    context.add('Bình', 'chào An');

    expect(context.render()).toBe('An: xin chào\nBình: chào An');
  });

  it('keeps every line while the total size stays within the limit', () => {
    const context = new MeetingContext(24);

    context.add('a', '12345678');
    context.add('b', '12345678');

    expect(context.render()).toBe('a: 12345678\nb: 12345678');
  });

  it('drops the oldest line once the limit is exceeded', () => {
    const context = new MeetingContext(23);

    context.add('a', '12345678');
    context.add('b', '12345678');

    expect(context.render()).toBe('b: 12345678');
  });

  it('drops several old lines when a long line arrives', () => {
    const context = new MeetingContext(25);

    context.add('a', '1');
    context.add('b', '2');
    context.add('c', '3');
    context.add('d', 'x'.repeat(20));

    expect(context.render()).toBe(`d: ${'x'.repeat(20)}`);
  });

  it('keeps the newest line even when it alone exceeds the limit', () => {
    const context = new MeetingContext(5);

    context.add('An', 'một câu rất dài vượt quá giới hạn');

    expect(context.render()).toBe('An: một câu rất dài vượt quá giới hạn');
  });

  it('counts characters, not bytes, so accented text is measured by length', () => {
    const context = new MeetingContext(12);

    context.add('An', 'xin chào');
    context.add('Bình', 'ok');

    expect(context.render()).toBe('Bình: ok');
  });

  it('forgets everything on clear', () => {
    const context = new MeetingContext(100);
    context.add('An', 'xin chào');

    context.clear();

    expect(context.render()).toBe('');
  });

  it('starts with a fresh size budget after clear', () => {
    const context = new MeetingContext(24);
    context.add('a', '12345678');
    context.add('b', '12345678');

    context.clear();
    context.add('c', '12345678');
    context.add('d', '12345678');

    expect(context.render()).toBe('c: 12345678\nd: 12345678');
  });
});
