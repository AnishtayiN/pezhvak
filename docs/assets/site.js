/* پژواک — Pezhvak launch site interactions */
(function () {
  "use strict";
  const $ = (s, r) => (r || document).querySelector(s);
  const $$ = (s, r) => Array.from((r || document).querySelectorAll(s));
  const html = document.documentElement;
  const reduced = matchMedia("(prefers-reduced-motion: reduce)").matches;

  /* ---------- language (Persian default, RTL) ---------- */
  const FA_DIGITS = "۰۱۲۳۴۵۶۷۸۹";
  const toFa = (s) => String(s).replace(/\d/g, (d) => FA_DIGITS[d]).replace(/\./g, "٫");
  function setLang(lang) {
    html.lang = lang;
    html.dir = lang === "fa" ? "rtl" : "ltr";
    $("#langToggle").textContent = lang === "fa" ? "EN" : "فا";
    try { localStorage.setItem("pezhvak-lang", lang); } catch (e) {}
    renderVersion();
    $$(".stat b[data-count]").forEach((b) => { b.textContent = fmtCount(+b.dataset.count, b.dataset.suffix || ""); });
  }
  function fmtCount(n, suffix) {
    const v = html.lang === "fa" ? toFa(Math.round(n)) : String(Math.round(n));
    return v + (suffix || "");
  }
  let savedLang = "fa";
  try { savedLang = localStorage.getItem("pezhvak-lang") || "fa"; } catch (e) {}
  $("#langToggle").addEventListener("click", () => setLang(html.lang === "fa" ? "en" : "fa"));

  /* ---------- theme (dark default + light option) ---------- */
  function setTheme(t) {
    html.dataset.theme = t;
    $(".t-sun").style.display = t === "dark" ? "" : "none";
    $(".t-moon").style.display = t === "dark" ? "none" : "";
    const meta = $('meta[name="theme-color"]');
    if (meta) meta.content = t === "dark" ? "#07080F" : "#F7F5FC";
    try { localStorage.setItem("pezhvak-theme", t); } catch (e) {}
  }
  let savedTheme = "dark";
  try { savedTheme = localStorage.getItem("pezhvak-theme") || "dark"; } catch (e) {}
  $("#themeToggle").addEventListener("click", () => setTheme(html.dataset.theme === "dark" ? "light" : "dark"));

  /* ---------- nav state ---------- */
  const nav = $("#nav");
  const onScrollNav = () => nav.classList.toggle("scrolled", scrollY > 24);
  addEventListener("scroll", onScrollNav, { passive: true });
  onScrollNav();

  /* ---------- scroll reveal ---------- */
  const io = new IntersectionObserver((entries) => {
    entries.forEach((en) => { if (en.isIntersecting) { en.target.classList.add("in"); io.unobserve(en.target); } });
  }, { threshold: 0.05, rootMargin: "0px 0px -4% 0px" });
  $$(".reveal").forEach((el) => io.observe(el));

  /* ---------- animated counters ---------- */
  const cio = new IntersectionObserver((entries) => {
    entries.forEach((en) => {
      if (!en.isIntersecting) return;
      cio.unobserve(en.target);
      const b = en.target, target = +b.dataset.count, suffix = b.dataset.suffix || "";
      if (reduced || target === 0) { b.textContent = fmtCount(target, suffix); return; }
      const t0 = performance.now(), dur = 1300;
      (function tick(t) {
        const p = Math.min(1, (t - t0) / dur), ease = 1 - Math.pow(1 - p, 3);
        b.textContent = fmtCount(target * ease, p === 1 ? suffix : "");
        if (p < 1) requestAnimationFrame(tick);
      })(t0);
    });
  }, { threshold: 0.5 });
  $$(".stat b[data-count]").forEach((b) => cio.observe(b));

  /* ---------- hover tilt on cards ---------- */
  if (!reduced && matchMedia("(pointer: fine)").matches) {
    $$(".tilt").forEach((card) => {
      card.addEventListener("pointermove", (e) => {
        const r = card.getBoundingClientRect();
        const x = (e.clientX - r.left) / r.width - 0.5;
        const y = (e.clientY - r.top) / r.height - 0.5;
        card.style.transform = `perspective(800px) rotateY(${x * 7}deg) rotateX(${-y * 7}deg) translateY(-4px)`;
      });
      card.addEventListener("pointerleave", () => { card.style.transform = ""; });
    });
  }

  /* ---------- gentle parallax on orbs ---------- */
  if (!reduced) {
    const orbs = $$(".orb");
    let ticking = false;
    addEventListener("scroll", () => {
      if (ticking) return;
      ticking = true;
      requestAnimationFrame(() => {
        orbs.forEach((o, i) => { o.style.marginTop = `${scrollY * (0.03 + i * 0.02)}px`; });
        ticking = false;
      });
    }, { passive: true });
  }

  /* ---------- deterministic waveform / EQ / chart bars ---------- */
  function seeded(seed) { let s = seed; return () => (s = (s * 16807) % 2147483647) / 2147483647; }
  $$(".np-wave").forEach((w) => {
    const n = +w.dataset.bars || 40, played = +w.dataset.played || 0, rnd = seeded(42 + n);
    for (let i = 0; i < n; i++) {
      const b = document.createElement("i");
      const h = 18 + Math.round(rnd() * 82);
      b.style.setProperty("--h", h);
      b.style.setProperty("--i", i % 12);
      if (i < played) b.classList.add("played");
      w.appendChild(b);
    }
  });
  $$(".m-eq-bar").forEach((w) => {
    const n = +w.dataset.eq || 10, rnd = seeded(7);
    for (let i = 0; i < n; i++) { const b = document.createElement("i"); b.style.setProperty("--h", 25 + Math.round(rnd() * 75)); b.style.setProperty("--i", i); w.appendChild(b); }
  });
  $$(".m-chart").forEach((w) => {
    const n = +w.dataset.chart || 14, rnd = seeded(11);
    for (let i = 0; i < n; i++) { const b = document.createElement("i"); b.style.setProperty("--h", 20 + Math.round(rnd() * 80)); w.appendChild(b); }
  });

  /* ---------- hero: synced lyrics demo + overlay toggle demo ---------- */
  const LINES = [
    "شب که می‌رسد، صدا می‌ماند",
    "پژواکِ تو در جانِ من است",
    "تا صبح با ما بخوان",
    "هر نت، پلی تا خاطره‌ها",
    "باران که می‌بارد، گوش کن",
  ];
  const phone = $("#heroPhone");
  if (phone && !reduced) {
    let idx = 1;
    setInterval(() => {
      idx = (idx + 1) % LINES.length;
      $("#lyPrev").textContent = LINES[(idx + LINES.length - 1) % LINES.length];
      $("#lyActive").textContent = LINES[idx];
      $("#lyNext").textContent = LINES[(idx + 1) % LINES.length];
    }, 2600);
    // show the overlay most of the time; briefly hide it to demo the quick toggle
    setInterval(() => {
      phone.classList.remove("lyrics-on");
      setTimeout(() => phone.classList.add("lyrics-on"), 3200);
    }, 14000);
  }

  /* ---------- gallery slider ---------- */
  const track = $("#galleryTrack");
  if (track) {
    const items = $$(".gallery-item", track);
    const dotsBox = $("#galDots");
    items.forEach((_, i) => {
      const d = document.createElement("i");
      d.addEventListener("click", () => scrollToItem(i));
      dotsBox.appendChild(d);
    });
    const dots = $$("i", dotsBox);
    const step = () => items[0].offsetWidth + 26;
    const rtl = () => html.dir === "rtl";
    function activeIndex() {
      const max = track.scrollWidth - track.clientWidth;
      const p = max > 0 ? Math.abs(track.scrollLeft) / max : 0;
      return Math.round(p * (items.length - 1));
    }
    function paint() { const a = activeIndex(); dots.forEach((d, i) => d.classList.toggle("on", i === a)); }
    function scrollToItem(i) {
      const max = track.scrollWidth - track.clientWidth;
      const target = (max * i) / (items.length - 1);
      track.scrollTo({ left: rtl() ? -target : target, behavior: reduced ? "auto" : "smooth" });
    }
    $("#galNext").addEventListener("click", () => scrollToItem(Math.min(items.length - 1, activeIndex() + 1)));
    $("#galPrev").addEventListener("click", () => scrollToItem(Math.max(0, activeIndex() - 1)));
    track.addEventListener("scroll", () => requestAnimationFrame(paint), { passive: true });
    paint();
  }

  /* ---------- latest release: always-newest download ---------- */
  const RELEASES_FALLBACK = "https://github.com/AnishtayiN/pezhvak/releases/latest";
  let relInfo = null;
  function renderVersion() {
    const fa = html.lang === "fa";
    const ver = relInfo ? relInfo.tag.replace(/^v/, "") : "6.2.0";
    const sizeMb = relInfo ? relInfo.sizeMb : null;
    $$(".ver-text").forEach((el) => {
      const useFa = el.closest(".l-fa") ? true : el.closest(".l-en") ? false : fa;
      el.textContent = useFa ? toFa(ver) : "v" + ver;
    });
    $$(".size-text").forEach((el) => {
      const useFa = el.closest(".l-fa") ? true : el.closest(".l-en") ? false : fa;
      if (sizeMb == null) { el.textContent = useFa ? "≈ ۳٫۴ MB" : "≈ 3.4 MB"; return; }
      const s = sizeMb.toFixed(1);
      el.textContent = useFa ? toFa(s) + " MB" : s + " MB";
    });
    if (relInfo && relInfo.url) $$(".dl-link").forEach((a) => { a.href = relInfo.url; });
    // Keep structured data in sync with the real latest release (never stale).
    if (relInfo) {
      const ld = document.getElementById("schema-graph");
      if (ld) {
        try {
          const g = JSON.parse(ld.textContent);
          const app = (g["@graph"] || []).find((n) => n["@type"] === "SoftwareApplication");
          if (app) {
            app.softwareVersion = relInfo.tag.replace(/^v/, "");
            app.downloadUrl = relInfo.url;
            app.installUrl = relInfo.url;
            if (relInfo.sizeMb != null) app.fileSize = relInfo.sizeMb.toFixed(1) + "MB";
            ld.textContent = JSON.stringify(g);
          }
        } catch (e) {}
      }
    }
  }
  async function loadRelease() {
    try {
      const cached = sessionStorage.getItem("pezhvak-release");
      if (cached) {
        const c = JSON.parse(cached);
        if (c.ts && Date.now() - c.ts < 3600000) { relInfo = c; renderVersion(); return; }
      }
    } catch (e) {}
    try {
      const res = await fetch("https://api.github.com/repos/AnishtayiN/pezhvak/releases/latest", { headers: { Accept: "application/vnd.github+json" } });
      if (!res.ok) throw new Error("http " + res.status);
      const data = await res.json();
      const apk = (data.assets || []).find((a) => /\.apk$/i.test(a.name));
      relInfo = {
        tag: data.tag_name || "v6.2.0",
        url: apk ? apk.browser_download_url : RELEASES_FALLBACK,
        sizeMb: apk ? apk.size / (1024 * 1024) : null,
        ts: Date.now(),
      };
      try { sessionStorage.setItem("pezhvak-release", JSON.stringify(relInfo)); } catch (e) {}
      renderVersion();
    } catch (e) {
      // graceful fallback: buttons already point at /releases/latest
      $$(".dl-link").forEach((a) => { a.href = RELEASES_FALLBACK; });
    }
  }

  /* ---------- init ---------- */
  setTheme(savedTheme);
  setLang(savedLang);
  loadRelease();
})();
