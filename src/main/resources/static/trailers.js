const player = document.querySelector('#player');
const links = Array.from(document.querySelectorAll('.clip'));
const screenArea = document.querySelector('#screen');
const prev = document.querySelector('#prevClip');
const next = document.querySelector('#nextClip');
let current = 0;

function play(index) {
    const link = links[index];
    const {video, title, game} = link.dataset;
    if (!/^[A-Za-z0-9_-]{11}$/.test(video)) return;
    current = index;
    document.querySelector('#clipGame').textContent = game;
    document.querySelector('#clipTitle').textContent = title;
    document.querySelector('#original').href = link.href;
    prev.disabled = index === 0;
    next.disabled = index === links.length - 1;
    const frame = document.createElement('iframe');
    frame.title = game + ' · ' + title;
    frame.allow = 'autoplay; encrypted-media; picture-in-picture; fullscreen';
    frame.allowFullscreen = true;
    frame.referrerPolicy = 'strict-origin-when-cross-origin';
    frame.src = 'https://www.youtube-nocookie.com/embed/' + video + '?autoplay=1&playsinline=1';
    screenArea.replaceChildren(frame);
    if (!player.open) player.showModal();
}

if (typeof player.showModal === 'function') {
    links.forEach((link, index) => {
        link.addEventListener('click', event => {
            if (event.ctrlKey || event.metaKey || event.shiftKey || event.altKey) return;
            event.preventDefault();
            play(index);
        });
    });
    prev.addEventListener('click', () => play(current - 1));
    next.addEventListener('click', () => play(current + 1));
    document.querySelector('#closePlayer').addEventListener('click', () => player.close());
    player.addEventListener('close', () => screenArea.replaceChildren());
    player.addEventListener('click', event => {
        if (event.target === player) player.close();
    });
}
