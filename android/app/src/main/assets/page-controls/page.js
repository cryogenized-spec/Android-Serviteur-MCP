// Content script: operates on the current top-level document only.
// No network requests, credential collection, arbitrary script execution or background export.
(() => {
  if (window.top !== window || location.protocol !== "https:") return;
  let port = null;
  let boundUrl = location.href;
  // Same-document navigation does not reload content scripts. Re-establish
  // the native port so its sender URL reflects the new visible location.
  function reconnect() {
    const previous = port;
    port = null;
    if (previous) try { previous.disconnect(); } catch (_) {}
    elements.clear();
    generation = "";
    boundUrl = location.href;
    const current = browser.runtime.connectNative("serviteurPage");
    port = current;
    current.onMessage.addListener(message => handleMessage(current, message));
  }
  function refreshUrl() {
    if (location.href !== boundUrl) reconnect();
  }
  addEventListener("hashchange", refreshUrl);
  addEventListener("popstate", refreshUrl);
  // pushState/replaceState have no native navigation event.
  setInterval(refreshUrl, 400);
  let elements = new Map();
  let generation = "";
  const norm = (s, n = 180) => String(s || "").replace(/\s+/g, " ").trim().slice(0, n);
  function visible(e) {
    if (!e.isConnected || e.closest("[hidden],[inert],[aria-hidden=true]")) return false;
    const r = e.getBoundingClientRect(), style = getComputedStyle(e);
    if (r.width <= 0 || r.height <= 0 || r.bottom <= 0 || r.right <= 0 || r.top >= innerHeight || r.left >= innerWidth || style.visibility !== "visible" || style.display === "none") return false;
    const x = Math.max(0, Math.min(innerWidth-1, (Math.max(0,r.left)+Math.min(innerWidth,r.right))/2));
    const y = Math.max(0, Math.min(innerHeight-1, (Math.max(0,r.top)+Math.min(innerHeight,r.bottom))/2));
    const hit = document.elementFromPoint(x,y);
    return !!hit && (hit === e || e.contains(hit));
  }
  const editable = e => e instanceof HTMLTextAreaElement || (e instanceof HTMLInputElement && ["text","search","email","url","tel","number"].includes(e.type));
  const sensitive = e => e instanceof HTMLInputElement && (["password","hidden","file"].includes(e.type) || /password|one-time-code|cc-|current-password|new-password/i.test(e.autocomplete || "") || /password|passcode|otp|token|secret|credential|security.code/i.test((e.name || "")+" "+(e.id || "")));
  const label = e => norm(e.getAttribute("aria-label") || Array.from(e.labels || []).map(l=>l.innerText).join(" ") || e.getAttribute("placeholder") || e.innerText || e.getAttribute("title") || "");
  const clickable = e => (e instanceof HTMLAnchorElement && e.hasAttribute("href")) || e instanceof HTMLButtonElement || (e instanceof HTMLInputElement && ["button","submit","checkbox","radio"].includes(e.type)) || ["button","link"].includes(e.getAttribute("role"));
  function inspect() {
    elements = new Map();
    generation = crypto.randomUUID();
    const items = [];
    for (const e of document.querySelectorAll("a[href],button,input,textarea,[role=button],[role=link]")) {
      if (items.length >= 120) break;
      if (!visible(e) || sensitive(e) || e.disabled || (!editable(e) && !clickable(e))) continue;
      const id = String(items.length+1);
      elements.set(id,e);
      items.push({id,tag:e.tagName.toLowerCase(),role:e.getAttribute("role") || null,label:label(e),canClick:clickable(e),canFill:editable(e)&&!e.readOnly});
    }
    // Expose headings and interactive labels, not form values or hidden DOM.
    const headings = Array.from(document.querySelectorAll("h1,h2,h3")).filter(visible).slice(0,30).map(e=>norm(e.innerText));
    return {generation,headings,items,viewport:{width:innerWidth,height:innerHeight}};
  }
  function handleMessage(current, m) {
    if (port !== current || location.href !== boundUrl) return;
    if (!m || typeof m.id !== "string") return;
    try {
      if (m.url !== location.href || document.visibilityState !== "visible") throw Error("Page changed or hidden");
      let result;
      if (m.tool === "browser_inspect") result = inspect();
      else {
        if (m.generation !== generation) throw Error("Inspect the page again");
        const e = elements.get(m.elementId);
        if (!e || !visible(e) || sensitive(e) || e.disabled) throw Error("Element changed or unavailable");
        if (m.tool === "browser_click" && clickable(e)) { e.click(); result = {accepted:true}; }
        else if (m.tool === "browser_fill" && editable(e) && !e.readOnly && typeof m.text === "string" && m.text.length <= 4096) {
          e.focus();
          const proto = e instanceof HTMLTextAreaElement ? HTMLTextAreaElement.prototype : HTMLInputElement.prototype;
          Object.getOwnPropertyDescriptor(proto,"value").set.call(e,m.text);
          e.dispatchEvent(new Event("input",{bubbles:true}));
          e.dispatchEvent(new Event("change",{bubbles:true}));
          result = {accepted:true};
        } else throw Error("Unsupported element action");
        elements.clear(); generation = "";
      }
      current.postMessage({id:m.id,result});
    } catch (_) { current.postMessage({id:m.id,error:"Page or element unavailable; inspect again"}); }
  }
  reconnect();
})();
