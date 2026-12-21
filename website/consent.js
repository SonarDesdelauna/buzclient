// Banner dei cookie: BuzClient non usa cookie di tracciamento né statistiche; la scelta resta solo in questo browser.
(() => {
	const KEY = "buzclient-cookie-choice";
	let saved = null;
	try {
		saved = localStorage.getItem(KEY);
	} catch {
		return;
	}
	const base = document.currentScript?.dataset.base ?? "";
	window.buzCookies = {
		choice: () => localStorage.getItem(KEY),
		reset: () => {
			localStorage.removeItem(KEY);
			show();
		},
	};
	function show() {
		if (document.getElementById("buz-consent")) return;
		const style = document.createElement("style");
		style.textContent = `#buz-consent{position:fixed;left:50%;bottom:20px;transform:translate(-50%,20px);opacity:0;z-index:1000;width:min(640px,calc(100% - 32px));
background:#1c130bf2;backdrop-filter:blur(14px);border:1px solid #ffd53d40;border-radius:20px;box-shadow:0 20px 60px #000a;padding:18px 20px;display:flex;gap:16px;align-items:center;
font:14px/1.5 Inter,system-ui,sans-serif;color:#fbf4ea;transition:opacity .3s,transform .3s}
#buz-consent.in{opacity:1;transform:translate(-50%,0)}
#buz-consent p{margin:0;flex:1;color:#e9dccb}
#buz-consent a{color:#ffd53d}
#buz-consent .b{display:flex;gap:8px;flex:none}
#buz-consent button{border-radius:999px;padding:9px 18px;font:600 14px Inter,system-ui,sans-serif;cursor:pointer;border:1px solid #ffffff2e;background:#ffffff0a;color:#fbf4ea}
#buz-consent button.ok{background:#fff7ec;color:#1b1209;border-color:transparent}
@media (max-width:560px){#buz-consent{flex-direction:column;align-items:stretch}#buz-consent .b button{flex:1}}`;
		document.head.append(style);
		const box = document.createElement("div");
		box.id = "buz-consent";
		box.setAttribute("role", "dialog");
		box.setAttribute("aria-label", "Cookies");
		box.innerHTML = `<p>🍪 This site doesn't track you: no analytics, no ads. It only remembers this choice in your browser. <a href="${base}cookies.html">Cookie policy</a></p>
<div class="b"><button type="button" data-v="declined">Decline</button><button type="button" class="ok" data-v="accepted">Accept</button></div>`;
		box.addEventListener("click", (e) => {
			const v = e.target.closest("button")?.dataset.v;
			if (!v) return;
			localStorage.setItem(KEY, v);
			box.classList.remove("in");
			setTimeout(() => box.remove(), 300);
			document.dispatchEvent(new CustomEvent("buz-cookie-choice", { detail: v }));
		});
		document.body.append(box);
		requestAnimationFrame(() => requestAnimationFrame(() => box.classList.add("in")));
	}
	if (!saved) {
		if (document.readyState === "loading") document.addEventListener("DOMContentLoaded", show);
		else show();
	}
})();
