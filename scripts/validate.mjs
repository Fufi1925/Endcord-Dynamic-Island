import { createHash } from "node:crypto";
import { existsSync, readFileSync } from "node:fs";
import path from "node:path";

const manifestPath = "plugin/manifest.json";
const manifest = JSON.parse(readFileSync(manifestPath, "utf8"));

function fail(msg) {
  console.error("VALIDATION FAILED:", msg);
  process.exit(1);
}

for (const field of ["name", "description", "main", "hash", "version"]) {
  if (typeof manifest[field] !== "string" || !manifest[field].trim()) {
    fail(`Missing or invalid field '${field}' in ${manifestPath}`);
  }
}

if (!Array.isArray(manifest.authors) || manifest.authors.length === 0 || !manifest.authors.every(a => a && typeof a.name === "string" && a.name.trim())) {
  fail("manifest.authors must be a non-empty array of { name: string }");
}

if (!/^[0-9a-f]{64}$/.test(manifest.hash)) {
  fail("manifest.hash must be a lowercase 64-character SHA-256 hex string");
}

if (!/^\d+\.\d+\.\d+$/.test(manifest.version)) {
  fail("manifest.version must be semver (x.y.z)");
}

const mainPath = path.join("plugin", manifest.main);
if (!existsSync(mainPath)) fail(`Main file not found: ${mainPath}`);

const code = readFileSync(mainPath, "utf8");
const actualHash = createHash("sha256").update(code).digest("hex");
if (actualHash !== manifest.hash) {
  fail(`SHA-256 mismatch: manifest=${manifest.hash}, actual=${actualHash}`);
}

// Verify expression parses identically to Endcord's evalPlugin wrapper:
// `vendetta => { return ${plugin.js} }`
try {
  new Function("vendetta", `return ${code}`);
} catch (err) {
  fail(`Plugin JS syntax error under Endcord wrapper: ${err.message}`);
}

// Mirror Endcord Mobile Next's core/pluginScan.ts checks
const SERIOUS_PATTERNS = [
  ["token (getToken)", /\bgetToken\b/],
  [
    "dynamicCode",
    /\beval\s*\)?\s*(?:\?\.\s*)?\(|\bFunction\s*\(\s*(?!["']return this["']\s*\))|(?:\.\s*constructor|\[\s*["'`]constructor["'`]\s*\])\s*(?:\.\s*constructor\b|\[\s*["'`]constructor["'`]\s*\])/
  ],
  ["files (NativeFileModule/RTNFileManager/DCDFileManager)", /\b(?:NativeFileModule|RTNFileManager|DCDFileManager)\b/],
  ["native (nativeModuleProxy/__turboModuleProxy)", /\b(?:nativeModuleProxy|__turboModuleProxy)\b/],
  ["obfuscated (long encoded string)", /["'`][A-Za-z0-9+/=]{3000,}["'`]/]
];

for (const [label, regex] of SERIOUS_PATTERNS) {
  if (regex.test(code)) fail(`Endcord pluginScan.ts would flag SERIOUS risk: ${label}`);
}

console.log(`Validation passed: ${manifest.name} v${manifest.version} (${code.length} bytes, sha256=${actualHash.slice(0, 12)}…, 0 serious risks)`);
