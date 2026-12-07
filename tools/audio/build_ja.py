import json
import os
import sqlite3
import sys


def hira(s):
    return "".join(chr(ord(c) - 0x60) if "ァ" <= c <= "ヶ" else c for c in s or "")


def main(root, out):
    if os.path.exists(out):
        os.remove(out)
    db = sqlite3.connect(out)
    db.executescript("""
        CREATE TABLE words(term TEXT, reading TEXT, source TEXT, file TEXT);
        CREATE TABLE audio(source TEXT, file TEXT, data BLOB, PRIMARY KEY(source, file)) WITHOUT ROWID;
    """)
    rows = []

    for e in json.load(open(os.path.join(root, "nhk16_files", "entries.json"), encoding="utf-8")):
        for acc in e.get("accents", []):
            f = acc.get("soundFile")
            if not f:
                continue
            kana = hira(e.get("kana", ""))
            for term in set(e.get("kanji", []) + [e.get("kana", "")]):
                if term:
                    rows.append((term, kana, "nhk16", "audio/" + f))
    for src, folder in (("shinmeikai8", "shinmeikai8_files"), ("jpod", "jpod_files")):
        idx = json.load(open(os.path.join(root, folder, "index.json"), encoding="utf-8"))
        media = idx["meta"].get("media_dir", "media")
        for term, files in idx["headwords"].items():
            for f in files:
                rows.append((term, hira(idx["files"].get(f, {}).get("kana_reading", "")), src, media + "/" + f))
    forvo = os.path.join(root, "forvo_files")
    for speaker in sorted(os.listdir(forvo)):
        for f in os.listdir(os.path.join(forvo, speaker)):
            if f.endswith(".opus"):
                rows.append((f[:-5], "", "forvo", speaker + "/" + f))
    db.executemany("INSERT INTO words VALUES (?,?,?,?)", rows)
    db.execute("CREATE INDEX words_term ON words(term)")
    db.execute("CREATE INDEX words_reading ON words(reading)")

    folders = {"nhk16": "nhk16_files", "shinmeikai8": "shinmeikai8_files", "jpod": "jpod_files", "forvo": "forvo_files"}
    done = 0
    for src, file in sorted({(r[2], r[3]) for r in rows}):
        path = os.path.join(root, folders[src], file)
        if os.path.exists(path):
            db.execute("INSERT OR IGNORE INTO audio VALUES (?,?,?)", (src, file, open(path, "rb").read()))
            done += 1
            if done % 20000 == 0:
                print(done, "files", flush=True)
                db.commit()
    db.commit()
    print(len(rows), "words,", done, "files ->", out)
    db.execute("VACUUM")
    db.close()


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
