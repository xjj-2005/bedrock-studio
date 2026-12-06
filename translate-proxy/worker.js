/**
 * 百度通用翻译 · 极简代理（Cloudflare Worker；逻辑同构可迁 Vercel / 国内云函数）
 *
 * 密钥只存本侧环境变量，客户端 APK 不含 AppID / 密钥。
 *
 * 环境变量（Worker 控制台 → Settings → Variables，或 wrangler secret）：
 *   BAIDU_APPID  百度翻译开放平台 App ID
 *   BAIDU_KEY    百度翻译密钥
 *
 * 请求：
 *   POST JSON  { "q": "Founding Titan", "from": "en", "to": "zh" }
 *   兼容 GET    ?q=...&from=en&to=zh
 *
 * 返回：
 *   成功 { "code": 0, "data": "译文" }
 *   失败 { "code": 1, "msg": "错误原因" }
 */

const BAIDU_URL = "https://fanyi-api.baidu.com/api/trans/vip/translate";

/* ---- 内联纯 JS MD5（blueimp-md5，已对照 RFC 1321 向量校验；Worker 的 crypto.subtle 不含 MD5） ---- */
(function (global) {
  "use strict";
  function d(n, t) { var r = (65535 & n) + (65535 & t); return ((n >> 16) + (t >> 16) + (r >> 16) << 16) | 65535 & r; }
  function f(n, t, r, e, o, u) { return d((u = d(d(t, n), d(e, u))) << o | u >>> 32 - o, r); }
  function l(n, t, r, e, o, u, c) { return f(t & r | ~t & e, n, t, o, u, c); }
  function g(n, t, r, e, o, u, c) { return f(t & e | r & ~e, n, t, o, u, c); }
  function v(n, t, r, e, o, u, c) { return f(t ^ r ^ e, n, t, o, u, c); }
  function m(n, t, r, e, o, u, c) { return f(r ^ (t | ~e), n, t, o, u, c); }
  function c(n, t) {
    var r, e, o, u;
    n[t >> 5] |= 128 << t % 32; n[14 + (t + 64 >>> 9 << 4)] = t;
    for (var c1 = 1732584193, f1 = -271733879, i = -1732584194, a = 271733878, h = 0; h < n.length; h += 16)
      c1 = l(r = c1, e = f1, o = i, u = a, n[h], 7, -680876936), a = l(a, c1, f1, i, n[h + 1], 12, -389564586), i = l(i, a, c1, f1, n[h + 2], 17, 606105819), f1 = l(f1, i, a, c1, n[h + 3], 22, -1044525330),
      c1 = l(c1, f1, i, a, n[h + 4], 7, -176418897), a = l(a, c1, f1, i, n[h + 5], 12, 1200080426), i = l(i, a, c1, f1, n[h + 6], 17, -1473231341), f1 = l(f1, i, a, c1, n[h + 7], 22, -45705983),
      c1 = l(c1, f1, i, a, n[h + 8], 7, 1770035416), a = l(a, c1, f1, i, n[h + 9], 12, -1958414417), i = l(i, a, c1, f1, n[h + 10], 17, -42063), f1 = l(f1, i, a, c1, n[h + 11], 22, -1990404162),
      c1 = l(c1, f1, i, a, n[h + 12], 7, 1804603682), a = l(a, c1, f1, i, n[h + 13], 12, -40341101), i = l(i, a, c1, f1, n[h + 14], 17, -1502002290),
      c1 = g(c1, f1 = l(f1, i, a, c1, n[h + 15], 22, 1236535329), i, a, n[h + 1], 5, -165796510), a = g(a, c1, f1, i, n[h + 6], 9, -1069501632), i = g(i, a, c1, f1, n[h + 11], 14, 643717713), f1 = g(f1, i, a, c1, n[h], 20, -373897302),
      c1 = g(c1, f1, i, a, n[h + 5], 5, -701558691), a = g(a, c1, f1, i, n[h + 10], 9, 38016083), i = g(i, a, c1, f1, n[h + 15], 14, -660478335), f1 = g(f1, i, a, c1, n[h + 4], 20, -405537848),
      c1 = g(c1, f1, i, a, n[h + 9], 5, 568446438), a = g(a, c1, f1, i, n[h + 14], 9, -1019803690), i = g(i, a, c1, f1, n[h + 3], 14, -187363961), f1 = g(f1, i, a, c1, n[h + 8], 20, 1163531501),
      c1 = g(c1, f1, i, a, n[h + 13], 5, -1444681467), a = g(a, c1, f1, i, n[h + 2], 9, -51403784), i = g(i, a, c1, f1, n[h + 7], 14, 1735328473),
      c1 = v(c1, f1 = g(f1, i, a, c1, n[h + 12], 20, -1926607734), i, a, n[h + 5], 4, -378558), a = v(a, c1, f1, i, n[h + 8], 11, -2022574463), i = v(i, a, c1, f1, n[h + 11], 16, 1839030562), f1 = v(f1, i, a, c1, n[h + 14], 23, -35309556),
      c1 = v(c1, f1, i, a, n[h + 1], 4, -1530992060), a = v(a, c1, f1, i, n[h + 4], 11, 1272893353), i = v(i, a, c1, f1, n[h + 7], 16, -155497632), f1 = v(f1, i, a, c1, n[h + 10], 23, -1094730640),
      c1 = v(c1, f1, i, a, n[h + 13], 4, 681279174), a = v(a, c1, f1, i, n[h], 11, -358537222), i = v(i, a, c1, f1, n[h + 3], 16, -722521979), f1 = v(f1, i, a, c1, n[h + 6], 23, 76029189),
      c1 = v(c1, f1, i, a, n[h + 9], 4, -640364487), a = v(a, c1, f1, i, n[h + 12], 11, -421815835), i = v(i, a, c1, f1, n[h + 15], 16, 530742520),
      c1 = m(c1, f1 = v(f1, i, a, c1, n[h + 2], 23, -995338651), i, a, n[h], 6, -198630844), a = m(a, c1, f1, i, n[h + 7], 10, 1126891415), i = m(i, a, c1, f1, n[h + 14], 15, -1416354905), f1 = m(f1, i, a, c1, n[h + 5], 21, -57434055),
      c1 = m(c1, f1, i, a, n[h + 12], 6, 1700485571), a = m(a, c1, f1, i, n[h + 3], 10, -1894986606), i = m(i, a, c1, f1, n[h + 10], 15, -1051523), f1 = m(f1, i, a, c1, n[h + 1], 21, -2054922799),
      c1 = m(c1, f1, i, a, n[h + 8], 6, 1873313359), a = m(a, c1, f1, i, n[h + 15], 10, -30611744), i = m(i, a, c1, f1, n[h + 6], 15, -1560198380), f1 = m(f1, i, a, c1, n[h + 13], 21, 1309151649),
      c1 = m(c1, f1, i, a, n[h + 4], 6, -145523070), a = m(a, c1, f1, i, n[h + 11], 10, -1120210379), i = m(i, a, c1, f1, n[h + 2], 15, 718787259), f1 = m(f1, i, a, c1, n[h + 9], 21, -343485551),
      c1 = d(c1, r), f1 = d(f1, e), i = d(i, o), a = d(a, u);
    return [c1, f1, i, a];
  }
  function i2(n) { for (var t = "", r = 32 * n.length, e = 0; e < r; e += 8) t += String.fromCharCode(n[e >> 5] >>> e % 32 & 255); return t; }
  function a2(n) { var t = []; for (t[(n.length >> 2) - 1] = void 0, e = 0; e < t.length; e += 1) t[e] = 0; for (var r = 8 * n.length, e = 0; e < r; e += 8) t[e >> 5] |= (255 & n.charCodeAt(e / 8)) << e % 32; return t; }
  function e2(n) { for (var t, r = "0123456789abcdef", e = "", o = 0; o < n.length; o += 1) t = n.charCodeAt(o), e += r.charAt(t >>> 4 & 15) + r.charAt(15 & t); return e; }
  function r2(n) { return unescape(encodeURIComponent(n)); }
  function o2(n) { return i2(c(a2(n = r2(n)), 8 * n.length)); }
  function t(n) { return e2(o2(n)); }
  global.md5Hex = t;
})(globalThis);

/* ---- 代理逻辑 ---- */

function json(body, cors, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "Content-Type": "application/json; charset=utf-8", ...cors },
  });
}

async function handle(request, env) {
  const cors = {
    "Access-Control-Allow-Origin": "*",
    "Access-Control-Allow-Methods": "POST, GET, OPTIONS",
    "Access-Control-Allow-Headers": "Content-Type",
  };
  if (request.method === "OPTIONS") return new Response(null, { headers: cors });

  const appid = (env.BAIDU_APPID || "").trim();
  const key = (env.BAIDU_KEY || "").trim();
  if (!appid || !key) return json({ code: 1, msg: "代理未配置百度凭证" }, cors, 500);

  let q = "", from = "en", to = "zh";
  try {
    if (request.method === "POST") {
      const j = await request.json();
      q = String(j.q == null ? "" : j.q);
      from = j.from || "en";
      to = j.to || "zh";
    } else {
      const u = new URL(request.url);
      q = u.searchParams.get("q") || "";
      from = u.searchParams.get("from") || "en";
      to = u.searchParams.get("to") || "zh";
    }
  } catch (e) {
    return json({ code: 1, msg: "请求格式错误" }, cors, 400);
  }

  if (!q.trim()) return json({ code: 1, msg: "空文本" }, cors, 400);
  if (q.length > 6000) return json({ code: 1, msg: "文本过长" }, cors, 400);

  // 签名：MD5(appid + q + salt + key)，32 位小写；签名前 q 不做 URL encode，发送时才编码
  const salt = String(Math.floor(Math.random() * 1e9) + 1);
  const sign = globalThis.md5Hex(appid + q + salt + key);
  const form = new URLSearchParams({ q, from, to, appid, salt, sign }).toString();

  try {
    const r = await fetch(BAIDU_URL, {
      method: "POST",
      headers: { "Content-Type": "application/x-www-form-urlencoded" },
      body: form,
    });
    const bj = await r.json();
    if (bj.error_code) {
      return json({ code: 1, msg: "百度 " + bj.error_code + " " + (bj.error_msg || "") }, cors, 502);
    }
    const dst = (bj.trans_result || []).map(x => x.dst).join("\n");
    return json({ code: 0, data: dst }, cors);
  } catch (e) {
    return json({ code: 1, msg: "代理请求失败：" + e.message }, cors, 502);
  }
}

export default { fetch: handle };
