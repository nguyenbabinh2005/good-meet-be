export class MeetingContext {
  private readonly lines: string[] = [];
  private size = 0;
  private readonly maxChars: number;

  constructor(maxChars: number) {
    this.maxChars = maxChars;
  }

  add(speaker: string, text: string): void {
    const line = `${speaker}: ${text}`;
    this.lines.push(line);
    this.size += line.length + 1;
    while (this.size > this.maxChars && this.lines.length > 1) {
      const removed = this.lines.shift();
      this.size -= (removed?.length ?? 0) + 1;
    }
  }

  render(): string {
    return this.lines.join('\n');
  }

  clear(): void {
    this.lines.length = 0;
    this.size = 0;
  }
}
