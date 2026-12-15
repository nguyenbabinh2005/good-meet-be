import dotenv from 'dotenv';

dotenv.config({ path: '.env.local', quiet: true });
dotenv.config({ quiet: true });

function numberFrom(value: string | undefined, fallback: number): number {
  const parsed = Number(value);
  return value !== undefined && value !== '' && Number.isFinite(parsed) ? parsed : fallback;
}

export const config = {
  backendUrl: (process.env.BACKEND_URL ?? 'http://localhost:8080').replace(/\/+$/, ''),
  flagsIntervalMs: numberFrom(process.env.FLAGS_INTERVAL_MS, 3000),
  sttModel: process.env.DEEPGRAM_STT_MODEL ?? 'nova-3',
  sttLanguage: process.env.DEEPGRAM_STT_LANGUAGE ?? 'vi',
  sttEndpointingMs: numberFrom(process.env.DEEPGRAM_ENDPOINTING_MS, 500),
  ttsModel: process.env.GEMINI_TTS_MODEL ?? 'gemini-3.8-flash-lite-tts',
  ttsVoice: process.env.GEMINI_TTS_VOICE ?? 'Kore',
  llmModel: process.env.GEMINI_MODEL ?? 'gemini-3.5-flash-lite',
  geminiApiKey: process.env.GOOGLE_API_KEY ?? process.env.GEMINI_API_KEY,
  wakeWords: (process.env.ASSISTANT_WAKE_WORDS ?? 'trợ lý,chợ lý,lý ơi,assistant,gemini')
    .split(',')
    .map((word) => word.trim().toLowerCase())
    .filter((word) => word.length > 0),
  timeZone: process.env.ASSISTANT_TIMEZONE ?? 'Asia/Ho_Chi_Minh',
  replyLanguage: process.env.ASSISTANT_REPLY_LANGUAGE ?? 'Vietnamese',
  debugAudioDir: process.env.DEBUG_AUDIO_DIR ?? '',
  apiTimeoutMs: numberFrom(process.env.ASSISTANT_API_TIMEOUT_MS, 30000),
  maxContextChars: numberFrom(process.env.ASSISTANT_MAX_CONTEXT_CHARS, 12000),
  questionWindowMs: numberFrom(process.env.ASSISTANT_QUESTION_WINDOW_MS, 1500),
};
