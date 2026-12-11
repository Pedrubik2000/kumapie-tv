import html
import json
import re
import time
import urllib.error
import urllib.parse
import urllib.request

AGENT = "kumapie (github.com/Pedrubik2000/kumapie-tv)"


def _get(url, data=None):
    headers = {"User-Agent": AGENT, "Accept": "application/vnd.api+json, application/json"}
    if data is not None:
        headers["Content-Type"] = "application/json"
    req = urllib.request.Request(url, data=json.dumps(data).encode() if data is not None else None, headers=headers)
    for attempt in range(3):
        try:
            with urllib.request.urlopen(req, timeout=15) as r:
                return json.loads(r.read())
        except urllib.error.HTTPError as e:
            if e.code == 429 and attempt < 2:
                time.sleep(2 + 2 * attempt)
                continue
            raise


def _text(s):
    s = re.sub(r"<br\s*/?>", "\n", s or "")
    s = re.sub(r"\(Source: [^)]*\)|\[Written by [^]]*\]", "", html.unescape(re.sub(r"<[^>]+>", "", s)))
    return re.sub(r"\n{3,}", "\n\n", s).strip()



_ANILIST_FIELDS = "id idMal title{romaji english native} seasonYear format episodes coverImage{extraLarge} description(asHtml:false)"


def _anilist(query, variables):
    return _get("https://graphql.anilist.co", {"query": query, "variables": variables})["data"]


def _anime_search(q, year):
    try:
        found = _anilist(f"query($s:String){{Page(perPage:10){{media(search:$s,type:ANIME){{{_ANILIST_FIELDS}}}}}}}",
                         {"s": q})["Page"]["media"]
        return [{"source": "anilist", "id": str(m["id"]), "title": m["title"]["english"] or m["title"]["romaji"],
                 "year": m["seasonYear"], "poster": m["coverImage"]["extraLarge"]} for m in found]
    except Exception:
        pass
    try:
        found = _get("https://api.jikan.moe/v4/anime?limit=10&q=" + urllib.parse.quote(q))["data"]
        return [{"source": "mal", "id": str(m["mal_id"]), "title": m["title_english"] or m["title"], "year": m["year"],
                 "poster": m["images"]["jpg"]["large_image_url"]} for m in found]
    except Exception:
        pass
    found = _get("https://kitsu.app/api/edge/anime?page[limit]=10&filter[text]=" + urllib.parse.quote(q))["data"]
    return [{"source": "kitsu", "id": m["id"], "title": m["attributes"]["canonicalTitle"],
             "year": int((m["attributes"]["startDate"] or "0")[:4]) or None,
             "poster": (m["attributes"]["posterImage"] or {}).get("large")} for m in found]


def _mal_episodes(mal_id):
    out, page = {}, 1
    while page and page < 10:
        r = _get(f"https://api.jikan.moe/v4/anime/{mal_id}/episodes?page={page}")
        out.update({f"1-{e['mal_id']}": e["title"] for e in r["data"] if e.get("title")})
        page = page + 1 if r.get("pagination", {}).get("has_next_page") else 0
    return out


def _kitsu_episodes(site, ext_id):
    kid = ext_id
    if site:
        r = _get(f"https://kitsu.app/api/edge/mappings?filter[externalSite]={site}&filter[externalId]={ext_id}&include=item")
        kid = next((i["id"] for i in r.get("included", []) if i["type"] == "anime"), None)
        if not kid:
            return {}
    out, url = {}, f"https://kitsu.app/api/edge/anime/{kid}/episodes?page[limit]=20&sort=number"
    while url and len(out) < 500:
        r = _get(url)
        out.update({f"1-{e['attributes']['number']}": e["attributes"]["canonicalTitle"] for e in r["data"]
                    if e["attributes"].get("number") and e["attributes"].get("canonicalTitle")})
        url = r.get("links", {}).get("next")
    return out


def _anime_details(source, id_):
    if source == "anilist":
        m = _anilist(f"query($i:Int){{Media(id:$i,type:ANIME){{{_ANILIST_FIELDS} streamingEpisodes{{title}}}}}}",
                     {"i": int(id_)})["Media"]
        t = m["title"]
        streamed = {f"1-{int(g[0])}": g[1] for e in m.get("streamingEpisodes") or []
                    for g in re.findall(r"^Episode (\d+) - (.+)$", e.get("title") or "")}
        out = {"title": {"en": t["english"] or t["romaji"], "ja": t["native"]}, "original": t["romaji"],
               "year": m["seasonYear"], "poster": m["coverImage"]["extraLarge"],
               "description": {"en": _text(m["description"])}, "mal": m["idMal"], "streamed": streamed,
               "kitsu": ("anilist/anime", m["id"])}
    elif source == "mal":
        m = _get(f"https://api.jikan.moe/v4/anime/{id_}")["data"]
        out = {"title": {"en": m["title_english"] or m["title"], "ja": m["title_japanese"]}, "original": m["title"],
               "year": m["year"], "poster": m["images"]["jpg"]["large_image_url"],
               "description": {"en": _text(m["synopsis"])}, "mal": m["mal_id"],
               "kitsu": ("myanimelist/anime", m["mal_id"])}
    else:
        a = _get(f"https://kitsu.app/api/edge/anime/{id_}")["data"]["attributes"]
        out = {"title": {"en": a["titles"].get("en") or a["canonicalTitle"], "ja": a["titles"].get("ja_jp")},
               "original": a["titles"].get("en_jp") or a["canonicalTitle"],
               "year": int((a["startDate"] or "0")[:4]) or None, "poster": (a["posterImage"] or {}).get("large"),
               "description": {"en": _text(a["synopsis"])}, "mal": None, "kitsu": ("", id_)}
    out["episodes"] = out.pop("streamed", None) or {}
    site, ext = out.pop("kitsu")
    if not out["episodes"]:
        try:
            out["episodes"] = _kitsu_episodes(site, ext)
        except Exception:
            pass
    if not out["episodes"] and out["mal"]:
        try:
            out["episodes"] = _mal_episodes(out["mal"])
        except Exception:
            pass
    del out["mal"]
    return out


def search(query, year=None):
    found = _anime_search(query.strip(), year)
    if year:
        found.sort(key=lambda c: c["year"] != year)
    return found


def details(source, id_, langs=("en",)):
    if source not in ("anilist", "mal", "kitsu"):
        raise ValueError(f"unknown source {source}")
    return {"source": source, "id": str(id_), **_anime_details(source, id_)}


if __name__ == "__main__":
    a = search("Itai no wa Iya nano de Bougyoryoku ni Kyokufuri Shitai to Omoimasu")
    assert a and a[0]["source"] == "anilist" and "BOFURI" in a[0]["title"].upper(), a[:2]
    d = details(a[0]["source"], a[0]["id"])
    assert d["poster"] and d["description"]["en"] and d["title"]["ja"], d
    print("anime:", d["title"], d["year"], len(d["episodes"]), "episode titles;", d["description"]["en"][:60])
    k = details("anilist", "184951")
    assert k["episodes"].get("1-2") == "First Date!", list(k["episodes"].items())[:3]
    print("You and I:", len(k["episodes"]), "episode titles")
    print("ok")
