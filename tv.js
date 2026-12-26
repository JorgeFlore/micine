// Modo TV de Mi Cine: se activa solo dentro de la app "Mi Cine TV" (Android TV).
// Navegación con las flechas del control remoto, foco visible y reproductor
// manejable con OK / izquierda / derecha / atrás.
(() => {
  if (!/MiCineTV/.test(navigator.userAgent)) return;
  const $ = s => document.querySelector(s);
  document.body.classList.add("tv");

  const css = document.createElement("style");
  css.textContent = `
    .tv{cursor:none}
    .tv :focus{outline:4px solid var(--acc);outline-offset:3px}
    .tv .card:focus{outline:4px solid #fff;transform:scale(1.07);z-index:2;box-shadow:0 10px 30px #000a}
    .tv .card{transition:transform .12s}
    .tv .arr,.tv #btnInstall{display:none!important}
    .tv .row{scroll-behavior:smooth}
    #tvOsd{position:fixed;left:0;right:0;bottom:0;z-index:30;padding:28px 48px 36px;
      background:linear-gradient(transparent,#000d);color:#fff;font-size:22px;display:none}
    #tvOsd.on{display:block}
    #tvOsd .bar{height:6px;background:#fff3;border-radius:3px;margin:14px 0 10px;overflow:hidden}
    #tvOsd .fill{height:100%;background:var(--acc);width:0}
    #tvOsd .row2{display:flex;justify-content:space-between;color:#ccc;font-size:18px}
  `;
  document.head.appendChild(css);

  // ---------- Elementos que se pueden enfocar ----------
  const FOCUSABLE = "button:not([disabled]):not([hidden]), input, select, textarea, a[href], .card, .sr, [tabindex]";
  const visible = el => {
    if (el.closest("[hidden]")) return false;
    const r = el.getBoundingClientRect();
    if (!r.width || !r.height) return false;
    const st = getComputedStyle(el);
    return st.visibility !== "hidden" && st.display !== "none";
  };
  // El contenedor activo: modal abierto > reproductor > página
  const scope = () => ($("#info.on") || document);
  const candidates = () => [...scope().querySelectorAll(FOCUSABLE)].filter(visible);

  // Las tarjetas son <div>: las hacemos enfocables
  const mark = () => document.querySelectorAll(".card, .sr").forEach(c => { if (!c.hasAttribute("tabindex")) c.tabIndex = 0; });
  // Recordar la última tarjeta para volver a ella al cerrar la ficha
  let lastCard = null;
  addEventListener("focusin", e => { if (e.target.matches?.(".card")) lastCard = e.target; });
  new MutationObserver(() => {
    mark();
    const a = document.activeElement;
    // Se cerró la ficha: volver a la película donde estabas
    if (!$("#info.on") && a && a.closest?.("#info")) {
      if (lastCard && document.contains(lastCard) && visible(lastCard)) return focusEl(lastCard);
      return focusFirst();
    }
    // Se abrió una ficha o el foco quedó en algo que ya no existe: enfocar algo útil
    if (!a || a === document.body || !document.contains(a) || !scope().contains(a)) focusFirst();
  }).observe(document.body, { childList: true, subtree: true, attributes: true, attributeFilter: ["class", "hidden"] });

  function focusFirst(){
    const pref = $("#info.on .pri") || $("#hPlay") || $("form.login input") || candidates().find(e => e.matches(".card")) || candidates()[0];
    if (pref) focusEl(pref);
  }
  function focusEl(el){
    el.focus({ preventScroll: true });
    el.scrollIntoView({ block: "center", inline: "center", behavior: "smooth" });
  }

  // ---------- Navegación espacial ----------
  function move(dir){
    const cur = document.activeElement;
    const list = candidates();
    if (!cur || cur === document.body || !list.includes(cur)) return focusFirst();
    const a = cur.getBoundingClientRect();
    const ax = a.left + a.width / 2, ay = a.top + a.height / 2;
    let best = null, bestScore = Infinity;
    for (const el of list) {
      if (el === cur) continue;
      const b = el.getBoundingClientRect();
      const bx = b.left + b.width / 2, by = b.top + b.height / 2;
      const dx = bx - ax, dy = by - ay;
      let main, side;
      // Las filas de capítulos son anchas: hacia arriba/abajo importa más la cercanía que el centro
      const wide = cur.matches(".ep") || el.matches(".ep");
      if (dir === "right") { if (b.left < a.right - 4) continue; main = dx; side = Math.abs(dy); }
      if (dir === "left")  { if (b.right > a.left + 4) continue; main = -dx; side = Math.abs(dy); }
      if (dir === "down")  { if (b.top < a.bottom - 4) continue; main = dy; side = Math.abs(dx); }
      if (dir === "up")    { if (b.bottom > a.top + 4) continue; main = -dy; side = Math.abs(dx); }
      if (wide && (dir === "up" || dir === "down")) side = Math.max(0, b.left - a.right, a.left - b.right) + side * 0.04;
      const score = main + side * 2.5;
      if (score < bestScore) { bestScore = score; best = el; }
    }
    if (best) focusEl(best);
  }

  // ---------- Reproductor ----------
  const osd = document.createElement("div");
  osd.id = "tvOsd";
  osd.innerHTML = `<div class="t"></div><div class="bar"><div class="fill"></div></div>
    <div class="row2"><span class="cur"></span><span>◀ 10 s · OK pausa · 30 s ▶</span><span class="dur"></span></div>`;
  document.body.appendChild(osd);
  let osdTimer = null;
  const fmt = s => { s = Math.max(0, Math.floor(s || 0)); const h = Math.floor(s / 3600), m = Math.floor(s % 3600 / 60), x = s % 60;
    return (h ? h + ":" + String(m).padStart(2, "0") : m) + ":" + String(x).padStart(2, "0"); };
  const video = () => $("#player.on #stage video");
  function showOsd(keep){
    const v = video(); if (!v) return;
    osd.querySelector(".t").textContent = ($("#ptitle")?.textContent || "") + (v.paused ? "  ⏸" : "");
    osd.querySelector(".fill").style.width = (v.duration ? v.currentTime / v.duration * 100 : 0) + "%";
    osd.querySelector(".cur").textContent = fmt(v.currentTime);
    osd.querySelector(".dur").textContent = fmt(v.duration);
    osd.classList.add("on");
    clearTimeout(osdTimer);
    if (!keep && !v.paused) osdTimer = setTimeout(() => osd.classList.remove("on"), 3000);
  }
  // Sin controles del navegador (no se manejan bien con el control remoto)
  new MutationObserver(() => {
    const v = $("#stage video");
    if (v && v.controls) {
      v.controls = false;
      v.addEventListener("play", () => showOsd());
      v.addEventListener("pause", () => showOsd(true));
      v.addEventListener("timeupdate", () => { if (osd.classList.contains("on")) showOsd(true); });
    }
    if (!$("#player.on")) osd.classList.remove("on");
  }).observe(document.body, { childList: true, subtree: true });

  function playerKey(k){
    // Aviso de "siguiente capítulo"
    const nx = $("#nextUp");
    if (nx) {
      const bs = [...nx.querySelectorAll("button")], i = Math.max(0, bs.indexOf(document.activeElement));
      if (k === "Enter" || k === " " || k === "MediaPlayPause") bs[i].click();
      else if (k === "ArrowLeft") bs[0].focus();
      else if (k === "ArrowRight") bs[bs.length - 1].focus();
      else return false;
      return true;
    }
    const v = video(); if (!v) return false;
    if (k === "MediaTrackNext") { const b = $("#btnNext"); if (b && !b.hidden) b.click(); return true; }
    if (k === "Enter" || k === " " || k === "MediaPlayPause") v.paused ? v.play() : v.pause();
    else if (k === "MediaPlay") v.play();
    else if (k === "MediaPause") v.pause();
    else if (k === "ArrowLeft" || k === "MediaRewind") v.currentTime = Math.max(0, v.currentTime - 10);
    else if (k === "ArrowRight" || k === "MediaFastForward") v.currentTime = Math.min(v.duration || 1e9, v.currentTime + 30);
    else if (k === "ArrowUp" || k === "ArrowDown") { /* solo mostrar info */ }
    else return false;
    showOsd();
    return true;
  }

  // ---------- Botón "Atrás" (lo llama la app Android) ----------
  // Devuelve true si la página lo manejó; false = la app se cierra.
  window.tvBack = () => {
    if ($("#player.on")) { $("#btnBack")?.click(); setTimeout(focusFirst, 100); return true; }
    if ($("#info.on")) { $("#iClose") ? $("#iClose").click() : $("#info").classList.remove("on"); setTimeout(focusFirst, 50); return true; }
    const q = $("#q");
    if (q && q.value) { q.value = ""; q.dispatchEvent(new Event("input")); focusFirst(); return true; }
    const a = document.activeElement;
    if (a && a.matches(".card") && window.scrollY > 200) { window.scrollTo({ top: 0, behavior: "smooth" }); focusFirst(); return true; }
    return false;
  };

  // ---------- Teclas ----------
  const DIRS = { ArrowUp: "up", ArrowDown: "down", ArrowLeft: "left", ArrowRight: "right" };
  addEventListener("keydown", e => {
    if ($("#player.on")) { if (playerKey(e.key)) e.preventDefault(); return; }
    const a = document.activeElement;
    const typing = a && a.matches("input, textarea") && !/^(button|submit|checkbox|radio|range)$/.test(a.type);
    if (DIRS[e.key]) {
      // En un campo de texto, izquierda/derecha mueven el cursor
      if (typing && (e.key === "ArrowLeft" || e.key === "ArrowRight") && a.value) return;
      e.preventDefault();
      move(DIRS[e.key]);
    } else if (e.key === "Enter" && a && a.matches(".card, .sr")) {
      e.preventDefault(); a.click();
    }
  }, true);

  addEventListener("load", () => setTimeout(() => { mark(); focusFirst(); }, 300));
})();
