#!/usr/bin/env python3
"""Поддельная Lyra для проверок: говорит по PROTOCOL.md и пишет remote.port в --dir.

    python3 fake_lyra.py --dir /tmp/fake [--mode normal|slow|silent|broken|vanish|huge] [--guest] [--idle] [--log файл]

slow   — приветствие и ответы с задержкой;  silent — принимает соединение и молчит;
broken — мусорные строки, чужие типы полей и события между нормальными;
vanish — обрывает соединение после первой команды и перестаёт слушать на секунду;
huge   — строка длиннее 1 МиБ в ответ на search.
"""
import argparse, base64, json, math, os, secrets, socket, struct, sys, threading, time, zlib

p = argparse.ArgumentParser()
p.add_argument("--dir", required=True)
p.add_argument("--mode", default="normal")
p.add_argument("--guest", action="store_true")
p.add_argument("--idle", action="store_true")
p.add_argument("--paused", action="store_true")
p.add_argument("--features", default="search,library,lyrics,wave,volume,like")
p.add_argument("--log")
p.add_argument("--old", action="store_true", help="прежняя Lyra: без state.wave, canShuffle, queue.total и видов в подписях")
p.add_argument("--total", type=int, help="сколько треков назвать в queue.total")
p.add_argument("--source", default="WAVE")
p.add_argument("--lines", type=int, default=33, help="сколько строк в тексте песни")
p.add_argument("--life", type=int, default=3600, help="через сколько секунд выйти самой")
args = p.parse_args()

TITLES = [("Slow Motion", "Glass Harbor", "#5a4fa8", "#2ee6c5"),
          ("Город спит, а мы всё едем по ночной набережной домой", "Северный ветер и очень длинное имя группы", "#8a2f6a", "#ffb05a"),
          ("Silver Line", "Glass Harbor", "#2b7a3c", "#d6ff3c"),
          ("Маяк", "Тихая вода", "#1f4f8a", "#8ab4ff"),
          ("Paper Planes", "Night Owls", "#8a3a22", "#ff6f91"),
          ("Зимний порт", "Glass Harbor", "#2a6a72", "#4fb2f5"),
          ("Echoes", "Aurora Field", "#44306a", "#8b7cff"),
          ("Дорога на север", "Северный ветер", "#6a5a1f", "#ffe06a")]


def png(width, height, pixel):
    raw = b"".join(b"\0" + bytes(c for x in range(width) for c in pixel(x, y)) for y in range(height))
    chunk = lambda t, d: struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d))
    return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", width, height, 8, 2, 0, 0, 0))
            + chunk(b"IDAT", zlib.compress(raw, 6)) + chunk(b"IEND", b""))


def rgb(h):
    return tuple(int(h[i:i + 2], 16) for i in (1, 3, 5))


_covers = {}


def cover(key, size):
    if (key, size) not in _covers:
        n = int(key.split("-")[-1]) % len(TITLES)
        top, bottom = rgb(TITLES[n][2]), rgb(TITLES[n][3])
        sx, sy = 0.68 + 0.02 * (n % 3), 0.27 + 0.03 * (n % 4)

        def pixel(x, y):
            u, v = x / size, y / size
            if (u - sx) ** 2 + (v - sy) ** 2 < 0.018:
                return (240, 236, 255)
            for i, base in enumerate((0.45, 0.62, 0.78)):
                if v > base + 0.045 * math.sin(u * (7 + n) + i * 2.1 + n):
                    t = 0.35 + 0.22 * i
                    color = tuple(int(bottom[k] * (1 - t) + 10 * t) for k in range(3))
                    if i == 2 or v <= (0.62, 0.78, 2)[i] + 0.045 * math.sin(u * (7 + n) + (i + 1) * 2.1 + n):
                        return color
            return tuple(int(top[k] * (1 - v * 0.5)) for k in range(3))

        _covers[(key, size)] = png(size, size, pixel)
    return _covers[(key, size)]


def track(n):
    title, artists, _, _ = TITLES[n % len(TITLES)]
    return {"id": "t%d" % n, "title": title, "artists": artists, "album": "Альбом %d" % (n % 3 + 1),
            "durationMs": 243000 - n * 7000 % 60000, "cover": "c-%d" % n, "like": "LIKE" if n == 0 else "NONE",
            "explicit": n % len(TITLES) == 2}


LINES = ["Город засыпает, гаснут окна одно за одним", "Я иду по набережной, свет от фонарей такой тёплый",
         "Ты говорила, что вернёшься до рассвета", "Но рассвет пришёл, а ты осталась где-то там",
         "Тише, тише, ветер, не буди тишину", "Пусть она играет с нами в прятки до утра", "",
         "Медленно плывут огни по чёрной воде", "Медленно кружится снег над головой",
         "Я запомню этот город только таким", "Только с этой песней, только с тобой"]


class Player:
    def __init__(self):
        self.lock = threading.RLock()
        self.queue = [track(i) for i in range(8)]
        self.index = 0
        self.playing = not args.paused
        self.position = 7000
        self.since = time.time()
        self.volume, self.muted, self.repeat, self.shuffle = 0.8, False, "OFF", False
        self.source = args.source
        # character в Lyra есть всегда: DEFAULT — «не выбран».
        self.wave = {"activity": None, "mood": "CALM", "character": "DEFAULT", "language": None}
        self.idle = args.idle

    def now(self):
        pos = self.position + (int((time.time() - self.since) * 1000) if self.playing else 0)
        return min(pos, self.current()["durationMs"])

    def current(self):
        return self.queue[self.index]

    def move(self, position=None):
        self.position = self.now() if position is None else position
        self.since = time.time()

    def state(self):
        t = None if self.idle else self.current()
        n = self.index if t is None else int(t["cover"].split("-")[1]) % len(TITLES)
        new = {} if args.old else {"wave": dict(self.wave), "canShuffle": self.source != "WAVE"}
        return {**new, "event": "state", "track": t, "playing": self.playing and not self.idle, "buffering": False,
                "positionMs": 0 if self.idle else self.now(), "durationMs": 0 if self.idle else t["durationMs"],
                "volume": 0 if self.muted else self.volume, "muted": self.muted, "repeat": self.repeat, "shuffle": self.shuffle,
                "canLike": not args.guest, "source": {"kind": self.source},
                "colors": {"background": TITLES[n][2], "accent": "#2EE6C5"}, "error": None, "extra": [1, 2]}

    def queue_event(self):
        new = {} if args.old else {"total": 0 if self.idle else args.total or len(self.queue)}
        return {**new, "event": "queue", "index": -1 if self.idle else self.index,
                "items": [] if self.idle else self.queue, "offset": 0}


player = Player()
token = secrets.token_hex(16)
clients = []
log_file = open(args.log, "a", encoding="utf-8") if args.log else None


def log(text):
    if log_file:
        log_file.write(text + "\n")
        log_file.flush()


class Conn:
    def __init__(self, sock):
        self.sock, self.lock, self.lists, self.next = sock, threading.Lock(), {}, 1
        self.busy = 0

    def send(self, obj):
        data = obj if isinstance(obj, bytes) else (json.dumps(obj, ensure_ascii=False) + "\n").encode()
        with self.lock:
            try:
                self.sock.sendall(data)
            except OSError:
                pass

    def make_list(self, items, **extra):
        number = self.next
        self.next += 1
        self.lists[number] = items
        return dict(list=number, items=items, **extra)


def broadcast(queue=False):
    for c in list(clients):
        c.send(player.state())
        if queue:
            c.send(player.queue_event())


def item(kind, n, title=None, subtitle=None):
    t = track(n)
    d = {"kind": kind, "ref": "%s-%d" % (kind.lower(), n), "title": title or t["title"],
         "subtitle": subtitle or t["artists"], "cover": "c-%d" % n}
    if kind == "TRACK":
        d["track"] = t
    return d


def handle(c, m):
    do = m.get("do")
    ok = {"id": m.get("id"), "ok": True}
    fail = lambda code, text: {"id": m.get("id"), "ok": False, "error": code, "message": text}
    with player.lock:
        if do in ("toggle", "play", "next", "previous", "seek") and not player.queue:
            return c.send(fail("not_found", "Очередь пуста"))
        if do == "search" and m.get("query") == "занято" and c.busy < 2:
            c.busy += 1
            return c.send(fail("busy", "Lyra занята"))
        if do in ("toggle", "play", "pause"):
            player.move()
            player.playing = not player.playing if do == "toggle" else do == "play"
            player.idle = False
        elif do in ("next", "previous"):
            player.index = (player.index + (1 if do == "next" else -1)) % len(player.queue)
            player.move(0)
            c.send(ok)
            broadcast(True)
            return
        elif do == "seek":
            player.move(m["positionMs"])
        elif do == "volume":
            player.volume = m["value"]
        elif do == "mute":
            player.muted = m["value"]
        elif do == "repeat":
            player.repeat = m["value"]
        elif do == "shuffle":
            if player.source == "WAVE":
                return c.send(fail("failed", "Во время волны не действует"))
            player.shuffle = m["value"]
        elif do == "like":
            if args.guest:
                return c.send(fail("login", "Войдите в аккаунт в Lyra"))
            for t in player.queue:
                if t["id"] == m.get("track", player.current()["id"]):
                    t["like"] = m["value"]
        elif do in ("queue.skip", "queue.remove", "queue.move"):
            i = m.get("index", m.get("from", -1))
            if not 0 <= i < len(player.queue) or player.queue[i]["id"] != m.get("track"):
                return c.send(fail("not_found", "Очередь уже изменилась"))
            current = player.current()
            if do == "queue.skip":
                player.index = i
                player.move(0)
                player.playing = True
            else:
                moved = player.queue.pop(i)
                if do == "queue.move":
                    player.queue.insert(m["to"], moved)
                if current in player.queue:
                    player.index = player.queue.index(current)
            c.send(ok)
            broadcast(True)
            return
        elif do in ("queue.next", "queue.add"):
            n = int(m["track"][1:])
            player.queue.insert(player.index + 1 if do == "queue.next" else len(player.queue), track(n))
            c.send(ok)
            broadcast(True)
            return
        elif do == "wave":
            for name in player.wave:
                if name in m:
                    player.wave[name] = m[name] or ("DEFAULT" if name == "character" else None)
            player.idle, player.playing, player.source = False, True, "WAVE"
            player.queue = [track(i) for i in (3, 5, 1, 7, 2, 0, 4, 6)]
            player.index = 0
            player.move(0)
            c.send(ok)
            broadcast(True)
            return
        elif do == "search":
            if args.mode == "huge":
                return c.send(b'{"id":%d,"ok":true,"items":"' % m["id"] + b"x" * 1200000 + b'"}\n')
            kind = m.get("filter", "ALL")
            if m.get("query") == "пусто":
                return c.send(dict(ok, **c.make_list([])))
            kinds = {"SONGS": ["TRACK"], "VIDEOS": ["TRACK"], "ALBUMS": ["ALBUM"], "ARTISTS": ["ARTIST"],
                     "PLAYLISTS": ["PLAYLIST"], "ALL": ["ARTIST", "TRACK", "TRACK", "TRACK", "ALBUM", "PLAYLIST"]}[kind]
            found = [item(kinds[i % len(kinds)], 8 + i) for i in range(12)]
            if not args.old:  # как Lyra: подпись уже начинается с вида
                for x in found:
                    if x["kind"] == "ALBUM":
                        x["subtitle"] = "Сингл · " + x["subtitle"] + " · 2024"
                    elif x["kind"] == "PLAYLIST":
                        x["subtitle"] = "Плейлист · 32 трека"
            return c.send(dict(ok, **c.make_list(found)))
        elif do == "library":
            if args.guest:
                return c.send(fail("login", "Войдите в аккаунт в Lyra"))
            found = [item("LIKED", 0, "Мне нравится", "148 треков")]
            found += [item("PLAYLIST", i + 1, name, ("" if args.old else "Плейлист · ") + "%d треков" % (12 + i * 7)) for i, name in
                      enumerate(["Для стройки", "Ночная дорога", "Шахта и фонк", "Спокойное", "Зима 2026"])]
            return c.send(dict(ok, **c.make_list(found)))
        elif do == "open":
            found = [item("TRACK", i) for i in range(2, 14)]
            return c.send(dict(ok, **c.make_list(found, title="Ночная дорога")))
        elif do == "playFrom":
            found = c.lists.get(m.get("list"))
            if not found or not 0 <= m.get("index", -1) < len(found) or "track" not in found[m["index"]]:
                return c.send(fail("not_found", "Список устарел"))
            player.queue = [x["track"] for x in found if "track" in x]
            player.index = player.queue.index(found[m["index"]]["track"])
            player.idle, player.playing, player.source = False, True, "PLAYLIST"
            player.move(0)
            c.send(ok)
            broadcast(True)
            return
        elif do == "lyrics":
            n = int(m["track"][1:]) % len(TITLES)
            if n == 2:
                return c.send(fail("not_found", "Текста для этой песни нет"))
            if n == 3:
                return c.send(dict(ok, text="\n".join(LINES * 3)))
            return c.send(dict(ok, synced=[{"ms": 2000 + i * 5200, "text": t} for i, t in enumerate((LINES * (args.lines // len(LINES) + 1))[:args.lines])]))
        elif do == "cover":
            return c.send(dict(ok, png=base64.b64encode(cover(m["key"], max(64, min(512, m["size"])))).decode()))
        elif do == "show":
            pass
        else:
            return c.send(fail("unknown", "Lyra не знает этой команды"))
    c.send(ok)
    broadcast()


def serve(sock):
    sock.settimeout(2)
    buffer = b""
    c = Conn(sock)
    try:
        if args.mode == "silent":
            time.sleep(600)
        while b"\n" not in buffer:
            chunk = sock.recv(4096)
            if not chunk:
                return
            buffer += chunk
        line, buffer = buffer.split(b"\n", 1)
        hello = json.loads(line)
        if not secrets.compare_digest(str(hello.get("token", "")), token):
            log("bad token")
            return
        log("hello " + hello.get("client", ""))
        if args.mode == "slow":
            time.sleep(1.5)
        c.send({"hello": 1, "app": "0.1.8", "features": args.features.split(","), "future": {}})
        sock.settimeout(None)
        if args.mode == "broken":
            c.send(b"not json at all\n\n[1,2]\n{\"event\":\"state\",\"track\":5,\"volume\":\"x\",\"colors\":7}\n")
            c.send(b"{\"event\":\"queue\",\"items\":[1,null,{}],\"index\":\"a\"}\n{\"event\":\"nothing\"}\n")
            c.send(b"{\"id\":999999,\"ok\":true}\n\xff\xfe\n")
        c.send(player.state())
        c.send(player.queue_event())
        clients.append(c)
        while True:
            while b"\n" in buffer:
                line, buffer = buffer.split(b"\n", 1)
                if len(line) > 65536:
                    log("line too long")
                    return
                m = json.loads(line)
                if m.get("do") != "cover":
                    log(line.decode())
                if args.mode == "vanish":
                    os._exit(0)
                if args.mode == "slow":
                    threading.Timer(1.5, handle, (c, m)).start()
                else:
                    handle(c, m)
            chunk = sock.recv(65536)
            if not chunk:
                return
            buffer += chunk
    except (OSError, ValueError) as e:
        log("error %s" % e)
    finally:
        if c in clients:
            clients.remove(c)
        sock.close()


def ticker():
    last = time.time()
    while True:
        time.sleep(0.2)
        with player.lock:
            if not player.idle and player.playing and player.now() >= player.current()["durationMs"]:
                player.index = (player.index + 1) % len(player.queue)
                player.move(0)
                broadcast(True)
            if time.time() - last >= 5:
                last = time.time()
                broadcast()


def main():
    os.makedirs(args.dir, exist_ok=True)
    server = socket.socket()
    server.bind(("127.0.0.1", 0))
    server.listen(8)
    path = os.path.join(args.dir, "remote.port")
    with open(path + ".tmp", "w") as f:
        f.write("%d\n%s\n%d\n" % (server.getsockname()[1], token, os.getpid()))
    os.replace(path + ".tmp", path)
    threading.Thread(target=ticker, daemon=True).start()
    threading.Timer(args.life, lambda: os._exit(0)).start()
    print("ready", flush=True)
    while True:
        sock, _ = server.accept()
        threading.Thread(target=serve, args=(sock,), daemon=True).start()


main()
