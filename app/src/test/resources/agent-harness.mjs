// Hallow NAS for Android's cross test: the REAL Hallow NAS agent (server.js from the agent folder given as argv[2]) on 127.0.0.1 with the
// agent's own test stand-ins - a made-up NAS's /proc and /sys in a temp folder, a fake Docker Engine on a named pipe / socket with
// made-up containers, a stand-in fetch for the Hallow services and GitHub. Nothing real is read; no real Docker, no network.
// Prints one JSON line {"port":..., "code":"12345678"}, then answers stdin lines: "code" (a new pairing code), "poll" (the agent looks
// again), "break" (a container stops unexpectedly, then a poll), "quit".
import path from 'node:path';
import readline from 'node:readline';
import { pathToFileURL } from 'node:url';

const dir = process.argv[2];
const imp = f => import(pathToFileURL(path.join(dir, f)).href);
const { createAgent } = await imp('server.js');
const { tmp, fakeHost, fakeFetch } = await imp('test/helpers.mjs');
const { fakeDocker } = await imp('test/fake-docker.mjs');

const root = tmp('hallow-nas-android-x-');
const h = fakeHost(root);
const docker = await fakeDocker();
docker.addImage({ ref: 'hallow-places:1.2', digest: 'sha256:' + 'a'.repeat(64) });
docker.addImage({ ref: 'made-up/media:latest', digest: 'sha256:' + 'b'.repeat(64) });
docker.addImage({ ref: 'cloudflare/cloudflared:latest', digest: 'sha256:' + 'c'.repeat(64) });
docker.addContainer({ name: 'hallow-places', image: 'hallow-places:1.2', health: 'healthy' });
docker.addContainer({ name: 'media', image: 'made-up/media:latest' });
docker.addContainer({ name: 'cloudflared', image: 'cloudflare/cloudflared:latest' });
docker.state.logs?.set?.('media', 'started\nlistening on 8096\n');

const agent = createAgent({
  host: '127.0.0.1', dataDir: path.join(root, 'data'), configDir: path.join(root, 'config'), dockerSocket: docker.socketPath, allowActions: true,
  protected: ['cloudflared'], selfName: 'hallow-nas-agent', composeDirs: [root], proc: h.proc, sys: h.sys, smartDir: h.smart,
  volumes: [{ name: 'volume1', path: root }], backups: [], services: [{ name: 'places', path: 'http://nas.invalid:8091' }],
  fetch: fakeFetch(), githubCheck: false, updateCheckHours: 0, log: false, timers: false, longPollMs: 1500, say: () => {},
});
const port = await agent.listen(0, '127.0.0.1');
await agent.poll();
console.log(JSON.stringify({ port, code: agent.newCode().code }));

const rl = readline.createInterface({ input: process.stdin });
for await (const line of rl) {
  const c = line.trim();
  if (c === 'code') console.log(JSON.stringify({ code: agent.newCode().code }));
  else if (c === 'poll') { await agent.poll(); console.log('{"ok":true}'); }
  else if (c === 'break') {
    docker.addImage({ ref: 'made-up/broken:latest' });
    docker.addContainer({ name: 'broken-app', image: 'made-up/broken:latest', state: 'exited', exitCode: 1 });
    await agent.poll(); console.log('{"ok":true}');
  }
  else if (c === 'quit') break;
}
await agent.close(); await docker.close();
process.exit(0);
