import hashlib
import json
import zipfile
from cryptography.exceptions import InvalidTag
from cryptography.hazmat.primitives.ciphers.aead import AESGCM


def decrypt(key, name, data):
    return AESGCM(key).decrypt(data[:12], data[12:], name.encode())


def reject(key, name, data):
    try:
        decrypt(key, name, data)
    except InvalidTag:
        return
    raise ValueError(f"Accepted invalid data for {name}")


def verify(folder, report, files, salts):
    access = json.loads(files["access.json"])
    assert access["password"] and access["activation"] and not access["remember"]
    assert len(access["slots"]) == 1
    salt = access["salt"]
    assert salt not in salts
    salts.add(salt)
    identity = f"WTA8|{access['id']}|{salt}|true|true|false"
    online = report["scenario"] == "socks"
    if report["release"].startswith("v9."):
        assert access["remote"] == online
        identity = identity.replace("WTA8|","WTA9|") + "|" + str(online).lower()
    def derive(secret):
        return hashlib.pbkdf2_hmac("sha256",secret,bytes.fromhex(salt),600000,32)
    slot = bytes.fromhex(access["slots"][0])
    reject(derive(b"incorrect\x00river921"),identity,slot)
    grant = json.loads(decrypt(derive(b"grove8test\x00" if online else b"grove8test\x00river921"),identity,slot))
    key = bytes.fromhex(grant["key"])
    site = {}
    mode = report["scenario"]
    gecko = mode in ("fox","board")
    if gecko:
        from pathlib import Path
        for filename in ('application.ini','chrome.manifest','chrome/main.js','chrome/main.xhtml','chrome/page.js'):
            assert files.pop('gecko/'+filename) == (Path(__file__).resolve().parents[2]/'app/src/main/assets/desktop/gecko'/filename).read_bytes()
    if mode in ("sealed","board"):
        prefix = report["project"] + "/dist/"
        with zipfile.ZipFile(folder / (report["project"]+".zip")) as project:
            site = {"www/"+name[len(prefix):]: project.read(name) for name in project.namelist()
                    if name.startswith(prefix) and not name.endswith("/")}
        assert "www/index.html" in site
    assert set(files) == set(site) | {"project.wta", "icon.png", "access.json"}
    nonces = set()
    for name in ["project.wta", *site]:
        content = files[name]
        assert content[:12] not in nonces
        nonces.add(content[:12])
        aad = "config.json" if name == "project.wta" else name
        reject(key, aad, content[:-1]+bytes([content[-1] ^ 1]))
        plain = decrypt(key, aad, content)
        if name == "project.wta":
            config = json.loads(plain)
        else:
            assert plain == site[name]
    assert config["schema"] == int(report["release"][1:].split(".")[0]) and config["name"] == report["project"]
    assert config["identifier"] == access["id"]
    for credential in (b"grove8test",b"river921",b"portal.harbor.test"):
        assert credential not in files["access.json"] + files["project.wta"]
    assert config['gecko'] == gecko
    if not site:
        mode = report["scenario"]
        if online:
            from routing_fixture import identity as fixture
            assert grant["remote"]["pin"].lower() == fixture()[3]["pin"]
            assert grant["remote"]["publicKey"] == fixture()[3]["public"]
            assert grant["remote"]["verifyUrl"] == "https://127.0.0.1:48775/verify"
        if mode in ("pac","dns","fox"):
            assert config.get("proxy") is None
            assert config["routing"]["pac"] == "http://127.0.0.1:48776/route.pac"
            assert "secret" not in config["routing"]
        else:
            assert config["proxy"] == ("socks5://127.0.0.1:48774" if online else "http://127.0.0.1:48773")
        if mode in ("basic","socks"):
            assert config["routing"]["user"] == "harbor"
            assert config["routing"]["secret"] == "demo921"
            assert b"demo921" not in files["access.json"] + files["project.wta"]
        assert config["url"] == "http://portal.harbor.test/"
        assert set(config["page"]["filters"]) >= {"ads.harbor.test","##.sponsor"}
        if mode in ("dns","fox"):
            assert config["privateDownloads"] and config["downloads"]
            modules = {item['id']:item['permissions'] for item in config["page"]["modules"]}
            expected = {'builtin-media-downloader','builtin-page-menu'}
            if 'findBridge' in config['bootstrap']:
                expected.add('builtin-find-in-page')
                assert 'findNextInPage' in config['bootstrap'] and 'window.NativeBridge.findInPage' not in config['bootstrap']
            assert set(modules) == expected, modules
            assert {'EXIT_APP','CLEAR_DATA'}<=set(modules['builtin-page-menu'])
            assert 'mediaBridge' in config['bootstrap']
        else:
            assert {item["id"] for item in config["page"]["modules"]} == ({"builtin-dark-mode","builtin-privacy-protection"} if online else {"builtin-dark-mode"})
            assert "wta-dark-mode" in config["bootstrap"]
    return {"icon.png":files["icon.png"],"config.json":json.dumps(config,sort_keys=True).encode(),**site}
