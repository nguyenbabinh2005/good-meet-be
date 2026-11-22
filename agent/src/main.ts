import { type JobContext, ServerOptions, cli, defineAgent } from '@livekit/agents';
import { fileURLToPath } from 'node:url';
import './config.js';
import { RoomAgent } from './room-agent.js';

export default defineAgent({
  entry: async (ctx: JobContext) => {
    await new RoomAgent(ctx).run();
  },
});

cli.runApp(new ServerOptions({ agent: fileURLToPath(import.meta.url) }));
