// Reenviador de ¡A comer!: recibe un aviso ya cifrado y se lo pasa a Firebase (FCM)
// para que despierte a los teléfonos de la casa. No guarda nada y no puede leer los avisos.
//
// POST /send  {"topic": "<tema de la casa>", "data": "<mensaje cifrado>"}
// El secreto FCM_SA (la cuenta de servicio de Firebase) se carga con: npx wrangler secret put FCM_SA

const TOPIC = /^[A-Za-z0-9_-]{16,64}$/;
const MAX_DATA = 3000; // FCM acepta hasta 4 KB por mensaje

let cached = { token: null, exp: 0 };

export default {
  async fetch(req, env) {
    const url = new URL(req.url);
    if (req.method !== "POST" || url.pathname !== "/send") return new Response("¡A comer!", { status: 404 });

    const ip = req.headers.get("CF-Connecting-IP") || "?";
    if (env.LIMIT) {
      const { success } = await env.LIMIT.limit({ key: ip });
      if (!success) return new Response("demasiados avisos", { status: 429 });
    }

    let body;
    try { body = await req.json(); } catch { return new Response("json inválido", { status: 400 }); }
    const { topic, data } = body || {};
    const ttl = Math.min(Math.max(parseInt(body?.ttl) || 900, 60), 43200);
    if (typeof topic !== "string" || !TOPIC.test(topic)) return new Response("tema inválido", { status: 400 });
    if (typeof data !== "string" || data.length === 0 || data.length > MAX_DATA) return new Response("mensaje inválido", { status: 400 });

    try {
      const token = await accessToken(env);
      const r = await fetch(`https://fcm.googleapis.com/v1/projects/${env.FCM_PROJECT}/messages:send`, {
        method: "POST",
        headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json" },
        body: JSON.stringify({
          message: {
            topic,
            data: { m: data },
            android: { priority: "HIGH", ttl: `${ttl}s` },
          },
        }),
      });
      if (!r.ok) return new Response(`fcm ${r.status}`, { status: 502 });
      return new Response("ok");
    } catch (e) {
      return new Response("error", { status: 500 });
    }
  },
};

// Token de Google a partir de la cuenta de servicio (JWT firmado con RS256). Se reutiliza ~50 min.
async function accessToken(env) {
  const now = Math.floor(Date.now() / 1000);
  if (cached.token && cached.exp - 60 > now) return cached.token;
  const sa = JSON.parse(env.FCM_SA);
  const claims = {
    iss: sa.client_email,
    scope: "https://www.googleapis.com/auth/firebase.messaging",
    aud: "https://oauth2.googleapis.com/token",
    iat: now,
    exp: now + 3600,
  };
  const enc = (o) => b64url(new TextEncoder().encode(JSON.stringify(o)));
  const unsigned = `${enc({ alg: "RS256", typ: "JWT" })}.${enc(claims)}`;
  const key = await crypto.subtle.importKey(
    "pkcs8", pemToDer(sa.private_key), { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" }, false, ["sign"]
  );
  const sig = await crypto.subtle.sign("RSASSA-PKCS1-v1_5", key, new TextEncoder().encode(unsigned));
  const jwt = `${unsigned}.${b64url(new Uint8Array(sig))}`;
  const r = await fetch("https://oauth2.googleapis.com/token", {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: `grant_type=urn%3Aietf%3Aparams%3Aoauth%3Agrant-type%3Ajwt-bearer&assertion=${jwt}`,
  });
  if (!r.ok) throw new Error(`oauth ${r.status}`);
  const j = await r.json();
  cached = { token: j.access_token, exp: now + (j.expires_in || 3600) };
  return cached.token;
}

function pemToDer(pem) {
  const b = atob(pem.replace(/-----[^-]+-----/g, "").replace(/\s+/g, ""));
  return Uint8Array.from(b, (c) => c.charCodeAt(0)).buffer;
}

function b64url(bytes) {
  let s = "";
  for (const b of bytes) s += String.fromCharCode(b);
  return btoa(s).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}
