import { cpSync, mkdirSync, readFileSync, rmSync, writeFileSync } from "node:fs";
import path from "node:path";

const root = process.cwd();
const outDir = path.join(root, "netlify-dist");
const sourceHtml = path.join(root, "app", "src", "main", "assets", "arpan_lab.html");
const syncScriptSrc = path.join(root, "netlify", "supabase-web-sync.js");

// Read Supabase configuration strictly from Netlify build-time environment variables.
// No keys are hardcoded in source control.
const supabaseUrl = String(process.env.SUPABASE_URL || "").trim().replace(/\/+$/, "");
const supabaseKey = String(process.env.SUPABASE_PUBLISHABLE_KEY || "").trim();

rmSync(outDir, { recursive: true, force: true });
mkdirSync(outDir, { recursive: true });

let html = readFileSync(sourceHtml, "utf8");
const injection =
  '\n<script src="/supabase-config.js"></script>\n' +
  '<script src="/supabase-web-sync.js"></script>\n';

const bodyCloseIdx = html.toLowerCase().lastIndexOf("</body>");
if (bodyCloseIdx === -1) {
  throw new Error("Could not find closing </body> tag in arpan_lab.html");
}
html = html.slice(0, bodyCloseIdx) + injection + html.slice(bodyCloseIdx);

writeFileSync(path.join(outDir, "index.html"), html, "utf8");

writeFileSync(
  path.join(outDir, "supabase-config.js"),
  `window.__ARPAN_SUPABASE__ = ${JSON.stringify({ url: supabaseUrl, key: supabaseKey })};\n`,
  "utf8"
);

cpSync(syncScriptSrc, path.join(outDir, "supabase-web-sync.js"));

// Also emit _redirects and _headers so manual Netlify Drop uploads get identical behavior.
writeFileSync(path.join(outDir, "_redirects"), "/* /index.html 200\n", "utf8");
writeFileSync(
  path.join(outDir, "_headers"),
  [
    "/*",
    "  X-Content-Type-Options: nosniff",
    "  Referrer-Policy: strict-origin-when-cross-origin",
    "  X-Frame-Options: SAMEORIGIN",
    "",
    "/",
    "  Cache-Control: no-cache",
    "",
    "/index.html",
    "  Cache-Control: no-cache",
    "",
    "/supabase-config.js",
    "  Cache-Control: no-store",
    "",
  ].join("\n"),
  "utf8"
);

const configured =
  supabaseUrl.startsWith("https://") &&
  supabaseUrl.includes(".supabase.co") &&
  !supabaseUrl.toUpperCase().includes("YOUR_PROJECT_ID") &&
  supabaseKey.length > 0 &&
  !supabaseKey.toUpperCase().includes("YOUR_SUPABASE_PUBLISHABLE_KEY");

console.log(
  `Built netlify-dist/ successfully (Supabase cloud sync: ${configured ? "configured" : "not configured — running local-only"}).`
);
