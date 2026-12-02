// Hallow NAS for Android's signing cross check: does Node agree with the phone's signatures?
// argv[2] = a JSON file {"agent": "<agent folder or empty>", "cases": [{"method","path","time","body" (base64),"sig","spki","canonical"}]}
// With the agent's lib/auth.js it uses the agent's own canonical(), parsePublicKey() and verifySig(); without it, a reference
// verifier written straight from the contract: ECDSA P-256 / SHA-256 (DER) over "METHOD\nPATH\nX-Time\nsha256hex(body)".
// Prints {"source": "agent" | "reference", "results": [{"canonical": true|false, "ok": true|false}]}.
import fs from 'node:fs';
import path from 'node:path';
import crypto from 'node:crypto';
import { pathToFileURL } from 'node:url';

const input = JSON.parse(fs.readFileSync(process.argv[2], 'utf8'));
let source = 'reference';
let canonical = (m, p, t, b) => `${String(m).toUpperCase()}\n${p}\n${t}\n${crypto.createHash('sha256').update(b).digest('hex')}`;
let parse = s => crypto.createPublicKey({ key: Buffer.from(s, 'base64'), format: 'der', type: 'spki' });
let verify = (key, msg, sig) => crypto.verify('sha256', Buffer.from(msg), key, Buffer.from(sig, 'base64'));
const authJs = input.agent ? path.join(input.agent, 'lib', 'auth.js') : '';
if (authJs && fs.existsSync(authJs)) {
  const a = await import(pathToFileURL(authJs).href);
  if (a.canonical && a.verifySig && a.parsePublicKey) { source = 'agent'; canonical = a.canonical; parse = a.parsePublicKey; verify = a.verifySig; }
}
const results = input.cases.map(c => {
  const body = Buffer.from(c.body || '', 'base64');
  const msg = canonical(c.method, c.path, c.time, body);
  const key = parse(c.spki);
  return { canonical: msg === c.canonical, ok: !!key && verify(key, msg, c.sig) === true };
});
console.log(JSON.stringify({ source, results }));
