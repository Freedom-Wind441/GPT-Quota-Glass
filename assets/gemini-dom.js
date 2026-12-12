(function (pageLocation) {
    "use strict";
    const context = pageLocation || location;
    if (context.origin !== "https://gemini.google.com") return {kind: "origin"};
    if (!/^\/(?:u\/\d+\/)?usage\/?$/.test(context.pathname)) return {kind: "route"};
    const visible = element => element.getClientRects().length > 0;
    const links = Array.from(document.querySelectorAll("a[href]"));
    const accountLinks = links.filter(element =>
        /^https:\/\/accounts\.google\.com\/SignOutOptions\/?(?:[?#]|$)/.test(element.href));
    const accounts = new Set();
    for (const link of accountLinks) {
        const label = link.getAttribute("aria-label") || "";
        const match = label.match(/[（(]([^()（）\s@]+@[^()（）\s@]+)[）)]/);
        if (match) accounts.add(match[1].toLowerCase());
    }
    if (accounts.size !== 1) {
        const signIn = !accountLinks.length && links.some(element => visible(element) &&
            /^https:\/\/accounts\.google\.com\/(?:ServiceLogin|(?:v3\/)?signin)(?:[/#?]|$)/i.test(element.href));
        return {kind: signIn ? "auth" : "identity"};
    }
    const [account] = accounts;
    const candidates = [];
    for (const list of document.querySelectorAll("ul[aria-label]")) {
        if (!visible(list)) continue;
        const pools = [];
        for (const item of Array.from(list.children)) {
            if (item.tagName !== "LI" || !visible(item)) continue;
            const lines = item.innerText.split(/\r?\n/).map(line => line.trim()).filter(Boolean);
            let poolType;
            if (lines.includes("当前用量") || lines.some(line => /^Current usage$/i.test(line)))
                poolType = "GXU_FIVE_HOURLY";
            else if (lines.includes("每周限额") || lines.some(line => /^Weekly limit$/i.test(line)))
                poolType = "GXU_WEEKLY";
            else continue;
            const amounts = lines.map(line => line.normalize("NFKC")
                .match(/^(?:已使用\s*)?(\d+(?:[.,]\d+)?)\s*%\s*(?:used)?$/i)).filter(Boolean);
            if (amounts.length > 1) return {kind: "payload"};
            const amount = amounts.length ? Number(amounts[0][1].replace(",", ".")) : null;
            if (amount !== null && (!Number.isFinite(amount) || amount > 100)) return {kind: "payload"};
            const resets = lines.map(line => line.match(/^(?:重置时间[：:]|Resets(?: at| on| in)?[:：]?)\s*(.+)$/i)).filter(Boolean);
            if (resets.length > 1) return {kind: "payload"};
            pools.push({poolType: poolType,
                percentageUsed: amount === null ? null : amount / 100,
                resetLabel: resets.length ? resets[0][1] : ""});
        }
        if (pools.length) candidates.push(pools);
    }
    if (candidates.length === 0) return {kind: "pending", account};
    if (candidates.length !== 1) return {kind: "payload"};
    const pools = candidates[0];
    if (new Set(pools.map(pool => pool.poolType)).size !== pools.length) return {kind: "payload"};
    return {kind: "pending", account, tier: "", pools};
})
