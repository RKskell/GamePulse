const player = document.querySelector('#player');
const links = Array.from(document.querySelectorAll('.clip'));
const screenArea = document.querySelector('#screen');
const prev = document.querySelector('#prevClip');
const next = document.querySelector('#nextClip');
const channel = document.querySelector('#channel');
const notice = document.querySelector('#playbackStatus');
const retry = document.querySelector('#retryClip');
let current = 0;
let api;
let activePlayer;
let readyTimer;

// Keep the standard iframe usable even when a browser blocks the optional event API.
function playerApi() {
    if (window.YT?.Player) return Promise.resolve(window.YT);
    if (!api) {
        api = new Promise((resolve, reject) => {
            window.onYouTubeIframeAPIReady = () => resolve(window.YT);
            const script = document.createElement('script');
            script.src = 'https://www.youtube.com/iframe_api';
            script.onerror = () => {
                api = undefined;
                script.remove();
                reject();
            };
            document.head.append(script);
        });
    }
    return api;
}

function messageFor(code) {
    switch (code) {
        case 100: return '삭제되었거나 비공개인 영상입니다. 다른 영상을 선택해 주세요.';
        case 101:
        case 150: return '게시자가 외부 재생을 제한했습니다. YouTube에서 열어 주세요.';
        case 153: return 'YouTube에서 재생 요청의 출처를 확인하지 못했습니다. YouTube에서 열어 주세요.';
        default: return '영상을 재생할 수 없습니다. 다시 시도하거나 YouTube에서 열어 주세요.';
    }
}

function statusMessage(text, canRetry = false) {
    clearTimeout(readyTimer);
    notice.textContent = text;
    retry.hidden = !canRetry;
}

function stop() {
    statusMessage('');
    activePlayer?.destroy();
    activePlayer = undefined;
    screenArea.replaceChildren();
}

function monitor(frame) {
    // An old frame can still report errors after the user has moved on.
    const isCurrent = () => player.open && screenArea.contains(frame);
    const unavailable = () => {
        if (isCurrent()) statusMessage('재생 상태를 확인할 수 없습니다. 영상이 열리지 않으면 YouTube에서 확인해 주세요.', true);
    };
    readyTimer = setTimeout(unavailable, 12000);
    playerApi().then(yt => {
        if (!isCurrent()) return;
        activePlayer = new yt.Player(frame, {
            events: {
                onReady() {
                    if (isCurrent()) statusMessage('');
                },
                onAutoplayBlocked() {
                    if (isCurrent()) statusMessage('자동 재생이 차단됐습니다. 영상의 재생 버튼을 눌러 주세요.');
                },
                onStateChange(event) {
                    if (isCurrent() && event.data === yt.PlayerState.PLAYING) statusMessage('');
                },
                onError(event) {
                    if (isCurrent()) statusMessage(messageFor(event.data), true);
                }
            }
        });
    }).catch(unavailable);
}

function play(index) {
    const link = links[index];
    const {video, title, game} = link.dataset;
    if (!/^[A-Za-z0-9_-]{11}$/.test(video)) return;
    stop();
    current = index;
    document.querySelector('#clipGame').textContent = game;
    document.querySelector('#clipTitle').textContent = title;
    document.querySelector('#original').href = link.href;
    channel.hidden = !/^UC[0-9A-Za-z_-]{22}$/.test(link.dataset.channel);
    if (channel.hidden) channel.removeAttribute('href');
    else channel.href = 'https://www.youtube.com/channel/' + link.dataset.channel;
    prev.disabled = index === 0;
    next.disabled = index === links.length - 1;
    const frame = document.createElement('iframe');
    frame.title = game + ' · ' + title;
    frame.allow = 'autoplay; encrypted-media; picture-in-picture; fullscreen';
    frame.allowFullscreen = true;
    frame.referrerPolicy = 'strict-origin-when-cross-origin';
    const params = new URLSearchParams({autoplay: 1, playsinline: 1, enablejsapi: 1, origin: location.origin});
    frame.src = 'https://www.youtube-nocookie.com/embed/' + video + '?' + params;
    screenArea.replaceChildren(frame);
    if (!player.open) player.showModal();
    monitor(frame);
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
    retry.addEventListener('click', () => play(current));
    document.querySelector('#closePlayer').addEventListener('click', () => player.close());
    player.addEventListener('close', () => {
        if (!player.open) stop();
    });
    player.addEventListener('click', event => {
        if (event.target === player) player.close();
    });
}
