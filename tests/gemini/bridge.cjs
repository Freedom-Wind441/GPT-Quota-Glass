const fs = require('node:fs');
const vm = require('node:vm');
const assert = require('node:assert/strict');

const reader = fs.readFileSync('assets/gemini-dom.js', 'utf8');
const source = fs.readFileSync('assets/gemini-usage.js', 'utf8')
    .replace('__GEMINI_DOM_READER__', reader)
    .replace('__GEMINI_REQUEST__', JSON.stringify('request-1'))
    .replace('__GEMINI_SLOT__', JSON.stringify('__fixture'));

function element(fields = {}) {
    return {getClientRects: () => [{}], ...fields};
}

function list(options, elapsed) {
    const loading = elapsed < 500;
    let current = options.localNumbers ? '已使用 24,5 %' : '已使用 ' + (options.zero ? '0' : '24') + '%';
    let weekly = options.localNumbers ? '已使用 ２％' : '已使用 2%';
    if (options.missing || (options.delayedAmounts && loading)) current = '';
    if (options.noAmounts || (options.delayedAmounts && loading)) weekly = '';
    if (options.noAmounts) current = '';
    if (options.badPercent) current = '已使用 124%';
    if (options.duplicate) current += '\n已使用 50%';
    const short = element({tagName: 'LI', innerText: '当前用量\ninfo\n' + current + '\n重置时间：15:15'});
    const week = element({tagName: 'LI', innerText: '每周限额\n重置时间：11月13日15:15\n' + weekly});
    const children = options.delayedWeekly && loading ? [short] : [short, week];
    if (options.duplicateWindow) children.push(short);
    return element({children});
}

async function run(options = {}) {
    let elapsed = 0;
    const timers = [];
    const window = {};
    const location = new URL(options.url || 'https://gemini.google.com/usage');
    function account(email, hidden = false) {
        return element({
            href: 'https://accounts.google.com/SignOutOptions?continue=https://gemini.google.com',
            getAttribute: name => name === 'aria-label' ? 'Google 账号：Example（' + email + '）' : null,
            getClientRects: () => hidden ? [] : [{}],
        });
    }
    const document = {querySelectorAll(selector) {
        if (selector === 'a[href]') {
            if (options.signIn) return [element({href: 'https://accounts.google.com/ServiceLogin?continue=fixture'})];
            if (options.noIdentity || (options.loseIdentity && elapsed > 0)) return [];
            const email = options.switchAccount && elapsed > 0 ? 'other@example.test' : 'person@example.test';
            const links = [account(email, options.hiddenIdentity)];
            if (options.duplicateIdentity) links.push(account(email.toUpperCase()));
            if (options.conflictingIdentity) links.push(account('second@example.test', true));
            return links;
        }
        if (selector === 'ul[aria-label]') {
            if (options.signIn || options.unsupported || (options.loading && elapsed < 500)) return [];
            if (options.ambiguous) return [list(options, elapsed), list(options, elapsed)];
            return [list(options, elapsed)];
        }
        throw new Error('Unexpected DOM selector ' + selector);
    }};
    vm.runInNewContext(source, {
        window, location, document, Date: {now: () => elapsed},
        setTimeout(callback, ms) { timers.push({callback, ms}); },
    });
    while (timers.length) {
        const {callback, ms} = timers.shift();
        elapsed += ms;
        assert.ok(elapsed <= 15000, 'read exceeded its deadline');
        if (options.switchRoute) location.search = '?authuser=1';
        callback();
        await new Promise(setImmediate);
    }
    return {elapsed, result: JSON.parse(JSON.stringify(window.__fixture))};
}

async function main() {
    let checks = 0;
    async function expect(name, options, kind, elapsed, amounts) {
        const observed = await run(options);
        assert.equal(observed.result.kind, kind, name);
        assert.equal(observed.elapsed, elapsed, name);
        assert.deepEqual(observed.result.pools?.map(pool => pool.percentageUsed), amounts, name);
        checks++;
        return observed.result;
    }

    const control = await expect('both values and reset labels', {}, 'success', 0, [0.24, 0.02]);
    assert.equal(control.account, 'person@example.test');
    assert.equal(control.pools[0].resetLabel, '15:15');
    assert.equal(control.pools[1].resetLabel, '11月13日15:15');
    await expect('true zero', {zero: true}, 'success', 0, [0, 0.02]);
    await expect('locale formatting', {localNumbers: true}, 'success', 0, [0.245, 0.02]);
    await expect('initially missing page', {loading: true}, 'success', 600, [0.24, 0.02]);
    await expect('wait for both numbers', {delayedAmounts: true, zero: true}, 'success', 600, [0, 0.02]);
    await expect('wait for weekly card', {delayedWeekly: true, zero: true}, 'success', 600, [0, 0.02]);
    await expect('bounded partial with unknown short window', {missing: true}, 'success', 15000, [null, 0.02]);
    await expect('empty cards stay unreadable', {noAmounts: true}, 'unsupported', 15000);
    await expect('no cards for known account', {unsupported: true}, 'unsupported', 15000);
    await expect('hidden account entry', {hiddenIdentity: true}, 'success', 0, [0.24, 0.02]);
    await expect('duplicate entry for the same account', {duplicateIdentity: true}, 'success', 0, [0.24, 0.02]);
    await expect('conflicting account entries', {conflictingIdentity: true}, 'identity', 15000);
    await expect('missing identity', {noIdentity: true}, 'identity', 15000);
    await expect('explicit sign-in offer', {signIn: true}, 'auth', 15000);
    await expect('account switch', {loading: true, switchAccount: true}, 'account_changed', 200);
    await expect('route switch', {loading: true, switchRoute: true}, 'account_changed', 200);
    await expect('late loss of identity discards partial', {missing: true, loseIdentity: true}, 'identity', 15000);
    await expect('repeated amount', {duplicate: true}, 'payload', 0);
    await expect('repeated window', {duplicateWindow: true}, 'payload', 0);
    await expect('ambiguous source', {ambiguous: true}, 'payload', 0);
    await expect('out of range', {badPercent: true}, 'payload', 0);
    await expect('foreign origin', {url: 'https://accounts.google.com/'}, 'origin', 0);
    await expect('other Gemini route', {url: 'https://gemini.google.com/app'}, 'route', 0);
    await expect('account-scoped usage route', {url: 'https://gemini.google.com/u/1/usage/'}, 'success', 0, [0.24, 0.02]);
    console.log('PASS ' + checks + ' production Gemini DOM and bridge scenarios');
}

main().catch(error => { console.error(error); process.exitCode = 1; });
