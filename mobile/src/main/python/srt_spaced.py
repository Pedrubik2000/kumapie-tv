
import argparse
import json
import os

LINE_CHAR_LIMIT = 42
MAX_LINES = 2
MAX_CUE_SECONDS = 7.0
PAUSE_BREAK = 0.8
LEAD_IN = 0.5
END_PAD = 0.4
MIN_CUE_SECONDS = 1.0

SENTENCE_END = (".", "?", "!", "…")
CLAUSE_END = (",", ";", ":", "–", "—")


def load_words(path):
    with open(path, encoding="utf-8") as f:
        return words_of(json.load(f))


def words_of(data):

    words, cur, new_word = [], None, True
    for t in data["words"]:
        if t["type"] == "spacing":
            new_word = True
            continue
        if t["type"] != "word":
            new_word = True
            continue
        if new_word or cur is None or t["speaker_id"] != cur["speaker"]:
            cur = {"text": t["text"], "start": t["start"], "end": t["end"],
                   "speaker": t["speaker_id"]}
            words.append(cur)
        else:
            cur["text"] += t["text"]
            cur["end"] = t["end"]
        new_word = False
    return [w for w in words if w["text"].strip()]


def split_sentences(words):
    groups, cur = [], []
    for i, w in enumerate(words):
        if cur and (w["speaker"] != cur[-1]["speaker"]
                    or w["start"] - cur[-1]["end"] >= PAUSE_BREAK):
            groups.append(cur)
            cur = []
        cur.append(w)
        if w["text"].endswith(SENTENCE_END):
            groups.append(cur)
            cur = []
    if cur:
        groups.append(cur)
    return groups


def text_of(ws):
    return " ".join(w["text"] for w in ws)


def fits(ws):
    return (len(text_of(ws)) <= LINE_CHAR_LIMIT * MAX_LINES
            and ws[-1]["end"] - ws[0]["start"] <= MAX_CUE_SECONDS
            and wrap(text_of(ws)) is not None)


def split_long(ws):
    if len(ws) == 1 or fits(ws):
        return [ws]
    total = len(text_of(ws))
    best, best_score = 1, float("inf")
    pos = 0
    for i in range(1, len(ws)):
        pos += len(ws[i - 1]["text"]) + 1
        score = abs(pos - total / 2) / total
        if ws[i - 1]["text"].endswith(CLAUSE_END):
            score -= 0.25
        score -= min(ws[i]["start"] - ws[i - 1]["end"], 0.5) * 0.4
        if score < best_score:
            best, best_score = i, score
    return split_long(ws[:best]) + split_long(ws[best:])


def wrap(text):
    if len(text) <= LINE_CHAR_LIMIT:
        return text
    tokens = text.split(" ")
    best, best_score = None, float("inf")
    for i in range(1, len(tokens)):
        a, b = " ".join(tokens[:i]), " ".join(tokens[i:])
        if len(a) > LINE_CHAR_LIMIT or len(b) > LINE_CHAR_LIMIT:
            continue
        score = abs(len(a) - len(b)) - (8 if a.endswith(CLAUSE_END) else 0)
        if score < best_score:
            best, best_score = a + "\n" + b, score
    return best


def fmt_time(s):
    ms = int(round(s * 1000))
    h, ms = divmod(ms, 3600000)
    m, ms = divmod(ms, 60000)
    sec, ms = divmod(ms, 1000)
    return f"{h:02}:{m:02}:{sec:02},{ms:03}"


def build_cues(words):
    cues = []
    for sentence in split_sentences(words):
        cues.extend(split_long(sentence))
    starts = [max(ws[0]["start"] - LEAD_IN,
                  cues[i - 1][-1]["end"] + 0.05 if i else 0.0, 0.0)
              for i, ws in enumerate(cues)]
    starts = [min(s, ws[0]["start"]) for s, ws in zip(starts, cues)]
    out = []
    for i, ws in enumerate(cues):
        start, end = starts[i], ws[-1]["end"]
        limit = starts[i + 1] - 0.05 if i + 1 < len(cues) else end + END_PAD
        end = min(max(end + END_PAD, start + MIN_CUE_SECONDS), max(limit, end))
        text = wrap(text_of(ws)) or text_of(ws)
        out.append((start, end, text))
    return out


