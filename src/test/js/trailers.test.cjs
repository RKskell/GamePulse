// Run with node --test src/test/js/trailers.test.cjs, without reaching YouTube.
const test = require('node:test');
const assert = require('node:assert/strict');
const vm = require('node:vm');
const fs = require('node:fs');
const path = require('node:path');
const code = fs.readFileSync(path.join(__dirname, '../../main/resources/static/trailers.js'), 'utf8');

function gallery() {
    class Element {
        addEventListener(type, handler) { this[type + 'Handler'] = handler; }
        click() { this.clickHandler({preventDefault() {}}); }
        showModal() { this.open = true; }
        close() { this.open = false; this.closeHandler(); }
        replaceChildren(frame) { this.frame = frame; }
        contains(frame) { return this.frame === frame; }
        removeAttribute(name) { delete this[name]; }
        remove() {}
    }
    const elements = {};
    const clips = ['qZijew4BVvs', 'nSE38xjMLqE'].map(video => Object.assign(new Element(), {
        dataset: {video}, href: 'https://www.youtube.com/watch?v=' + video
    }));
    clips[0].dataset.channel = 'UCIf9gYpmmIJV7flBhUhuqYQ';
    const players = [];
    const window = {};
    const document = {
        querySelector: id => elements[id.slice(1)] ??= new Element(),
        querySelectorAll: () => clips,
        createElement: () => new Element(),
        head: {append(script) { elements.script = script; }}
    };
    vm.runInNewContext(code, {
        window, document, URLSearchParams, location: {origin: 'http://localhost:8080'},
        setTimeout(fn) { elements.timeout = fn; },
        clearTimeout() { elements.timeout = undefined; }
    });
    async function ready() {
        window.YT = {
            PlayerState: {PLAYING: 1},
            Player: class {
                constructor(frame, {events}) { this.events = events; players.push(this); }
                destroy() { this.destroyed = true; }
            }
        };
        window.onYouTubeIframeAPIReady();
        await Promise.resolve();
    }
    return {clips, players, ready, ui: elements};
}

test('reports playback restrictions and ignores stale callbacks on retry, navigation and close', async () => {
    const {clips, players, ready, ui} = gallery();
    assert.equal(ui.script, undefined);
    clips[0].click();
    await ready();
    const first = players[0].events;
    first.onReady();
    assert.equal(ui.timeout, undefined);
    first.onAutoplayBlocked();
    assert.match(ui.playbackStatus.textContent, /자동 재생/);
    first.onStateChange({data: 1});
    assert.equal(ui.playbackStatus.textContent, '');
    for (const [data, expected] of [[100, /비공개/], [101, /외부 재생/], [150, /외부 재생/], [153, /출처/], [5, /다시 시도/]]) {
        first.onError({data});
        assert.match(ui.playbackStatus.textContent, expected);
        assert.equal(ui.retryClip.hidden, false);
        assert.equal(ui.original.href, clips[0].href);
        assert.equal(ui.channel.href, 'https://www.youtube.com/channel/' + clips[0].dataset.channel);
    }
    ui.retryClip.click();
    await Promise.resolve();
    assert.ok(players[0].destroyed);
    assert.equal(ui.retryClip.hidden, true);
    assert.match(ui.screen.frame.src, /youtube-nocookie.com\/embed\/qZijew4BVvs/);
    ui.nextClip.click();
    await Promise.resolve();
    first.onError({data: 100});
    assert.equal(ui.playbackStatus.textContent, '');
    assert.equal(ui.original.href, clips[1].href);
    assert.ok(ui.channel.hidden);
    assert.equal(ui.channel.href, undefined);
    ui.closePlayer.click();
    players[2].events.onError({data: 101});
    assert.ok(players[2].destroyed);
    assert.equal(ui.screen.frame, undefined);
    assert.equal(ui.playbackStatus.textContent, '');
});

test('API failure keeps the iframe and original URL, retry tolerates a late response', async () => {
    const {clips, players, ready, ui} = gallery();
    clips[0].click();
    ui.script.onerror();
    await new Promise(resolve => setImmediate(resolve));
    assert.equal(ui.retryClip.hidden, false);
    assert.ok(ui.screen.frame);
    assert.equal(ui.original.href, clips[0].href);
    ui.retryClip.click();
    ui.nextClip.click();
    ui.timeout();
    assert.match(ui.playbackStatus.textContent, /확인할 수 없/);
    await ready();
    assert.equal(players.length, 1);
    players[0].events.onReady();
    assert.equal(ui.playbackStatus.textContent, '');
    assert.equal(ui.retryClip.hidden, true);
});
