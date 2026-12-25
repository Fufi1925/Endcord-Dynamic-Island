import { createHash } from "node:crypto";
import { readFileSync, writeFileSync } from "node:fs";
const hash = createHash("sha256").update(readFileSync("plugin/index.js")).digest("hex");
writeFileSync("plugin/manifest.json", JSON.stringify({
  name: "Voice Island",
  description: "Zeigt Discord-Anrufe als Android Live Update (braucht die Begleit-App).",
  authors: [{ name: "Fufi1925" }],
  main: "index.js",
  version: "0.1.0",
  hash,
  vendetta: { icon: "ic_call" }
}, null, 2) + "\n");
