package com.example.engine.lan

/**
 * Generates the self-contained CachyOS (Arch Linux) installer script and one-paste command.
 *
 * Key engineering choices for external CachyOS drives whose CPU changes across machines:
 * - Compiles `whisper.cpp` with `-DGGML_NATIVE=OFF` (portable x86-64 baseline) so booting on a
 *   different CPU never crashes with `SIGILL`.
 * - Re-probes CPU model, ISA flags, cores, RAM, and free disk on EVERY startup and whenever the
 *   app triggers `reprobe_hw`, automatically adjusting thread count and recommended model tier.
 * - Uses Python stdlib + `python-zeroconf` for mDNS (`_hanflow._tcp.local.`), self-signed TLS
 *   with SHA-256 fingerprint pinning, one-time 6-digit pairing, and constant-time HMAC-SHA256
 *   challenge-response verification (`shell=False` for every subprocess).
 */
object CachyOsScriptGenerator {
    const val SCRIPT_FILE_NAME = "install-hanflow-node.sh"

    fun onePasteInstallCommand(port: Int = HANFLOW_LAN_DEFAULT_PORT): String {
        val script = buildInstallScript(port)
        return "cat <<'HANFLOW_EOF' > /tmp/$SCRIPT_FILE_NAME\n$script\nHANFLOW_EOF\nchmod +x /tmp/$SCRIPT_FILE_NAME && bash /tmp/$SCRIPT_FILE_NAME"
    }

    fun buildInstallScript(port: Int = HANFLOW_LAN_DEFAULT_PORT): String {
        val safePort = port.coerceIn(1024, 65535)
        return """#!/usr/bin/env bash
set -euo pipefail

NODE_PORT="${safePort}"
NODE_DIR="${'$'}HOME/hanflow-node"
MODELS_DIR="${'$'}NODE_DIR/models"
BIN_DIR="${'$'}NODE_DIR/bin"
CERTS_DIR="${'$'}NODE_DIR/certs"
LOGS_DIR="${'$'}NODE_DIR/logs"
CONFIG_DIR="${'$'}HOME/.config/hanflow-node"
SYSTEMD_DIR="${'$'}HOME/.config/systemd/user"

echo "========================================="
echo " HanFlow LAN Node Installer (CachyOS)"
echo " Portable multi-CPU • TLS + HMAC + mDNS"
echo "========================================="

if command -v pacman >/dev/null 2>&1; then
  echo "[1/6] Installing dependencies via pacman (skipping existing)..."
  sudo pacman -S --needed --noconfirm \
    python python-zeroconf openssl avahi cmake git base-devel ffmpeg || true
  sudo systemctl enable --now avahi-daemon >/dev/null 2>&1 || true
else
  echo "[1/6] Non-Arch distro detected; ensure python3, zeroconf, openssl, cmake, git, ffmpeg are installed."
fi

echo "[2/6] Creating node directories at ${'$'}NODE_DIR..."
mkdir -p "${'$'}MODELS_DIR" "${'$'}BIN_DIR" "${'$'}CERTS_DIR" "${'$'}LOGS_DIR" "${'$'}CONFIG_DIR" "${'$'}SYSTEMD_DIR"
chmod 700 "${'$'}CERTS_DIR" "${'$'}CONFIG_DIR"

echo "[3/6] Building portable whisper.cpp (GGML_NATIVE=OFF for changing CPUs)..."
SRC_DIR="${'$'}NODE_DIR/src/whisper.cpp"
if [ ! -x "${'$'}BIN_DIR/whisper-cli" ]; then
  mkdir -p "${'$'}NODE_DIR/src"
  if [ ! -d "${'$'}SRC_DIR" ]; then
    git clone --depth 1 https://github.com/ggml-org/whisper.cpp.git "${'$'}SRC_DIR"
  fi
  cmake -S "${'$'}SRC_DIR" -B "${'$'}SRC_DIR/build" \
    -DCMAKE_BUILD_TYPE=Release \
    -DGGML_NATIVE=OFF \
    -DBUILD_SHARED_LIBS=OFF \
    -DWHISPER_BUILD_EXAMPLES=ON \
    -DWHISPER_BUILD_TESTS=OFF
  cmake --build "${'$'}SRC_DIR/build" -j "${'$'}(nproc || echo 2)" --target whisper-cli
  cp "${'$'}SRC_DIR/build/bin/whisper-cli" "${'$'}BIN_DIR/whisper-cli"
  chmod 755 "${'$'}BIN_DIR/whisper-cli"
else
  echo "  whisper-cli already installed at ${'$'}BIN_DIR/whisper-cli"
fi

echo "[4/6] Generating self-signed TLS certificate & initial config..."
HOST_NAME="${'$'}(hostname -s 2>/dev/null || echo hanflow-node)"
LAN_IP="${'$'}(ip -4 route get 1.1.1.1 2>/dev/null | awk '{for(i=1;i<=NF;i++) if(${'$'}i=="src"){print ${'$'}(i+1); exit}}' || echo 127.0.0.1)"
if [ ! -f "${'$'}CERTS_DIR/server.crt" ] || [ ! -f "${'$'}CERTS_DIR/server.key" ]; then
  openssl req -x509 -newkey rsa:2048 -nodes -days 3650 \
    -keyout "${'$'}CERTS_DIR/server.key" \
    -out "${'$'}CERTS_DIR/server.crt" \
    -subj "/CN=${'$'}HOST_NAME.local" \
    -addext "subjectAltName=DNS:${'$'}HOST_NAME,DNS:${'$'}HOST_NAME.local,IP:${'$'}LAN_IP,IP:127.0.0.1" \
    >/dev/null 2>&1
  chmod 600 "${'$'}CERTS_DIR/server.key"
  chmod 644 "${'$'}CERTS_DIR/server.crt"
fi
CERT_FP="${'$'}(openssl x509 -in "${'$'}CERTS_DIR/server.crt" -noout -fingerprint -sha256 | cut -d= -f2 | tr -d ':' | tr '[:upper:]' '[:lower:]')"

echo "[5/6] Writing HanFlow Node server (${'$'}NODE_DIR/server.py)..."
cat <<'PY_EOF' > "${'$'}NODE_DIR/server.py"
#!/usr/bin/env python3
import hashlib
import hmac
import ipaddress
import json
import os
import platform
import re
import secrets
import shutil
import socket
import ssl
import subprocess
import tempfile
import threading
import time
import urllib.parse
import urllib.request
from collections import OrderedDict
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

NODE_DIR = Path.home() / "hanflow-node"
MODELS_DIR = NODE_DIR / "models"
BIN_DIR = NODE_DIR / "bin"
CERTS_DIR = NODE_DIR / "certs"
CONFIG_PATH = Path.home() / ".config" / "hanflow-node" / "config.json"
SERVICE_TYPE = "_hanflow._tcp.local."
SAFE_NAME_RE = re.compile(r"^[A-Za-z0-9][A-Za-z0-9._-]{0,127}$")
ALLOWED_EXTS = (".bin", ".gguf", ".onnx", ".zip", ".tar.bz2", ".json")
ALLOWED_DL_HOSTS = {
    "huggingface.co",
    "github.com",
    "objects.githubusercontent.com",
    "release-assets.githubusercontent.com",
}
STARTED_AT = time.time()
MAX_SKEW_SEC = 60
PAIR_TTL_SEC = 600
STATE_LOCK = threading.Lock()
NONCE_CACHE = OrderedDict()
PAIR_FAILURES = []


def detect_lan_ip() -> str:
    s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    try:
        s.connect(("10.255.255.255", 1))
        return s.getsockname()[0]
    except Exception:
        return "127.0.0.1"
    finally:
        s.close()


def probe_hardware() -> dict:
    cpu_model = platform.processor() or "x86_64 CPU"
    flags = set()
    phys_ids = set()
    try:
        cur_phys = "0"
        for line in Path("/proc/cpuinfo").read_text(errors="ignore").splitlines():
            if line.startswith("model name"):
                cpu_model = line.split(":", 1)[1].strip()
            elif line.startswith("flags"):
                flags = set(line.split(":", 1)[1].strip().split())
            elif line.startswith("physical id"):
                cur_phys = line.split(":", 1)[1].strip()
            elif line.startswith("core id"):
                phys_ids.add((cur_phys, line.split(":", 1)[1].strip()))
    except Exception:
        pass
    isa = [f for f in ("avx", "avx2", "avx512f", "fma", "neon", "asimd") if f in flags]
    logical = os.cpu_count() or 1
    physical = len(phys_ids) if phys_ids else logical
    rec_threads = max(1, physical - 1) if physical > 2 else logical

    ram_total_mb = 0
    ram_avail_mb = 0
    try:
        for line in Path("/proc/meminfo").read_text(errors="ignore").splitlines():
            if line.startswith("MemTotal:"):
                ram_total_mb = int(line.split()[1]) // 1024
            elif line.startswith("MemAvailable:"):
                ram_avail_mb = int(line.split()[1]) // 1024
    except Exception:
        pass

    disk_free_mb = 0
    try:
        disk_free_mb = shutil.disk_usage(NODE_DIR).free // (1024 * 1024)
    except Exception:
        pass

    has_avx2 = "avx2" in isa
    cpu_lower = cpu_model.lower()
    legacy_brand = any(k in cpu_lower for k in ("celeron", "pentium", "atom"))
    low_end_cpu = (not has_avx2 and physical <= 2) or (legacy_brand and not has_avx2)
    if low_end_cpu:
        rec_model = "ggml-base-q5_1.bin" if ram_total_mb >= 4000 else "ggml-tiny-q5_1.bin"
    elif ram_total_mb >= 7000 and has_avx2:
        rec_model = "ggml-large-v3-turbo-q5_0.bin"
    elif ram_total_mb >= 5500 and has_avx2:
        rec_model = "ggml-medium-q5_0.bin"
    elif ram_total_mb >= 3000:
        rec_model = "ggml-small-q5_1.bin"
    else:
        rec_model = "ggml-base-q5_1.bin"

    return {
        "cpuModel": cpu_model,
        "arch": platform.machine(),
        "physicalCores": physical,
        "logicalCores": logical,
        "recommendedThreads": rec_threads,
        "isaFlags": isa,
        "ramTotalMb": ram_total_mb,
        "ramAvailMb": ram_avail_mb,
        "diskFreeMb": disk_free_mb,
        "recommendedModel": rec_model,
    }


def cert_sha256_hex() -> str:
    crt = CERTS_DIR / "server.crt"
    if not crt.exists():
        return ""
    res = subprocess.run(
        ["openssl", "x509", "-in", str(crt), "-noout", "-fingerprint", "-sha256"],
        capture_output=True, text=True, check=False, shell=False
    )
    if res.returncode != 0 or "=" not in res.stdout:
        return ""
    return res.stdout.split("=", 1)[1].strip().replace(":", "").lower()


def load_or_create_config(port: int) -> dict:
    CONFIG_PATH.parent.mkdir(parents=True, exist_ok=True)
    if CONFIG_PATH.exists():
        cfg = json.loads(CONFIG_PATH.read_text())
    else:
        cfg = {
            "port": port,
            "nodeName": socket.gethostname().split(".")[0],
            "activeModel": None,
            "threadCount": probe_hardware()["recommendedThreads"],
            "devices": {},
            "pairCode": None,
            "pairExpiresAt": 0,
        }
    if not cfg.get("pairCode") or time.time() > cfg.get("pairExpiresAt", 0):
        cfg["pairCode"] = f"{secrets.randbelow(1_000_000):06d}"
        cfg["pairExpiresAt"] = time.time() + PAIR_TTL_SEC
    save_config(cfg)
    return cfg


def save_config(cfg: dict) -> None:
    tmp = CONFIG_PATH.with_suffix(".tmp")
    tmp.write_text(json.dumps(cfg, indent=2))
    os.chmod(tmp, 0o600)
    tmp.replace(CONFIG_PATH)


def safe_model_path(raw_name: str):
    name = raw_name.strip()
    if not SAFE_NAME_RE.match(name) or ".." in name:
        return None
    if not name.lower().endswith(ALLOWED_EXTS):
        return None
    base = MODELS_DIR.resolve()
    resolved = (base / name).resolve()
    if not str(resolved).startswith(str(base) + os.sep):
        return None
    return resolved


def is_public_https_url(raw_url: str) -> bool:
    try:
        parsed = urllib.parse.urlparse(raw_url.strip())
        if parsed.scheme != "https" or not parsed.hostname:
            return False
        host = parsed.hostname.lower()
        if host not in ALLOWED_DL_HOSTS and not host.endswith(".hf.co"):
            return False
        for info in socket.getaddrinfo(host, 443, type=socket.SOCK_STREAM):
            ip = ipaddress.ip_address(info[4][0])
            if ip.is_private or ip.is_loopback or ip.is_link_local or ip.is_reserved:
                return False
        return True
    except Exception:
        return False


def file_sha256(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(16384), b""):
            h.update(chunk)
    return h.hexdigest()


class NodeState:
    def __init__(self, port: int):
        self.cfg = load_or_create_config(port)
        self.hw = probe_hardware()
        self.cfg["threadCount"] = self.hw["recommendedThreads"]
        save_config(self.cfg)
        self.cert_fp = cert_sha256_hex()
        self.zc = None
        self.zc_info = None

    def start_mdns(self):
        try:
            from zeroconf import ServiceInfo, Zeroconf
            ip_str = detect_lan_ip()
            node_name = self.cfg.get("nodeName", "hanflow-node")
            txt = {
                "ver": "1",
                "node": node_name,
                "fp": self.cert_fp[:16],
                "ram_gb": str(max(1, self.hw["ramTotalMb"] // 1024)),
                "cores": str(self.hw["physicalCores"]),
                "pair": "1" if self.pairing_open() else "0",
            }
            self.zc_info = ServiceInfo(
                SERVICE_TYPE,
                f"{node_name}.{SERVICE_TYPE}",
                addresses=[socket.inet_aton(ip_str)],
                port=int(self.cfg["port"]),
                properties=txt,
                server=f"{node_name}.local.",
            )
            self.zc = Zeroconf()
            self.zc.register_service(self.zc_info, allow_name_change=True)
            print(f"[mDNS] Advertising {node_name}.{SERVICE_TYPE} at {ip_str}:{self.cfg['port']}")
        except Exception as exc:
            print(f"[mDNS] Unavailable ({exc}); manual host:port fallback still works.")

    def stop_mdns(self):
        try:
            if self.zc and self.zc_info:
                self.zc.unregister_service(self.zc_info)
                self.zc.close()
        except Exception:
            pass

    def pairing_open(self) -> bool:
        return bool(self.cfg.get("pairCode")) and time.time() < float(self.cfg.get("pairExpiresAt", 0))


STATE = None


def verify_hmac(handler: BaseHTTPRequestHandler, path: str, body_bytes: bytes) -> bool:
    device_id = handler.headers.get("X-HF-Device", "").strip()
    ts_raw = handler.headers.get("X-HF-Ts", "").strip()
    nonce = handler.headers.get("X-HF-Nonce", "").strip()
    sig = handler.headers.get("X-HF-Sig", "").strip().lower()
    if not device_id or not ts_raw or not nonce or not sig:
        return False
    try:
        ts = int(ts_raw)
    except ValueError:
        return False
    now = int(time.time())
    if abs(now - ts) > MAX_SKEW_SEC:
        return False
    with STATE_LOCK:
        key_hex = STATE.cfg.get("devices", {}).get(device_id)
        if not key_hex:
            return False
        cache_key = f"{device_id}:{nonce}"
        if cache_key in NONCE_CACHE:
            return False
        body_sha = hashlib.sha256(body_bytes).hexdigest()
        canonical = f"{handler.command.upper()}\n{path}\n{ts}\n{nonce}\n{body_sha}".encode("utf-8")
        expected = hmac.new(bytes.fromhex(key_hex), canonical, hashlib.sha256).hexdigest()
        if not hmac.compare_digest(expected, sig):
            return False
        NONCE_CACHE[cache_key] = now
        while len(NONCE_CACHE) > 2048:
            NONCE_CACHE.popitem(last=False)
        return True


def verify_stream_hmac(handler: BaseHTTPRequestHandler, path: str, body_sha: str) -> bool:
    device_id = handler.headers.get("X-HF-Device", "").strip()
    ts_raw = handler.headers.get("X-HF-Ts", "").strip()
    nonce = handler.headers.get("X-HF-Nonce", "").strip()
    sig = handler.headers.get("X-HF-Sig", "").strip().lower()
    if not device_id or not ts_raw or not nonce or not sig:
        return False
    try:
        ts = int(ts_raw)
    except ValueError:
        return False
    now = int(time.time())
    if abs(now - ts) > MAX_SKEW_SEC:
        return False
    with STATE_LOCK:
        key_hex = STATE.cfg.get("devices", {}).get(device_id)
        if not key_hex:
            return False
        cache_key = f"{device_id}:{nonce}"
        if cache_key in NONCE_CACHE:
            return False
        canonical = f"{handler.command.upper()}\n{path}\n{ts}\n{nonce}\n{body_sha.lower()}".encode("utf-8")
        expected = hmac.new(bytes.fromhex(key_hex), canonical, hashlib.sha256).hexdigest()
        if not hmac.compare_digest(expected, sig):
            return False
        NONCE_CACHE[cache_key] = now
        while len(NONCE_CACHE) > 2048:
            NONCE_CACHE.popitem(last=False)
        return True


class HanFlowHandler(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def log_message(self, format, *args):
        return

    def send_json(self, code: int, obj: dict):
        raw = json.dumps(obj).encode("utf-8")
        self.send_response(code)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(raw)))
        self.end_headers()
        self.wfile.write(raw)

    def read_body(self, max_bytes: int = 10 * 1024 * 1024) -> bytes:
        length = int(self.headers.get("Content-Length", "0") or "0")
        if length < 0 or length > max_bytes:
            raise ValueError("Payload size out of allowed range")
        return self.rfile.read(length) if length > 0 else b""

    def do_GET(self):
        path = urllib.parse.urlparse(self.path).path
        if path == "/v1/health":
            return self.send_json(200, {
                "ok": True,
                "version": "1.0.0",
                "nodeName": STATE.cfg["nodeName"],
                "pairingOpen": STATE.pairing_open(),
                "certSha256": STATE.cert_fp,
            })

        if not verify_hmac(self, path, b""):
            return self.send_json(401, {"error": "Unauthorized handshake"})

        if path == "/v1/node/status":
            hw = probe_hardware()
            STATE.hw = hw
            return self.send_json(200, {
                "nodeName": STATE.cfg["nodeName"],
                "version": "1.0.0",
                "uptimeSec": int(time.time() - STARTED_AT),
                "activeModel": STATE.cfg.get("activeModel"),
                "whisperInstalled": (BIN_DIR / "whisper-cli").exists(),
                "pairingOpen": STATE.pairing_open(),
                "threadCount": int(STATE.cfg.get("threadCount", hw["recommendedThreads"])),
                "serviceState": "running",
                "hardware": hw,
            })

        if path == "/v1/models":
            items = []
            active = STATE.cfg.get("activeModel")
            for f in sorted(MODELS_DIR.iterdir()):
                if f.is_file() and not f.name.startswith(".") and f.name.lower().endswith(ALLOWED_EXTS):
                    fam = "whisper_cpp" if f.name.lower().endswith((".bin", ".gguf")) else "sherpa_onnx"
                    items.append({
                        "fileName": f.name,
                        "sizeBytes": f.stat().st_size,
                        "sha256": "",
                        "isActive": f.name == active,
                        "family": fam,
                    })
            return self.send_json(200, {"models": items})

        return self.send_json(404, {"error": "Not found"})

    def do_PUT(self):
        path = urllib.parse.urlparse(self.path).path
        if not path.startswith("/v1/models/"):
            return self.send_json(404, {"error": "Not found"})
        raw_name = urllib.parse.unquote(path[len("/v1/models/"):])
        target = safe_model_path(raw_name)
        if not target:
            return self.send_json(400, {"error": "Invalid model filename"})

        declared_sha = self.headers.get("X-HF-Body-Sha256", "").strip().lower()
        if not declared_sha or not verify_stream_hmac(self, path, declared_sha):
            return self.send_json(401, {"error": "Unauthorized upload handshake"})

        length = int(self.headers.get("Content-Length", "0") or "0")
        if length <= 0:
            return self.send_json(400, {"error": "Empty upload body"})
        free_bytes = shutil.disk_usage(MODELS_DIR).free
        if length + (256 * 1024 * 1024) > free_bytes:
            return self.send_json(507, {"error": "Insufficient disk space on CachyOS node"})

        part = target.with_name(f".{target.name}.part")
        h = hashlib.sha256()
        remaining = length
        try:
            with part.open("wb") as out:
                while remaining > 0:
                    chunk = self.rfile.read(min(65536, remaining))
                    if not chunk:
                        break
                    out.write(chunk)
                    h.update(chunk)
                    remaining -= len(chunk)
            if remaining != 0:
                part.unlink(missing_ok=True)
                return self.send_json(400, {"error": "Truncated upload stream"})
            actual_sha = h.hexdigest()
            if not hmac.compare_digest(actual_sha, declared_sha):
                part.unlink(missing_ok=True)
                return self.send_json(400, {"error": "SHA-256 mismatch on upload"})
            part.replace(target)
            return self.send_json(200, {
                "ok": True,
                "fileName": target.name,
                "sizeBytes": target.stat().st_size,
                "sha256": actual_sha,
            })
        except Exception as exc:
            part.unlink(missing_ok=True)
            return self.send_json(500, {"error": f"Upload failed: {exc}"})

    def do_DELETE(self):
        path = urllib.parse.urlparse(self.path).path
        if not verify_hmac(self, path, b""):
            return self.send_json(401, {"error": "Unauthorized handshake"})
        if path.startswith("/v1/models/"):
            raw_name = urllib.parse.unquote(path[len("/v1/models/"):])
            target = safe_model_path(raw_name)
            if not target or not target.exists():
                return self.send_json(404, {"error": "Model not found"})
            target.unlink()
            with STATE_LOCK:
                if STATE.cfg.get("activeModel") == target.name:
                    STATE.cfg["activeModel"] = None
                    save_config(STATE.cfg)
            return self.send_json(200, {"ok": True, "deleted": target.name})
        return self.send_json(404, {"error": "Not found"})

    def do_POST(self):
        path = urllib.parse.urlparse(self.path).path
        try:
            body = self.read_body(max_bytes=25 * 1024 * 1024)
        except ValueError as exc:
            return self.send_json(413, {"error": str(exc)})

        if path == "/v1/pair":
            now = time.time()
            with STATE_LOCK:
                PAIR_FAILURES[:] = [t for t in PAIR_FAILURES if now - t < 60]
                if len(PAIR_FAILURES) >= 5:
                    return self.send_json(429, {"error": "Too many pairing attempts. Wait 60s."})
                if not STATE.pairing_open():
                    return self.send_json(403, {"error": "Pairing window closed. Rotate code on server."})
                try:
                    req = json.loads(body.decode("utf-8"))
                except Exception:
                    return self.send_json(400, {"error": "Invalid JSON"})
                code = str(req.get("pairCode", "")).strip()
                if not hmac.compare_digest(code, str(STATE.cfg["pairCode"])):
                    PAIR_FAILURES.append(now)
                    return self.send_json(403, {"error": "Invalid pairing code"})
                device_id = "hf_" + secrets.token_hex(6)
                device_key = secrets.token_hex(32)
                STATE.cfg.setdefault("devices", {})[device_id] = device_key
                STATE.cfg["pairCode"] = None
                STATE.cfg["pairExpiresAt"] = 0
                save_config(STATE.cfg)
                return self.send_json(200, {
                    "ok": True,
                    "nodeName": STATE.cfg["nodeName"],
                    "deviceId": device_id,
                    "deviceKeyHex": device_key,
                    "certSha256": STATE.cert_fp,
                })

        if not verify_hmac(self, path, body):
            return self.send_json(401, {"error": "Unauthorized handshake"})

        if path == "/v1/models/download":
            try:
                req = json.loads(body.decode("utf-8"))
            except Exception:
                return self.send_json(400, {"error": "Invalid JSON"})
            url = str(req.get("url", "")).strip()
            target = safe_model_path(str(req.get("fileName", "")))
            if not target or not is_public_https_url(url):
                return self.send_json(400, {"error": "Disallowed URL or filename"})
            want_stream = self.headers.get("X-HF-Stream", "").strip() == "1"
            part = target.with_name(f".{target.name}.part")
            if want_stream:
                self.send_response(200)
                self.send_header("Content-Type", "application/x-ndjson")
                self.send_header("Cache-Control", "no-cache")
                self.send_header("Connection", "close")
                self.end_headers()
                self.close_connection = True

                def emit(obj: dict):
                    raw = (json.dumps(obj) + "\n").encode("utf-8")
                    self.wfile.write(raw)
                    self.wfile.flush()

                try:
                    h = hashlib.sha256()
                    downloaded = 0
                    last_emit = 0.0
                    with urllib.request.urlopen(url, timeout=60) as resp, part.open("wb") as out:
                        total_hdr = resp.headers.get("Content-Length")
                        total = int(total_hdr) if total_hdr and total_hdr.isdigit() else -1
                        emit({"event": "progress", "bytesTransferred": 0, "totalBytes": total})
                        for chunk in iter(lambda: resp.read(65536), b""):
                            out.write(chunk)
                            h.update(chunk)
                            downloaded += len(chunk)
                            now_t = time.monotonic()
                            if now_t - last_emit >= 0.2:
                                last_emit = now_t
                                emit({"event": "progress", "bytesTransferred": downloaded, "totalBytes": total})
                    part.replace(target)
                    emit({
                        "event": "done",
                        "ok": True,
                        "fileName": target.name,
                        "sizeBytes": target.stat().st_size,
                        "sha256": h.hexdigest(),
                    })
                except (BrokenPipeError, ConnectionResetError):
                    part.unlink(missing_ok=True)
                except Exception as exc:
                    part.unlink(missing_ok=True)
                    try:
                        emit({"event": "error", "error": f"Server pull failed: {exc}"})
                    except Exception:
                        pass
                return
            try:
                h = hashlib.sha256()
                with urllib.request.urlopen(url, timeout=60) as resp, part.open("wb") as out:
                    for chunk in iter(lambda: resp.read(65536), b""):
                        out.write(chunk)
                        h.update(chunk)
                part.replace(target)
                return self.send_json(200, {
                    "ok": True,
                    "fileName": target.name,
                    "sizeBytes": target.stat().st_size,
                    "sha256": h.hexdigest(),
                })
            except Exception as exc:
                part.unlink(missing_ok=True)
                return self.send_json(502, {"error": f"Server pull failed: {exc}"})

        if path.startswith("/v1/models/") and path.endswith("/activate"):
            raw_name = urllib.parse.unquote(path[len("/v1/models/"):-len("/activate")])
            target = safe_model_path(raw_name)
            if not target or not target.exists():
                return self.send_json(404, {"error": "Model not found"})
            with STATE_LOCK:
                STATE.cfg["activeModel"] = target.name
                save_config(STATE.cfg)
            return self.send_json(200, {"ok": True, "activeModel": target.name})

        if path == "/v1/control":
            try:
                req = json.loads(body.decode("utf-8"))
            except Exception:
                return self.send_json(400, {"error": "Invalid JSON"})
            action = str(req.get("action", "")).strip()
            if action == "unload_model":
                with STATE_LOCK:
                    STATE.cfg["activeModel"] = None
                    save_config(STATE.cfg)
                return self.send_json(200, {"ok": True, "message": "Model unloaded."})
            if action == "reprobe_hw":
                hw = probe_hardware()
                with STATE_LOCK:
                    STATE.hw = hw
                    STATE.cfg["threadCount"] = hw["recommendedThreads"]
                    save_config(STATE.cfg)
                return self.send_json(200, {
                    "ok": True,
                    "message": f"Re-probed {hw['cpuModel']} ({hw['recommendedThreads']} threads).",
                    "hardware": hw,
                })
            if action == "set_threads":
                threads = max(1, min(int(req.get("threads", 1)), os.cpu_count() or 1))
                with STATE_LOCK:
                    STATE.cfg["threadCount"] = threads
                    save_config(STATE.cfg)
                return self.send_json(200, {"ok": True, "message": f"Thread count set to {threads}."})
            if action == "rotate_pair_code":
                with STATE_LOCK:
                    new_code = f"{secrets.randbelow(1_000_000):06d}"
                    STATE.cfg["pairCode"] = new_code
                    STATE.cfg["pairExpiresAt"] = time.time() + PAIR_TTL_SEC
                    save_config(STATE.cfg)
                print(f"\n[PAIR] New 6-digit pairing code (valid 10m): {new_code}\n", flush=True)
                return self.send_json(200, {"ok": True, "pairCode": new_code, "message": "Generated new 6-digit pair code."})
            if action == "restart_service":
                threading.Thread(
                    target=lambda: (time.sleep(0.5), subprocess.run(["systemctl", "--user", "restart", "hanflow-node.service"], check=False, shell=False)),
                    daemon=True,
                ).start()
                return self.send_json(200, {"ok": True, "message": "Restarting hanflow-node.service..."})
            if action == "stop_service":
                threading.Thread(
                    target=lambda: (time.sleep(0.5), subprocess.run(["systemctl", "--user", "stop", "hanflow-node.service"], check=False, shell=False)),
                    daemon=True,
                ).start()
                return self.send_json(200, {"ok": True, "message": "Stopping hanflow-node.service..."})
            return self.send_json(400, {"error": f"Unknown action: {action}"})

        if path == "/v1/transcribe":
            active_name = STATE.cfg.get("activeModel")
            model_path = safe_model_path(active_name) if active_name else None
            whisper_bin = BIN_DIR / "whisper-cli"
            if not whisper_bin.exists():
                return self.send_json(503, {"error": "whisper-cli not installed on CachyOS node"})
            if not model_path or not model_path.exists():
                return self.send_json(409, {"error": "No active Whisper model selected on CachyOS node"})
            lang = re.sub(r"[^a-zA-Z-]", "", self.headers.get("X-HF-Lang", "ko"))[:8] or "ko"
            threads = str(max(1, int(STATE.cfg.get("threadCount", STATE.hw["recommendedThreads"]))))
            with tempfile.NamedTemporaryFile(suffix=".wav", delete=False) as tf:
                tf.write(body)
                wav_path = tf.name
            try:
                res = subprocess.run(
                    [str(whisper_bin), "-m", str(model_path), "-f", wav_path, "-l", lang, "-t", threads, "-nfa", "--no-prints"],
                    capture_output=True, text=True, timeout=180, check=False, shell=False
                )
                if res.returncode != 0:
                    return self.send_json(500, {"error": (res.stderr or "whisper-cli failed")[:240]})
                return self.send_json(200, {"ok": True, "text": res.stdout.strip(), "model": model_path.name})
            finally:
                Path(wav_path).unlink(missing_ok=True)

        return self.send_json(404, {"error": "Not found"})


def main():
    global STATE
    port = int(os.environ.get("HANFLOW_NODE_PORT", "${safePort}"))
    MODELS_DIR.mkdir(parents=True, exist_ok=True)
    STATE = NodeState(port)
    STATE.start_mdns()
    httpd = ThreadingHTTPServer(("0.0.0.0", port), HanFlowHandler)
    ctx = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
    ctx.load_cert_chain(str(CERTS_DIR / "server.crt"), str(CERTS_DIR / "server.key"))
    httpd.socket = ctx.wrap_socket(httpd.socket, server_side=True)
    print(f"========================================", flush=True)
    print(f" HanFlow LAN Node READY on https://{detect_lan_ip()}:{port}", flush=True)
    print(f" CPU: {STATE.hw['cpuModel']} ({STATE.hw['physicalCores']}C, threads={STATE.hw['recommendedThreads']})", flush=True)
    print(f" RAM: {STATE.hw['ramAvailMb']} MB free / {STATE.hw['ramTotalMb']} MB total", flush=True)
    print(f" Recommended Model: {STATE.hw['recommendedModel']}", flush=True)
    print(f" TLS Fingerprint: {STATE.cert_fp}", flush=True)
    if STATE.pairing_open():
        print(f" Pair Code (10m): {STATE.cfg['pairCode']}", flush=True)
    print(f"========================================", flush=True)
    try:
        httpd.serve_forever()
    finally:
        STATE.stop_mdns()


if __name__ == "__main__":
    main()
PY_EOF
chmod 755 "${'$'}NODE_DIR/server.py"

echo "[6/6] Enabling user systemd service & LAN firewall rule..."
cat <<EOF > "${'$'}SYSTEMD_DIR/hanflow-node.service"
[Unit]
Description=HanFlow LAN AI Node (CachyOS portable)
After=network-online.target avahi-daemon.service
Wants=network-online.target

[Service]
Type=simple
Environment=HANFLOW_NODE_PORT=${safePort}
ExecStart=/usr/bin/python3 %h/hanflow-node/server.py
Restart=on-failure
RestartSec=3

[Install]
WantedBy=default.target
EOF

if command -v ufw >/dev/null 2>&1 && sudo ufw status | grep -q "Status: active"; then
  sudo ufw allow from 192.168.0.0/16 to any port "${safePort}" proto tcp >/dev/null 2>&1 || true
  sudo ufw allow from 10.0.0.0/8 to any port "${safePort}" proto tcp >/dev/null 2>&1 || true
  sudo ufw allow from 172.16.0.0/12 to any port "${safePort}" proto tcp >/dev/null 2>&1 || true
  sudo ufw allow 5353/udp >/dev/null 2>&1 || true
fi

systemctl --user daemon-reload
systemctl --user enable --now hanflow-node.service
loginctl enable-linger "${'$'}USER" >/dev/null 2>&1 || true

sleep 1.2
PAIR_CODE="${'$'}(python3 -c 'import json, pathlib; p=pathlib.Path.home()/".config/hanflow-node/config.json"; print(json.loads(p.read_text()).get("pairCode",""))' 2>/dev/null || echo "")"
echo ""
echo "========================================="
echo " HanFlow LAN Node is LIVE!"
echo " Host:        ${'$'}LAN_IP:${safePort} (${'$'}HOST_NAME.local)"
echo " mDNS:        _hanflow._tcp.local."
echo " Pair Code:   ${'$'}PAIR_CODE"
echo " TLS SHA-256: ${'$'}CERT_FP"
echo " Logs:        journalctl --user -u hanflow-node -f"
echo "========================================="
"""
    }
}
