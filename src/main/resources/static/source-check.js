const resultFilter = document.querySelector('#sourceCheck');
const throughFilter = document.querySelector('#checkedThrough');
if (resultFilter && throughFilter) {
    const syncDate = () => { throughFilter.disabled = resultFilter.value === 'UNCHECKED'; };
    resultFilter.addEventListener('change', syncDate);
    window.addEventListener('pageshow', syncDate);
    syncDate();
}

document.querySelectorAll('.source-check form').forEach(form => {
    form.addEventListener('submit', async event => {
        event.preventDefault();
        if (form.hasAttribute('aria-busy')) return;
        const clear = event.submitter?.classList.contains('clear-check');
        const url = new URL(form.action);
        url.searchParams.set('revision', form.elements.revision.value);
        if (!clear) url.searchParams.set('check', form.elements.check.value);
        const status = form.querySelector('[role="status"]');
        form.setAttribute('aria-busy', 'true');
        status.textContent = '저장 중…';
        try {
            const response = await fetch(url, {method: clear ? 'DELETE' : 'POST', mode: 'same-origin'});
            if (response.status === 409) {
                status.textContent = '공지 정보가 바뀌었습니다. 새로고침 후 원문을 다시 확인해 주세요.';
                return;
            }
            if (!response.ok) throw new Error();
            location.reload();
        } catch {
            status.textContent = '저장 결과를 확인할 수 없습니다. 새로고침해 기록을 확인해 주세요.';
        } finally {
            form.removeAttribute('aria-busy');
        }
    });
});
