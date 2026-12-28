import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync, readdirSync } from "node:fs";
import { join } from "node:path";

test("Die Anrufanzeige verwendet ausschließlich die Systemoberfläche", () => {
  const root = "companion/app/src";
  for (const file of readdirSync(root, { recursive: true })) {
    if (!/\.(kt|java|xml)$/.test(file)) continue;
    const source = readFileSync(join(root, file), "utf8");
    assert.doesNotMatch(source,
      /SYSTEM_ALERT_WINDOW|TYPE_APPLICATION_OVERLAY|TYPE_ACCESSIBILITY_OVERLAY|ACTION_MANAGE_OVERLAY_PERMISSION|canDrawOverlays|TYPE_SYSTEM_ALERT|TYPE_SYSTEM_OVERLAY/,
      file);
  }
});
