#!/usr/bin/env python3
"""Sarkestur masaustu penceresi: Java sunucusunu baslatir, arayuzu WebKit ile acar.
GNOME medya kontrolleri (MPRIS), medya tuslari, calarken uykuyu engelleme burada."""
import json
import os
import shutil
import subprocess
import sys
import threading
import time
import urllib.request

import gi

gi.require_version("Gtk", "4.0")
gi.require_version("WebKit", "6.0")
from gi.repository import Gio, GLib, Gtk, WebKit  # noqa: E402

APP_ID = "com.tarik.Sarkestur"
HERE = os.path.dirname(os.path.abspath(__file__))
CFG = os.path.join(GLib.get_user_config_dir(), "sarkestur")
CACHE = os.path.join(GLib.get_user_cache_dir(), "sarkestur", "mpris")
LOG = os.path.join(GLib.get_user_cache_dir(), "sarkestur", "sunucu.log")


def find_jar():
    for p in (os.path.join(HERE, "Sarkestur.jar"), os.path.join(HERE, "build", "Sarkestur.jar")):
        if os.path.isfile(p):
            return p
    return None


def find_java():
    # install.sh Java'yı bilgisayarda bulamadıysa buraya indirir
    inen = os.path.join(os.environ.get("XDG_DATA_HOME") or os.path.expanduser("~/.local/share"), "sarkestur-java", "bin", "java")
    if os.path.isfile(inen):
        return inen
    jh = os.environ.get("JAVA_HOME")
    if jh and os.path.isfile(os.path.join(jh, "bin", "java")):
        return os.path.join(jh, "bin", "java")
    return shutil.which("java")


MPRIS_XML = """
<node>
  <interface name="org.mpris.MediaPlayer2">
    <method name="Raise"/><method name="Quit"/>
    <property name="CanQuit" type="b" access="read"/>
    <property name="CanRaise" type="b" access="read"/>
    <property name="HasTrackList" type="b" access="read"/>
    <property name="Identity" type="s" access="read"/>
    <property name="DesktopEntry" type="s" access="read"/>
    <property name="SupportedUriSchemes" type="as" access="read"/>
    <property name="SupportedMimeTypes" type="as" access="read"/>
  </interface>
  <interface name="org.mpris.MediaPlayer2.Player">
    <method name="Next"/><method name="Previous"/><method name="Pause"/>
    <method name="PlayPause"/><method name="Stop"/><method name="Play"/>
    <method name="Seek"><arg direction="in" name="Offset" type="x"/></method>
    <method name="SetPosition"><arg direction="in" name="TrackId" type="o"/><arg direction="in" name="Position" type="x"/></method>
    <method name="OpenUri"><arg direction="in" name="Uri" type="s"/></method>
    <signal name="Seeked"><arg name="Position" type="x"/></signal>
    <property name="PlaybackStatus" type="s" access="read"/>
    <property name="LoopStatus" type="s" access="readwrite"/>
    <property name="Rate" type="d" access="readwrite"/>
    <property name="Shuffle" type="b" access="readwrite"/>
    <property name="Metadata" type="a{sv}" access="read"/>
    <property name="Volume" type="d" access="readwrite"/>
    <property name="Position" type="x" access="read"/>
    <property name="MinimumRate" type="d" access="read"/>
    <property name="MaximumRate" type="d" access="read"/>
    <property name="CanGoNext" type="b" access="read"/>
    <property name="CanGoPrevious" type="b" access="read"/>
    <property name="CanPlay" type="b" access="read"/>
    <property name="CanPause" type="b" access="read"/>
    <property name="CanSeek" type="b" access="read"/>
    <property name="CanControl" type="b" access="read"/>
  </interface>
</node>
"""


class Mpris:
    """GNOME'un ust cubugundaki medya kutusu ve klavyedeki medya tuslari."""

    def __init__(self, app):
        self.app = app
        self.conn = None
        self.meta = {}
        self.playing = False
        self.pos = 0.0
        self.pos_at = time.monotonic()
        self.length = 0.0
        self.shuffle = False
        self.repeat = 0
        self.art_file = None
        self.node = Gio.DBusNodeInfo.new_for_xml(MPRIS_XML)
        Gio.bus_own_name(Gio.BusType.SESSION, "org.mpris.MediaPlayer2.sarkestur",
                         Gio.BusNameOwnerFlags.NONE, self._on_bus, None, None)

    def _on_bus(self, conn, _name):
        self.conn = conn
        reg = getattr(conn, "register_object_with_closures2", None) or conn.register_object
        for iface in self.node.interfaces:
            reg("/org/mpris/MediaPlayer2", iface, self._call, self._get, self._set)

    # --- D-Bus
    def _call(self, _conn, _sender, _path, _iface, method, params, inv):
        a = self.app
        if method == "Raise":
            a.raise_window()
        elif method == "Quit":
            a.quit_app()
        elif method in ("PlayPause", "Play", "Pause", "Stop", "Next", "Previous"):
            a.js_cmd({"PlayPause": "playpause", "Play": "play", "Pause": "pause", "Stop": "stop",
                      "Next": "next", "Previous": "prev"}[method])
        elif method == "Seek":
            a.js_cmd("seekby", params.unpack()[0] / 1e6)
        elif method == "SetPosition":
            a.js_cmd("seek", params.unpack()[1] / 1e6)
        inv.return_value(None)

    def position(self):
        p = self.pos + (time.monotonic() - self.pos_at if self.playing else 0)
        return max(0.0, min(p, self.length) if self.length else p)

    def _get(self, _conn, _sender, _path, _iface, prop):
        has = bool(self.meta)
        v = {
            "CanQuit": GLib.Variant("b", True), "CanRaise": GLib.Variant("b", True),
            "HasTrackList": GLib.Variant("b", False), "Identity": GLib.Variant("s", "Şarkestur"),
            "DesktopEntry": GLib.Variant("s", APP_ID),
            "SupportedUriSchemes": GLib.Variant("as", []), "SupportedMimeTypes": GLib.Variant("as", []),
            "PlaybackStatus": GLib.Variant("s", ("Playing" if self.playing else "Paused") if has else "Stopped"),
            "LoopStatus": GLib.Variant("s", ["None", "Playlist", "Track"][self.repeat]),
            "Rate": GLib.Variant("d", 1.0), "Shuffle": GLib.Variant("b", self.shuffle),
            "Metadata": self._metadata(), "Volume": GLib.Variant("d", 1.0),
            "Position": GLib.Variant("x", int(self.position() * 1e6)),
            "MinimumRate": GLib.Variant("d", 1.0), "MaximumRate": GLib.Variant("d", 1.0),
            "CanGoNext": GLib.Variant("b", has), "CanGoPrevious": GLib.Variant("b", has),
            "CanPlay": GLib.Variant("b", has), "CanPause": GLib.Variant("b", has),
            "CanSeek": GLib.Variant("b", has), "CanControl": GLib.Variant("b", True),
        }
        return v.get(prop)

    def _set(self, _conn, _sender, _path, _iface, prop, value):
        if prop == "Shuffle":
            self.app.js_cmd("shuffle", bool(value.unpack()))
        return True

    def _metadata(self):
        m = self.meta
        if not m:
            return GLib.Variant("a{sv}", {"mpris:trackid": GLib.Variant("o", "/org/mpris/MediaPlayer2/TrackList/NoTrack")})
        d = {
            "mpris:trackid": GLib.Variant("o", "/com/tarik/sarkestur/t" + "".join(
                c if c.isalnum() else "_" for c in m.get("id", "x"))),
            "xesam:title": GLib.Variant("s", m.get("title", "")),
            "xesam:artist": GLib.Variant("as", [m.get("artist", "")] if m.get("artist") else []),
            "xesam:url": GLib.Variant("s", "https://www.youtube.com/watch?v=" + m.get("id", "")),
        }
        if self.length:
            d["mpris:length"] = GLib.Variant("x", int(self.length * 1e6))
        if self.art_file:
            d["mpris:artUrl"] = GLib.Variant("s", "file://" + self.art_file)
        return GLib.Variant("a{sv}", d)

    def _changed(self, *props):
        if not self.conn:
            return
        ch = {p: self._get(None, None, None, None, p) for p in props}
        self.conn.emit_signal(None, "/org/mpris/MediaPlayer2", "org.freedesktop.DBus.Properties",
                              "PropertiesChanged",
                              GLib.Variant("(sa{sv}as)", ("org.mpris.MediaPlayer2.Player", ch, [])))

    # --- arayuzden gelenler
    def set_meta(self, m):
        if not m.get("id"):
            self.meta = {}
            self.art_file = None
            self._changed("Metadata", "PlaybackStatus", "CanGoNext", "CanGoPrevious", "CanPlay", "CanPause", "CanSeek")
            return
        self.meta = m
        self.length = float(m.get("length") or 0)
        self.pos = 0
        self.pos_at = time.monotonic()
        self.art_file = None
        self._changed("Metadata", "PlaybackStatus", "CanGoNext", "CanGoPrevious", "CanPlay", "CanPause", "CanSeek")
        vid = m["id"]
        url = m.get("art")
        if url:
            threading.Thread(target=self._fetch_art, args=(vid, url), daemon=True).start()

    def _fetch_art(self, vid, url):
        try:
            os.makedirs(CACHE, exist_ok=True)
            path = os.path.join(CACHE, "".join(c if c.isalnum() or c in "-_" else "_" for c in vid) + ".jpg")
            if not os.path.isfile(path):
                req = urllib.request.Request(url, headers={"User-Agent": "Mozilla/5.0"})
                with urllib.request.urlopen(req, timeout=10) as r:
                    data = r.read()
                with open(path + ".part", "wb") as f:
                    f.write(data)
                os.replace(path + ".part", path)
            # eski kapaklari temizle
            files = sorted((os.path.join(CACHE, f) for f in os.listdir(CACHE)), key=os.path.getmtime)
            for f in files[:-40]:
                os.remove(f)

            def apply():
                if self.meta.get("id") == vid:
                    self.art_file = path
                    self._changed("Metadata")
                return False
            GLib.idle_add(apply)
        except Exception as e:  # noqa: BLE001
            print("kapak alinamadi:", e, file=sys.stderr)

    def set_state(self, playing, pos, shuffle, repeat):
        changed = playing != self.playing
        self.playing = playing
        self.pos = float(pos or 0)
        self.pos_at = time.monotonic()
        self.shuffle = bool(shuffle)
        self.repeat = int(repeat or 0)
        self._changed("PlaybackStatus", "Shuffle", "LoopStatus")
        return changed

    def set_pos(self, pos, length):
        jump = abs(self.position() - float(pos or 0)) > 2.5
        self.pos = float(pos or 0)
        self.pos_at = time.monotonic()
        if length and abs(float(length) - self.length) > 1:
            self.length = float(length)
            self._changed("Metadata")
        if jump and self.conn:
            self.conn.emit_signal(None, "/org/mpris/MediaPlayer2", "org.mpris.MediaPlayer2.Player", "Seeked",
                                  GLib.Variant("(x)", (int(self.pos * 1e6),)))


class App(Gtk.Application):
    def __init__(self):
        super().__init__(application_id=APP_ID, flags=Gio.ApplicationFlags.DEFAULT_FLAGS)
        self.win = None
        self.view = None
        self.proc = None
        self.base = None
        self.mpris = None
        self.inhibit_cookie = 0
        self.closing = False

    # --- sunucu
    def start_server(self):
        jar, java = find_jar(), find_java()
        if not jar or not java:
            return "Java ya da Sarkestur.jar bulunamadı."
        os.makedirs(os.path.dirname(LOG), exist_ok=True)
        log = open(LOG, "w")
        self.proc = subprocess.Popen([java, "-Xss2m", "-XX:+UseSerialGC", "-Xmx512m", "-jar", jar, "--no-open"],
                                     stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=log, text=True)
        deadline = time.time() + 40
        while time.time() < deadline:
            line = self.proc.stdout.readline()
            if not line:
                return "Sunucu başlatılamadı."
            if line.startswith("SARKESTUR "):
                _, port, token = line.split()
                self.base = "http://127.0.0.1:%s/" % port
                threading.Thread(target=self._drain, daemon=True).start()
                return "http://127.0.0.1:%s/?k=%s" % (port, token)
        return "Sunucu zamanında açılmadı."

    def _drain(self):
        for _ in self.proc.stdout:
            pass

    def stop_server(self):
        if self.proc and self.proc.poll() is None:
            try:
                self.proc.stdin.close()
                self.proc.wait(3)
            except Exception:  # noqa: BLE001
                self.proc.kill()

    # --- pencere
    def do_activate(self):
        if self.win:
            self.win.present()
            return
        url = self.start_server()
        self.win = Gtk.ApplicationWindow(application=self, title="Şarkestur")
        self.win.set_icon_name(APP_ID)
        geo = self._load_geo()
        self.win.set_default_size(geo.get("w", 1280), geo.get("h", 840))
        if geo.get("max"):
            self.win.maximize()
        self.win.set_size_request(400, 520)

        if not url.startswith("http"):
            lbl = Gtk.Label(label=url + "\n\nJava 17 ya da üstü kurulu olmalı.")
            lbl.set_margin_top(40)
            self.win.set_child(lbl)
            self.win.present()
            return

        ucm = WebKit.UserContentManager()
        ucm.register_script_message_handler("sarkestur", None)
        ucm.connect("script-message-received::sarkestur", self._on_msg)
        session = WebKit.NetworkSession.new_ephemeral()
        self.view = WebKit.WebView(user_content_manager=ucm, network_session=session)
        s = self.view.get_settings()
        s.set_property("media-playback-requires-user-gesture", False)
        s.set_property("javascript-can-access-clipboard", True)
        s.set_property("enable-developer-extras", bool(os.environ.get("SARKESTUR_DEBUG")))
        s.set_property("enable-back-forward-navigation-gestures", False)
        self.view.connect("decide-policy", self._on_policy)
        self.view.connect("context-menu", lambda *a: not os.environ.get("SARKESTUR_DEBUG"))
        self.view.connect("web-process-terminated", self._on_crash)
        self.view.connect("notify::title", self._on_title)
        self.view.set_background_color(self._bg_color(Gtk.Settings.get_default().get_property("gtk-application-prefer-dark-theme")))
        self.win.set_child(self.view)
        self.win.connect("close-request", self._on_close)
        self.view.load_uri(url)
        self.mpris = Mpris(self)
        self.win.present()

    @staticmethod
    def _bg_color(dark):
        gi.require_version("Gdk", "4.0")
        from gi.repository import Gdk
        c = Gdk.RGBA()
        c.parse("#0E0E11" if dark else "#FAFAFC")
        return c

    def _on_title(self, view, _p):
        t = view.get_title()
        if t:
            self.win.set_title(t)

    def _on_policy(self, _view, decision, kind):
        if kind in (WebKit.PolicyDecisionType.NAVIGATION_ACTION, WebKit.PolicyDecisionType.NEW_WINDOW_ACTION):
            uri = decision.get_navigation_action().get_request().get_uri()
            if self.base and not uri.startswith(self.base) and not uri.startswith("about:"):
                decision.ignore()
                try:
                    Gio.AppInfo.launch_default_for_uri(uri, None)
                except GLib.Error:
                    pass
                return True
        return False

    def _on_crash(self, _view, _reason):
        if not self.closing and self.base:
            GLib.timeout_add(500, lambda: (self.view.load_uri(self.base), False)[1])

    def _on_msg(self, _ucm, value):
        try:
            m = json.loads(value.to_string())
        except Exception:  # noqa: BLE001
            return
        t = m.get("type")
        if t == "meta":
            self.mpris.set_meta(m)
        elif t == "state":
            self.mpris.set_state(m.get("playing"), m.get("pos"), m.get("shuffle"), m.get("repeat"))
            self._inhibit(bool(m.get("playing")) and bool(self.mpris.meta))
        elif t == "pos":
            self.mpris.set_pos(m.get("pos"), m.get("length"))
        elif t == "theme":
            dark = bool(m.get("dark"))
            Gtk.Settings.get_default().set_property("gtk-application-prefer-dark-theme", dark)
            self.view.set_background_color(self._bg_color(dark))

    def _inhibit(self, on):
        if on and not self.inhibit_cookie:
            self.inhibit_cookie = self.inhibit(self.win, Gtk.ApplicationInhibitFlags.SUSPEND, "Müzik çalıyor")
        elif not on and self.inhibit_cookie:
            self.uninhibit(self.inhibit_cookie)
            self.inhibit_cookie = 0

    def js_cmd(self, cmd, arg=None):
        if self.view:
            self.view.evaluate_javascript("window.sarkestur && window.sarkestur.cmd(%s, %s)" % (
                json.dumps(cmd), json.dumps(arg)), -1, None, None, None, None)

    def raise_window(self):
        if self.win:
            self.win.present()

    # --- kapanis: once kitapligi kaydet
    def _on_close(self, _win):
        if self.closing:
            return False
        self.closing = True
        self._save_geo()
        done = {"v": False}

        def finish(*_a):
            if done["v"]:
                return False
            done["v"] = True
            self.stop_server()
            self.win.destroy()
            self.quit()
            return False
        self.view.evaluate_javascript("window.sarkestur ? window.sarkestur.flush() : true", -1, None, None, None,
                                      lambda *_a: finish())
        GLib.timeout_add(2500, finish)
        return True

    def quit_app(self):
        if self.win:
            self.win.close()
        else:
            self.quit()

    def _load_geo(self):
        try:
            with open(os.path.join(CFG, "window.json")) as f:
                return json.load(f)
        except Exception:  # noqa: BLE001
            return {}

    def _save_geo(self):
        try:
            os.makedirs(CFG, exist_ok=True)
            g = {"w": self.win.get_width(), "h": self.win.get_height(), "max": self.win.is_maximized()}
            if g["max"]:
                old = self._load_geo()
                g["w"], g["h"] = old.get("w", 1280), old.get("h", 840)
            with open(os.path.join(CFG, "window.json"), "w") as f:
                json.dump(g, f)
        except Exception:  # noqa: BLE001
            pass


if __name__ == "__main__":
    GLib.set_application_name("Şarkestur")
    GLib.set_prgname(APP_ID)
    app = App()
    try:
        sys.exit(app.run(sys.argv))
    finally:
        app.stop_server()
