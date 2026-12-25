import { createHash } from "node:crypto";
import { readFileSync, writeFileSync } from "node:fs";

const code = readFileSync("plugin/index.js");
const hash = createHash("sha256").update(code).digest("hex");

const versionArgIdx = process.argv.indexOf("--version");
let existing = {};
try {
  existing = JSON.parse(readFileSync("plugin/manifest.json", "utf8"));
} catch {
  existing = {};
}

const version = versionArgIdx >= 0 && process.argv[versionArgIdx + 1]
  ? process.argv[versionArgIdx + 1]
  : (existing.version || "0.2.0");

const manifest = JSON.stringify({
  name: "Voice Island",
  description: "Zeigt Discord-Voice-Channels und Anrufe als natives Android Live Update / HyperOS Island (benötigt die Begleit-App).",
  authors: [{ name: "Fufi1925" }],
  main: "index.js",
  version,
  hash,
  vendetta: { icon: "ic_call" }
}, null, 2) + "\n";

if (process.argv.includes("--check")) {
  let current = "";
  try {
    current = readFileSync("plugin/manifest.json", "utf8").replace(/\r\n/g, "\n");
  } catch {
    console.error("plugin/manifest.json is missing; run: node scripts/manifest.mjs");
    process.exit(1);
  }
  if (current !== manifest) {
    console.error("plugin/manifest.json is out of date; run: node scripts/manifest.mjs");
    process.exit(1);
  }
  console.log(`manifest.json up to date (v${version}, sha256=${hash.slice(0, 12)}…)`);
} else {
  writeFileSync("plugin/manifest.json", manifest);
  console.log(`Wrote plugin/manifest.json (v${version}, sha256=${hash.slice(0, 12)}…)`);
}
