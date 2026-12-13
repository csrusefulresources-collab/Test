// WA AI Relay: Meta ke webhook ko receive karta hai aur Android app ke liye queue mein rakhta hai.
// App har 2 second mein /poll karti hai. Koi tunnel nahi chahiye.

const TTL_MS = 10 * 60 * 1000; // 10 minute baad purane items khud hat jate hain

function json(obj, status = 200) {
  return new Response(JSON.stringify(obj), {
    status,
    headers: { "content-type": "application/json; charset=utf-8" },
  });
}

export class Relay {
  constructor(state, env) {
    this.state = state;
    this.env = env;
    this.lastPoll = 0;
  }

  async fetch(request) {
    const url = new URL(request.url);
    const path = url.pathname.replace(/\/+$/, "") || "/";
    const method = request.method;
    const storage = this.state.storage;
    const cfg = await storage.get("cfg");

    if (path === "/") {
      return new Response("WA AI Relay chal raha hai ✅", {
        headers: { "content-type": "text/plain; charset=utf-8" },
      });
    }

    // ---- Meta webhook ----
    if (path === "/webhook") {
      if (method === "GET") {
        const ok =
          cfg &&
          url.searchParams.get("hub.mode") === "subscribe" &&
          url.searchParams.get("hub.verify_token") === cfg.verifyToken;
        return ok
          ? new Response(url.searchParams.get("hub.challenge") || "", { status: 200 })
          : new Response("forbidden", { status: 403 });
      }
      if (method === "POST") {
        if (!cfg) return new Response("not configured", { status: 403 });
        const body = await request.text();
        const now = Date.now();
        let queue = (await storage.get("queue")) || [];
        queue = queue.filter((x) => now - x.ts < TTL_MS);
        queue.push({ id: crypto.randomUUID(), ts: now, body });
        if (queue.length > 200) queue = queue.slice(-200);
        await storage.put("queue", queue);
        await storage.put("lastHit", now);
        return new Response("ok", { status: 200 });
      }
    }

    // ---- App ke endpoints (secret chahiye) ----
    const secret = request.headers.get("x-relay-secret") || "";

    if (path === "/setup" && method === "POST") {
      if (secret.length < 12) return json({ error: "secret kam az kam 12 characters ka ho" }, 400);
      if (cfg && cfg.secret !== secret) {
        return json({ error: "Yeh relay pehle se kisi aur secret se claim ho chuka hai" }, 401);
      }
      let b = {};
      try { b = await request.json(); } catch (e) {}
      const verifyToken = String(b.verifyToken || "").trim();
      if (!verifyToken) return json({ error: "verifyToken chahiye" }, 400);
      await storage.put("cfg", { secret, verifyToken });
      return json({ ok: true });
    }

    if (!cfg || cfg.secret !== secret) return json({ error: "unauthorized" }, 401);

    if (path === "/status" && method === "GET") {
      const queue = (await storage.get("queue")) || [];
      return json({
        configured: true,
        queued: queue.length,
        lastHit: (await storage.get("lastHit")) || 0,
        lastPoll: this.lastPoll,
        now: Date.now(),
      });
    }

    if (path === "/poll" && method === "GET") {
      this.lastPoll = Date.now();
      const all = (await storage.get("queue")) || [];
      const queue = all.filter((x) => this.lastPoll - x.ts < TTL_MS);
      if (queue.length !== all.length) await storage.put("queue", queue);
      return json({ items: queue.map(({ id, body }) => ({ id, body })) });
    }

    if (path === "/ack" && method === "POST") {
      let b = {};
      try { b = await request.json(); } catch (e) {}
      const ids = new Set(Array.isArray(b.ids) ? b.ids : []);
      const queue = ((await storage.get("queue")) || []).filter((x) => !ids.has(x.id));
      await storage.put("queue", queue);
      return json({ ok: true, left: queue.length });
    }

    return json({ error: "not found" }, 404);
  }
}

export default {
  async fetch(request, env) {
    const stub = env.RELAY.get(env.RELAY.idFromName("main"));
    return stub.fetch(request);
  },
};
