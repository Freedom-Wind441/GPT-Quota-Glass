(function (requestId, slot) {
    "use strict";
    const readPage = __GEMINI_DOM_READER__;
    const finish = data => { window[slot] = Object.assign({requestId: requestId}, data); };
    finish({kind: "pending"});
    const originalRoute = location.pathname + location.search;
    const until = Date.now() + 15000;
    let originalAccount = "";
    (async function () {
        while (true) {
            if (location.pathname + location.search !== originalRoute)
                return finish({kind: "account_changed"});
            const result = readPage();
            if (result.account) {
                if (originalAccount && result.account !== originalAccount)
                    return finish({kind: "account_changed"});
                originalAccount = result.account;
            }
            if (!["pending", "identity", "auth"].includes(result.kind)) return finish(result);
            const numericWindows = (result.pools || []).filter(pool => pool.percentageUsed !== null);
            if (numericWindows.length === 2 ||
                (numericWindows.length === 1 && Date.now() >= until))
                return finish(Object.assign({}, result, {kind: "success"}));
            if (Date.now() >= until)
                return finish({kind: result.kind === "pending" ? "unsupported" : result.kind});
            await new Promise(resolve => setTimeout(resolve, 200));
        }
    }()).catch(() => finish({kind: "payload"}));
}(__GEMINI_REQUEST__, __GEMINI_SLOT__));
