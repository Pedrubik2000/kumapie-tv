import json
import re
import os

import yt_dlp


CHANNEL = re.compile(r"(https?://(?:www\.|m\.)?youtube\.com/(?:@[^/?#]+|channel/[^/?#]+|c/[^/?#]+|user/[^/?#]+))")


def listing(url: str, kind: str, count: int, qjs: str = "") -> str:
    opts = {"quiet": True, "extract_flat": "in_playlist", "playlistend": int(count), "noplaylist": False}
    if qjs:
        opts["js_runtimes"] = {"quickjs": {"path": qjs}}
    with yt_dlp.YoutubeDL(opts) as ydl:
        if kind == "playlist":
            target = url
        else:
            m = CHANNEL.match(url)
            channel = m.group(1) if m else None
            if channel is None:
                info = ydl.extract_info(url, download=False, process=False)
                channel = info.get("channel_url") or info.get("uploader_url")
                if not channel:
                    raise RuntimeError("YouTube didn't say whose video this is")
            target = channel.rstrip("/") + ("/shorts" if kind == "shorts" else "/videos")
        info = ydl.extract_info(target, download=False)
    ids = [e.get("id") for e in (info.get("entries") or []) if e and e.get("id")][:int(count)]
    if not ids:
        raise RuntimeError(f"No {kind} found at {target}")
    return json.dumps([f"https://www.youtube.com/shorts/{i}" if kind == "shorts" else f"https://www.youtube.com/watch?v={i}" for i in ids])


def download(url: str, folder: str, qjs: str, log, height: int = 720, sub_langs: str = "") -> str:
    os.makedirs(folder, exist_ok=True)
    last = [0]

    def hook(d):
        if d.get("status") == "downloading":
            total = d.get("total_bytes") or d.get("total_bytes_estimate") or 0
            done = d.get("downloaded_bytes") or 0
            pct = int(100 * done / total) if total else 0
            if pct != last[0]:
                last[0] = pct
                log.log(f"Downloading {d.get('info_dict', {}).get('format_id', '')}: {pct}%")

    class Logs:
        def debug(self, m):
            if m.startswith("[youtube]") or "player" in m:
                log.log("yt-dlp: " + m[:300])
        def info(self, m):
            pass
        def warning(self, m):
            log.log("yt-dlp warning: " + m[:300])
        def error(self, m):
            log.log("yt-dlp error: " + m[:300])

    base = {"noplaylist": True, "quiet": True, "logger": Logs(), "fixup": "never", "progress_hooks": [hook],
            "js_runtimes": {"quickjs": {"path": qjs}}}
    langs = [l for l in sub_langs.split(",") if l]
    opts = {**base, "format": "18", "outtmpl": {"default": os.path.join(folder, "%(format_id)s.%(ext)s"),
                                                 "subtitle": os.path.join(folder, "subs.%(ext)s")}}
    if langs:
        opts.update({"writesubtitles": True, "writeautomaticsub": False, "subtitlesformat": "vtt/srt/best",
                     "subtitleslangs": [f"{l}(-.*)?$" for l in langs]})
    with yt_dlp.YoutubeDL(opts) as ydl:
        info = ydl.extract_info(url, download=False, process=False)
        fits = [f for f in info.get("formats", []) if (f.get("vcodec") or "").startswith("avc1") and f.get("ext") == "mp4"
                and f.get("acodec") in (None, "none") and f.get("width") and f.get("height")
                and f.get("protocol", "https") == "https" and min(f["width"], f["height"]) <= int(height)]
        if fits:
            best = max(fits, key=lambda f: (min(f["width"], f["height"]), f.get("tbr") or 0))
            log.log(f"Video: {best['width']}x{best['height']}")
            ydl.format_selector = ydl.build_format_selector(f"{best['format_id']},ba[ext=m4a]")
        else:
            log.log("No separate H.264 video: one file with sound")
            ydl.format_selector = ydl.build_format_selector("18/b[ext=mp4][vcodec^=h264][acodec!=none]/b[ext=mp4][acodec!=none]")
        ydl.process_ie_result(info, download=True)
        human = info.get("subtitles") or {}
        if langs:
            log.log("Subtitles on YouTube: " + (", ".join(sorted(human)) or "none"))
        for code, tracks in sorted(human.items()):
            base = code.split("-")[0].lower()
            if base not in langs or any(n.startswith(f"subs.{code}.") for n in os.listdir(folder)):
                continue
            track = next((t for t in tracks if t.get("ext") == "vtt"), None) or next((t for t in tracks if t.get("ext") == "srt"), None)
            if not track or not track.get("url"):
                continue
            try:
                data = ydl.urlopen(track["url"]).read()
                with open(os.path.join(folder, f"subs.{code}.{track['ext']}"), "wb") as f:
                    f.write(data)
            except Exception as e:
                log.log(f"Subtitles {code}: {e}")
    files = [os.path.join(folder, n) for n in os.listdir(folder) if not n.endswith((".part", ".ytdl"))]
    videos = [f for f in files if f.endswith(".mp4")]
    audios = [f for f in files if f.endswith(".m4a")]
    if not videos:
        raise RuntimeError("yt-dlp gave no MP4 video")
    video, audio = max(videos, key=os.path.getsize), (audios[0] if audios else None)
    if not os.path.exists(video):
        raise RuntimeError("yt-dlp gave no MP4 video")
    subs = {}
    for n in sorted(os.listdir(folder)):
        m = re.match(r"subs\.([a-zA-Z]+)(?:-[\w-]+)?\.(vtt|srt)$", n)
        if m and m.group(1).lower() in langs:
            subs.setdefault(m.group(1).lower(), os.path.join(folder, n))
    if subs:
        log.log("Subtitles from the video: " + ", ".join(sorted(subs)))
    return json.dumps({"title": info.get("title") or "YouTube video", "duration": info.get("duration") or 0, "subs": subs,
                       "video": video, "audio": audio if audio and os.path.exists(audio) else None,
                       "channel": info.get("channel") or info.get("uploader") or ""}, ensure_ascii=False)
