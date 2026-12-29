import base64
import hashlib
import ipaddress
import json
import ssl
import tempfile
import threading
import time
from contextlib import ExitStack, contextmanager
from datetime import datetime, timezone
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

from cryptography import x509
from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import ec, ed25519
from cryptography.x509.oid import NameOID


def identity():
    seed = hashlib.sha256(b"Harbor local validation only").digest()
    key = ed25519.Ed25519PrivateKey.from_private_bytes(seed)
    subject = x509.Name([x509.NameAttribute(NameOID.COMMON_NAME, "127.0.0.1")])
    cert = (x509.CertificateBuilder().subject_name(subject).issuer_name(subject)
            .public_key(key.public_key()).serial_number(10)
            .not_valid_before(datetime(2025, 1, 1, tzinfo=timezone.utc))
            .not_valid_after(datetime(2031, 1, 1, tzinfo=timezone.utc))
            .add_extension(x509.SubjectAlternativeName([x509.IPAddress(ipaddress.ip_address("127.0.0.1"))]), False)
            .add_extension(x509.BasicConstraints(ca=False, path_length=None), True)
            .sign(key, None))
    signer = ec.derive_private_key(int.from_bytes(hashlib.sha256(b"Public test fixture only").digest(), "big"), ec.SECP256R1())
    public = signer.public_key().public_bytes(serialization.Encoding.DER, serialization.PublicFormat.SubjectPublicKeyInfo)
    return key, cert, signer, dict(public=base64.b64encode(public).decode(), pin=cert.fingerprint(hashes.SHA256()).hex())


class Activation(BaseHTTPRequestHandler):
    def log_message(self, *args):
        pass

    def do_GET(self):
        if self.path != "/route.pac":
            return self.send_error(404)
        self.server.log["pac"] += 1
        if self.server.mode in ("DNS","FOX"):
            return self.respond(b"""function FindProxyForURL(url, host) {
                if (dnsResolve('localhost') === '127.0.0.1' &&
                    isResolvable('localhost') && isInNet('localhost','127.0.0.0','255.0.0.0') &&
                    !isInNet('localhost','10.0.0.0','255.0.0.0') &&
                    dnsResolveEx('localhost').split(';').includes('127.0.0.1') &&
                    isResolvableEx('::1') && dnsResolveEx('::1') === '::1' &&
                    !isResolvable('invalid name') && dnsResolve('invalid name') === null &&
                    host === 'portal.harbor.test') return 'PROXY 127.0.0.1:48773';
                return 'PROXY 127.0.0.1:48779';
            }""","application/x-ns-proxy-autoconfig")
        self.respond(b"""function FindProxyForURL(url, host) {
            if (dnsDomainIs(host,'.harbor.test') && shExpMatch(host,'portal.*')) return 'PROXY 127.0.0.1:48773';
            return 'PROXY 127.0.0.1:48779';
        }""", "application/x-ns-proxy-autoconfig")

    def do_POST(self):
        if self.path != "/verify":
            return self.send_error(404)
        data = json.loads(self.rfile.read(min(16384, int(self.headers["Content-Length"]))))
        assert data["packageName"].startswith("com.w2a.") and len(data["deviceId"]) == 48
        assert abs(int(time.time()*1000) - data["ts"]) < 120000
        assert len(base64.b64decode(data["nonce"])) == 24
        action = {"river921": "accepted", "unsigned": "bad-signature", "stale": "wrong-nonce", "expired": "expired"}.get(data["code"], "denied")
        expiry = int(time.time()*1000) + (-10000 if action == "expired" else 60000)
        payload = dict(ok=action != "denied", expiresAt=expiry, remainingUses=4,
                       nonce="another" if action == "wrong-nonce" else data["nonce"])
        signed = json.dumps(payload, separators=(",", ":")).encode()
        if action == "bad-signature":
            signed += b"x"
        payload["sig"] = base64.b64encode(self.server.signer.sign(signed, ec.ECDSA(hashes.SHA256()))).decode()
        self.server.log["activation"].append(dict(result=action, package=data["packageName"],
                                                 nonce=data["nonce"], device=data["deviceId"][:8]))
        self.respond(json.dumps(payload).encode(), "application/json")

    def respond(self, data, mime):
        self.send_response(200)
        self.send_header("Content-Type", mime)
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)


@contextmanager
def services(mode, proxy, log):
    log.update(activation=[], pac=0, socks=[], basic=0, forbidden=[])
    class Socks(proxy):
        def handle(self):
            def field():
                return self.rfile.read(self.rfile.read(1)[0])
            if self.rfile.read(3) != b"\x05\x01\x02":
                return
            self.wfile.write(b"\x05\x02")
            if self.rfile.read(1) != b"\x01" or field() != b"harbor" or field() != b"demo921":
                self.wfile.write(b"\x01\x01")
                return
            self.wfile.write(b"\x01\x00")
            if self.rfile.read(4) != b"\x05\x01\x00\x03":
                return
            self.tunnel = field().decode("ascii")
            port = int.from_bytes(self.rfile.read(2), "big")
            log["socks"].append([self.tunnel, port])
            if (self.tunnel, port) != ("portal.harbor.test", 80):
                self.wfile.write(b"\x05\x02\x00\x01" + bytes(6))
                return
            self.wfile.write(b"\x05\x00\x00\x01" + bytes(6))
            super().handle()

    class Authenticated(proxy):
        def parse_request(self):
            inside = hasattr(self, "tunnel")
            if not super().parse_request():
                return False
            if not inside:
                expected = "Basic " + base64.b64encode(b"harbor:demo921").decode()
                if self.headers.get("Proxy-Authorization") != expected:
                    self.send_error(407)
                    return False
                log["basic"] += 1
            return True

    with ExitStack() as stack:
        def serve(port, handler, tls=False):
            server = stack.enter_context(ThreadingHTTPServer(("127.0.0.1", port), handler))
            server.log = log
            server.mode = mode
            if tls:
                key, cert, server.signer, _ = identity()
                with tempfile.TemporaryDirectory() as temp:
                    pem = Path(temp) / "test.pem"
                    pem.write_bytes(cert.public_bytes(serialization.Encoding.PEM) +
                                    key.private_bytes(serialization.Encoding.PEM, serialization.PrivateFormat.PKCS8,
                                                      serialization.NoEncryption()))
                    ctx = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
                    ctx.load_cert_chain(pem)
                    server.socket = ctx.wrap_socket(server.socket, server_side=True)
            threading.Thread(target=server.serve_forever, daemon=True).start()
            stack.callback(server.shutdown)

        if mode == "SOCKS":
            serve(48774, Socks)
            serve(48775, Activation, True)
        else:
            serve(48773, Authenticated if mode == "BASIC" else proxy)
            if mode in ("PAC","DNS","FOX"):
                serve(48776, Activation)
        yield


if __name__ == "__main__":
    print(json.dumps(identity()[3]))

