#!/usr/bin/env python3
"""Ekransiz test: sunucuyu gecici veriyle baslatir, arayuzu acar, adimlari calistirip goruntu alir.
Kullanim: WAYLAND_DISPLAY=wayland-1 python3 dev/shot.py ADIMLAR.json CIKTI_KLASORU [genislik yukseklik]
Adimlar: ["js", kod] | ["wait", ms] | ["shot", ad] | ["until", ifade, ms] | ["log", ifade]"""
import json, os, subprocess, sys, time
import gi
gi.require_version("Gtk", "4.0"); gi.require_version("WebKit", "6.0")
from gi.repository import GLib, Gtk, WebKit

HERE = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
steps = json.load(open(sys.argv[1]))
out = sys.argv[2]; os.makedirs(out, exist_ok=True)
W, H = (int(sys.argv[3]), int(sys.argv[4])) if len(sys.argv) > 4 else (1280, 800)
tmp = os.environ.get("SHOT_DATA", os.path.join(out, "_data"))
env = dict(os.environ, XDG_DATA_HOME=tmp + "/data", XDG_CACHE_HOME=tmp + "/cache",
           SARKESTUR_WEB=HERE + "/web", SARKESTUR_MUSIC=tmp + "/music")
proc = subprocess.Popen(["java", "-jar", HERE + "/build/Sarkestur.jar", "--no-open"], stdin=subprocess.PIPE,
                        stdout=subprocess.PIPE, text=True, env=env)
line = proc.stdout.readline().split()
url = "http://127.0.0.1:%s/?k=%s" % (line[1], line[2])

app = Gtk.Application(application_id="dev.tarik.SarkesturShot")
state = {"i": 0}

def run(app):
    win = Gtk.ApplicationWindow(application=app, title="shot")
    win.set_default_size(W, H)
    ucm = WebKit.UserContentManager()
    ucm.register_script_message_handler("sarkestur", None)
    ucm.connect("script-message-received::sarkestur", lambda u, v: None)
    view = WebKit.WebView(user_content_manager=ucm, network_session=WebKit.NetworkSession.new_ephemeral())
    view.get_settings().set_property("media-playback-requires-user-gesture", False)
    def console(*a): pass
    win.set_child(view); win.present()
    view.load_uri(url)

    def ev(code, cb):
        def done(v, res):
            try:
                r = v.evaluate_javascript_finish(res)
                cb(r.to_string() if r and not r.is_undefined() else "")
            except GLib.Error as e:
                print("JS HATA:", e.message, "\n  ", code[:200]); cb("")
        view.evaluate_javascript(code, -1, None, None, None, done)

    def nxt():
        i = state["i"]
        if i >= len(steps):
            proc.stdin.close(); proc.wait(5); app.quit(); return False
        state["i"] += 1
        s = steps[i]
        k = s[0]
        if k == "wait":
            GLib.timeout_add(s[1], nxt)
        elif k == "js":
            ev("(()=>{" + s[1] + "})(); 1", lambda r: GLib.timeout_add(150, nxt))
        elif k == "log":
            ev("String(" + s[1] + ")", lambda r: (print("LOG", r), GLib.timeout_add(10, nxt)))
        elif k == "until":
            end = time.time() + s[2] / 1000
            def poll():
                def got(r):
                    if r == "true" or time.time() > end:
                        if r != "true": print("ZAMAN ASIMI:", s[1])
                        GLib.timeout_add(200, nxt)
                    else:
                        GLib.timeout_add(250, poll)
                ev("String(!!(" + s[1] + "))", got); return False
            poll()
        elif k == "shot":
            def snap(v, res):
                t = v.get_snapshot_finish(res)
                p = os.path.join(out, s[1] + ".png"); t.save_to_png(p); print("SHOT", p)
                GLib.timeout_add(50, nxt)
            print("boyut", view.get_width(), view.get_height())
            view.get_snapshot(WebKit.SnapshotRegion.VISIBLE, WebKit.SnapshotOptions.NONE, None, snap)
        return False
    GLib.timeout_add(2500, nxt)

app.connect("activate", run)
app.run([])
