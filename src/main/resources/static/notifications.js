const preferences = document.querySelector('#preferences');
if (preferences) {
    const refresh = () => {
        const selected = new Set(new FormData(preferences).getAll('categories'));
        let count = 0;
        for (const item of document.querySelectorAll('.examples [data-topics]')) {
            const matches = item.dataset.topics.split(',').some(topic => selected.has(topic));
            item.hidden = !matches;
            if (matches) count++;
        }
        document.querySelector('#matches').textContent = count;
        document.querySelector('#noMatches').hidden = count > 0;
    };
    preferences.addEventListener('change', refresh);
    window.addEventListener('pageshow', refresh);
}
