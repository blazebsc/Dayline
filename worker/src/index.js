// Dayline web Worker: serves the Wasm app (ASSETS) and proxies portal fetches
// server-side. The portal sends no CORS headers, so a browser cannot read its
// responses cross-origin; server-to-server there is no such rule. The proxy is
// strictly allowlisted to the endpoints Dayline actually calls, so this cannot
// be used as a general-purpose open proxy. It also cannot solve the portal's
// Turnstile login: the web app asks the user to paste session cookies, which
// arrive here as X-Portal-Cookie and are injected as the Cookie header below.
// Nothing is stored: cookies and credentials exist only in flight.

const SCHOOL_KIWI_PAGES = new Set([
  "/",
  "/rss",
  "/notices",
  "/student_details",
  "/caregiver_details",
  "/medical_details",
  "/groups",
  "/financial",
  "/reports",
  "/attendance",
  "/results_summary",
  "/results_list",
  "/results_all",
  "/results_awards",
  "/absence_report",
  "/careers_pathways",
  "/courseselection",
  "/details/change_password",
  "/details/data_sharing",
]);

const BROWSER_UA =
  "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36";

function isAllowed(target, method) {
  if (target.protocol !== "https:") return false;
  const host = target.hostname.toLowerCase();
  const path = target.pathname;

  // school.kiwi hosted portals: the exact pages Dayline reads or posts.
  if (host.endsWith(".school.kiwi")) {
    if (SCHOOL_KIWI_PAGES.has(path)) return true;
    if (/^\/attendance\/week\/\d+$/.test(path)) return true;
    if (/^\/calendar\/month\/\d{4}\/\d{1,2}$/.test(path)) return true;
    // Report downloads are filenames like abc.pdf (dots allowed, no nested path).
    if (/^\/reports\/download\/[^/]+$/.test(path)) return true;
    if (/^\/auth\/(sibling|logout)(\/|$)/.test(path) && method === "GET") return true;
    return false;
  }

  // Classic KAMAR web services: one fixed endpoint, any school host.
  // The hostname must look public (a dot, no localhost/IP literals in v1).
  if (
    path === "/api/api.php" &&
    host.includes(".") &&
    host !== "localhost" &&
    !/^\d+\.\d+\.\d+\.\d+$/.test(host) &&
    !host.includes(":")
  ) {
    return method === "GET" || method === "POST";
  }
  return false;
}

function corsHeaders(request) {
  const origin = request.headers.get("Origin") || "*";
  return {
    "Access-Control-Allow-Origin": origin,
    "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
    "Access-Control-Allow-Headers": "Content-Type, X-Portal-Cookie",
    "Access-Control-Max-Age": "86400",
    Vary: "Origin",
  };
}

async function handleProxy(request) {
  const cors = corsHeaders(request);
  if (request.method === "OPTIONS") {
    return new Response(null, { status: 204, headers: cors });
  }

  const incoming = new URL(request.url);
  const rawTarget = incoming.searchParams.get("url") || "";
  let target;
  try {
    target = new URL(rawTarget);
  } catch {
    return Response.json({ error: "bad url" }, { status: 400, headers: cors });
  }
  if (!isAllowed(target, request.method)) {
    return Response.json({ error: "not allowed" }, { status: 403, headers: cors });
  }

  const headers = new Headers();
  headers.set("User-Agent", BROWSER_UA);
  headers.set("Referer", target.origin + "/");
  const cookie = request.headers.get("X-Portal-Cookie");
  if (cookie) headers.set("Cookie", cookie);
  const contentType = request.headers.get("Content-Type");
  if (contentType) headers.set("Content-Type", contentType);
  const accept = request.headers.get("Accept");
  if (accept) headers.set("Accept", accept);

  const init = { method: request.method, headers, redirect: "follow" };
  if (request.method !== "GET" && request.method !== "HEAD") {
    init.body = request.body;
  }

  try {
    const upstream = await fetch(target.toString(), init);
    const responseHeaders = new Headers(cors);
    responseHeaders.set("Cache-Control", "no-store");
    const upstreamType = upstream.headers.get("Content-Type");
    if (upstreamType) responseHeaders.set("Content-Type", upstreamType);
    return new Response(upstream.body, {
      status: upstream.status,
      statusText: upstream.statusText,
      headers: responseHeaders,
    });
  } catch (e) {
    return Response.json(
      { error: String(e && e.message ? e.message : e) },
      { status: 502, headers: cors },
    );
  }
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    if (url.pathname === "/api/proxy") {
      return handleProxy(request);
    }
    // The .wasm binaries exceed Workers' 5 MiB per-file asset limit raw, so the
    // deploy steps store them gzipped as <file>.wasm.gz. Serving the wrapped
    // response from the script (instead of labelling the asset response) is
    // what makes Content-Encoding survive in production.
    if (url.pathname.endsWith(".wasm")) {
      // Bust any edge-cached pre-wrapper variant of this URL (the first deploy
      // served gzipped bytes labelled identity, which browsers cache hard).
      if (!url.searchParams.has("v")) {
        url.searchParams.set("v", "1");
        return Response.redirect(url.toString(), 302);
      }
      const gzUrl = new URL(url.pathname + ".gz", url.origin);
      const asset = await env.ASSETS.fetch(new Request(gzUrl, request));
      if (asset.ok) {
        // Decompress here and serve identity bytes: labelling the pass-through
        // stream Content-Encoding: gzip did not make Helium/Chrome decompress
        // it for instantiateStreaming (verified in console). CPU cost is the
        // trade; if this ever errors 1102 on the free plan, move the binaries
        // to R2 or Pages instead.
        const headers = new Headers(asset.headers);
        headers.set("Content-Type", "application/wasm");
        headers.delete("Content-Encoding");
        headers.set("Cache-Control", "public, max-age=31536000, immutable");
        const body = asset.body.pipeThrough(new DecompressionStream("gzip"));
        return new Response(body, { status: asset.status, headers });
      }
    }
    return env.ASSETS.fetch(request);
  },
};
