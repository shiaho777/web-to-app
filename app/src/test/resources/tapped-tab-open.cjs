const assert = require("node:assert/strict");
const fs = require("node:fs");
const vm = require("node:vm");

const listeners = new Map();
const window = { addEventListener: (name, listener) => listeners.set(name, listener) };
window.top = window;
const location = new URL("http://nas.local:3002/");
const navigator = { userActivation: { isActive: true } };
const realm = vm.createContext({ window, location, document: { baseURI: location.href }, navigator, URL });
const install = vm.runInContext(fs.readFileSync(process.argv[2], "utf8") + "\ntappedTabOpen", realm);

const originalPopup = {};
const handedOff = [];
const originalCalls = [];
function original(...args) {
    originalCalls.push(args);
    return originalPopup;
}
const open = install(original, url => { handedOff.push(url); return null; }, ["accounts.google.com"]);
const service = "http://nas.local:8080/";
const click = () => listeners.get("click")({ isTrusted: true, button: 0 });

async function run() {
    click();
    assert.equal(open(await Promise.resolve(service)), null);
    assert.deepEqual(handedOff, [service]);
    assert.deepEqual(originalCalls, []);
    assert.equal(open(service), originalPopup);
    for (const args of [
        [""], ["about:blank"], ["#section"], ["data:text/html,hello"], [service, "login"],
        [service, "_blank", "width=480,height=400"], ["https://accounts.google.com/start"],
        ["https://private.example/oidc/authorize"], ["https://private.example/start?client_id=example"],
    ]) {
        click();
        assert.equal(open(...args), originalPopup);
        assert.deepEqual(originalCalls.at(-1), args);
    }
    listeners.get("pointerdown")();
    listeners.get("click")({ isTrusted: false, button: 0 });
    assert.equal(open(service), originalPopup);
    click();
    navigator.userActivation.isActive = false;
    assert.equal(open(service), originalPopup);
    assert.deepEqual(handedOff, [service]);
}
run().catch(error => { console.error(error); process.exitCode = 1; });
