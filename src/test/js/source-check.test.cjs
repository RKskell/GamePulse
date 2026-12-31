const test = require('node:test');
const assert = require('node:assert/strict');
const { readFileSync } = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

test('unchecked selection omits the date and restores it when returning to a saved result', () => {
    const script = readFileSync(path.join(__dirname, '../../main/resources/static/source-check.js'), 'utf8');
    const events = {};
    const listen = (name, fn) => { events[name] = fn; };
    const result = {value: 'UNCHECKED', addEventListener: listen};
    const date = {value: '2026-12-31'};
    const document = {
        querySelector: key => ({'#sourceCheck': result, '#checkedThrough': date})[key],
        querySelectorAll: () => []
    };
    vm.runInNewContext(script, {document, window: {addEventListener: listen}});
    assert.equal(date.disabled, true);
    result.value = 'UNREACHABLE';
    events.change();
    assert.equal(date.disabled, false);
    assert.equal(date.value, '2026-12-31');
    result.value = 'UNCHECKED';
    events.pageshow();
    assert.equal(date.disabled, true);
});
