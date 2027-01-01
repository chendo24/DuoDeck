"""Manually started, time-limited local transfer of the single release APK."""
import hashlib
import http.client
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import ipaddress
from pathlib import Path
import re
import secrets
import socket
import sys
import threading
import time

HERE = Path(__file__).resolve().parent
QR = HERE / "segno-1.6.6-py3-none-any.whl"
if hashlib.sha256(QR.read_bytes()).hexdigest() != "28c7d081ed0cf935e0411293a465efd4d500704072cdb039778a2ab8736190c7":
    raise ValueError("QR-bibliotheek gewijzigd")
sys.path.insert(0, str(QR))
import segno

RELEASE = HERE.parent / "dist"
APK = (RELEASE / "DuoShop.apk").read_bytes()
DIGEST = hashlib.sha256(APK).hexdigest()
if (RELEASE / "DuoShop.apk.sha256").read_text("utf-8-sig").split() != [DIGEST, "DuoShop.apk"]:
    raise ValueError("De APK komt niet overeen met de meegeleverde controlesom.")
guide = (HERE.parent / "ZO-BEGIN-JE.txt").read_text("utf-8-sig")
version = re.match(r"DuoShop ([0-9]+(?:\.[0-9]+){1,3})\s", guide)
TITLE = "DuoShop  •  " + (version.group(1) if version else "Android")
PATH = "/" + secrets.token_urlsafe(12) + "/DuoShop.apk"
PRIVATE = [ipaddress.ip_network(n) for n in ("192.168.0.0/16", "10.0.0.0/8", "172.16.0.0/12")]


def local(addr):
    return any(ipaddress.ip_address(addr) in network for network in PRIVATE)


class SendApk(BaseHTTPRequestHandler):
    def log_message(self, *args):
        pass

    def setup(self):
        super().setup()
        self.connection.settimeout(4)

    def do_GET(self):
        peer = self.client_address[0]
        if self.path != PATH or not (local(peer) or peer == "127.0.0.1"):
            self.send_error(404)
            return
        self.send_response(200)
        self.send_header("Content-Type", "application/vnd.android.package-archive")
        self.send_header("Content-Disposition", 'attachment; filename="DuoShop.apk"')
        self.send_header("Content-Length", str(len(APK)))
        self.send_header("Cache-Control", "no-store")
        self.send_header("X-Content-Type-Options", "nosniff")
        self.end_headers()
        if self.command == "GET":
            self.connection.settimeout(60)
            mv = memoryview(APK)
            try:
                for off in range(0, len(mv), 65536):
                    self.wfile.write(mv[off:off + 65536])
                self.wfile.flush()
            except (BrokenPipeError, ConnectionResetError, TimeoutError, OSError):
                pass

    do_HEAD = do_GET


def serve(addr):
    srv = ThreadingHTTPServer((addr, 0), SendApk)
    threading.Thread(target=srv.serve_forever, daemon=True).start()
    return srv, f"http://{addr}:{srv.server_port}{PATH}"


def qr_data(url):
    return segno.make_qr(url, error="m").png_data_uri(scale=6, border=4).split(",", 1)[1]


def selftest():
    srv, url = serve("127.0.0.1")
    try:
        assert len(qr_data(url)) > 60
        for path, method, status in [("/", "GET", 404), ("/Tests.apk", "GET", 404),
                                     (PATH, "HEAD", 200), (PATH, "GET", 200)]:
            conn = http.client.HTTPConnection(*srv.server_address, timeout=3)
            conn.request(method, path)
            response = conn.getresponse()
            assert response.status == status
            data = response.read()
            if status == 200:
                assert data == (APK if method == "GET" else b"")
            conn.close()
        print("OK", version.group(1) if version else "Android", "- loopback, QR, 404, HEAD, APK SHA256", DIGEST)
    finally:
        srv.shutdown()
        srv.server_close()


def window():
    import tkinter as tk
    from tkinter import ttk, messagebox
    try:
        infos = socket.getaddrinfo(socket.gethostname(), 0, socket.AF_INET)
    except socket.gaierror:
        infos = []
    ips = sorted({item[4][0] for item in infos if local(item[4][0])},
                 key=lambda ip: not ip.startswith("192.168."))
    app = tk.Tk()
    app.title("DuoShop  •  APK naar je Retroid")
    app.configure(bg="#f2f9fb", padx=28, pady=18)
    app.resizable(False, False)
    if not ips:
        app.withdraw()
        messagebox.showwarning("DuoShop", "Geen privénetwerk gevonden. Gebruik wifi of kopieer dist/DuoShop.apk via USB.")
        app.destroy()
        return
    def label(value, size=11, color="#20314a"):
        w = tk.Label(app, text=value, fg=color, bg="#f2f9fb", font=("Segoe UI", size), pady=4)
        w.pack()
        return w
    label(TITLE, 22, "#00786c").configure(font=("Segoe UI", 22, "bold"))
    label("Verbind de Retroid met hetzelfde vertrouwde thuisnetwerk.\nAlleen de APK wordt tien minuten gedeeld via lokaal HTTP.")
    chosen = tk.StringVar(value=ips[0])
    if len(ips) > 1:
        label("Kies het netwerkadres van deze pc", 10)
        ttk.Combobox(app, textvariable=chosen, values=ips, state="readonly").pack(pady=5)
    qr = label("")
    link = label("", 11, "#00786c")
    label("Open de link op de Retroid, of scan de code met je telefoon\nen geef de link privé door. Open daarna DuoShop.apk.", 10)
    timer = label("", 11)
    server = None
    def reset(*_):
        nonlocal server
        if server:
            old = server
            server = None
            old.shutdown()
            old.server_close()
        try:
            server, url = serve(chosen.get())
        except OSError as exc:
            qr.image = None
            qr.config(image="")
            link.config(text=f"Kan netwerkadres niet starten: {exc}")
            return
        link.config(text=url)
        qr.image = tk.PhotoImage(data=qr_data(url))
        qr.config(image=qr.image)
    chosen.trace_add("write", reset)
    end = time.monotonic() + 600
    def tick():
        remaining = int(end - time.monotonic())
        if remaining <= 0:
            app.destroy()
            return
        timer.config(text=f"Nog {remaining // 60}:{remaining % 60:02d}")
        app.after(1000, tick)
    tk.Button(app, text="Stop delen", command=app.destroy, bg="#00786c", fg="white",
              activebackground="#005f56", activeforeground="white", bd=0, padx=20, pady=9,
              font=("Segoe UI", 11, "bold")).pack(pady=6)
    try:
        reset()
        tick()
        app.mainloop()
    finally:
        if server:
            server.shutdown()
            server.server_close()


if __name__ == "__main__":
    if "--selftest" in sys.argv:
        selftest()
    else:
        window()
