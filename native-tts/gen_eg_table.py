#!/usr/bin/env python3
"""Build the Egyptian word -> IPA table for Nova's offline voice.

Runs on a build machine (never on the phone): the espeak-ng-arz fork is used here, and only its
OUTPUT ships. No GPL code and no GPL binary goes into the APK or the repository.

    python3 native-tts/gen_eg_table.py --repo . --frontend /tmp/espeak-arz/code \
        --espeak-data /path/to/espeak-ng-data --espeak-lib /path/to/libespeak-ng.so \
        --out app/src/main/assets/eg_table.tsv.gz

Sources of words, both counted, not guessed:
  * app/src/main/assets/sufi/sufi_corpus.db.gz   the books the app reads aloud
  * ai-agent/index.html                          every Arabic string in the UI

Output: one line per word, "<word>\\t<ipa>", sorted, gzip -9. Reported: entry count, coverage of
the corpus tokens, and the compressed size.
"""
import argparse, collections, gzip, os, re, sqlite3, sys, tempfile, time

AR = re.compile(r"[\u0621-\u064A\u064B-\u0652]{2,}")

def words_from_books(db_gz):
    """Token counts of every Arabic word in the books pack."""
    tmp = tempfile.mkdtemp()
    db = os.path.join(tmp, "corpus.db")
    with gzip.open(db_gz, "rb") as fin, open(db, "wb") as fout:
        while True:
            chunk = fin.read(1 << 20)
            if not chunk:
                break
            fout.write(chunk)
    con = sqlite3.connect(db)
    text = " ".join(row[0] or "" for row in con.execute("select text from passages"))
    con.close()
    return collections.Counter(AR.findall(text))

def words_from_ui(index_html):
    html = open(index_html, encoding="utf-8").read()
    return collections.Counter(AR.findall(html))

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--repo", default=".")
    ap.add_argument("--espeak-data", required=True)
    ap.add_argument("--espeak-lib", required=True)
    ap.add_argument("--root", default=None,
                    help="the fork's build directory (the tree the lexicon and the dump are found "
                         "from); sets ARZ_ESPEAK_ROOT. Point it at the same layout the phone ships")
    ap.add_argument("--frontend", default=None,
                    help="directory holding the arz_frontend package (the fork's code/ dir); "
                         "default: <repo>/native-tts/python")
    ap.add_argument("--min-count", type=int, default=1,
                    help="keep words seen at least this often. 1 is the shipped default: min-count 2 "
                         "saved 0.9 MB and cost 9 WER points on MSA text, which is a bad trade")
    ap.add_argument("--out", default="eg_table.tsv.gz")
    a = ap.parse_args()

    os.environ["ARZ_ESPEAK_DATA"] = a.espeak_data
    os.environ["ARZ_ESPEAK_LIB"] = a.espeak_lib
    if a.root:
        os.environ["ARZ_ESPEAK_ROOT"] = a.root
    # The lexicon and the prebuilt paradigm dump are optional here: without them the front end
    # falls back to its built-in word sets, which only changes ambiguous readings.
    sys.path.insert(0, a.frontend or os.path.join(a.repo, "native-tts", "python"))
    from arz_frontend import EgyptianG2P

    books = words_from_books(os.path.join(a.repo, "app/src/main/assets/sufi/sufi_corpus.db.gz"))
    ui = words_from_ui(os.path.join(a.repo, "ai-agent/index.html"))
    total = collections.Counter(books)
    total.update(ui)
    keep = {w for w, n in books.items() if n >= a.min_count} | set(ui)
    tokens = sum(books.values())
    covered = sum(n for w, n in books.items() if w in keep)
    print(f"books tokens {tokens:,} | unique {len(books):,} | UI unique {len(ui):,}")
    print(f"keeping {len(keep):,} words (books seen >= {a.min_count} times, plus every UI word)")
    print(f"token coverage of the books: {100.0 * covered / max(1, tokens):.2f}%")

    g2p = EgyptianG2P()
    rows = []
    # One espeak-ng subprocess per word is what made this step take hours on a CI runner:
    # g2p(w) goes through process([w]) -> phonemize_words([w]) -> one CLI run. The front end
    # exposes process_batch(), which does one espeak call for a whole chunk, so batch it.
    # Same front end, same context per word, so the phonemes do not change - only the overhead.
    words = sorted(keep)
    CHUNK = 10000
    started = time.time()
    for start in range(0, len(words), CHUNK):
        chunk = words[start:start + CHUNK]
        batch = getattr(g2p, "process_batch", None)
        if callable(batch):
            out = batch(chunk)
            if len(out) != len(chunk):
                print(f"::error::front end returned {len(out)} results for {len(chunk)} words")
                raise SystemExit(1)
        else:  # older front end without the batched entry point
            out = [g2p(w) for w in chunk]
        for w, rec in zip(chunk, out):
            # process_batch returns one (display_text, phonemes) record per input - the same
            # tuple __call__ unpacks as [1]. Fall back to the value itself for older front ends
            # that returned bare strings.
            ipa = rec[1] if isinstance(rec, (tuple, list)) and len(rec) > 1 else rec
            if ipa and ipa.strip():
                rows.append((w, ipa))
        done = min(start + CHUNK, len(words))
        print(f"  {done:,} words  {time.time() - started:.1f}s", flush=True)

    with gzip.open(a.out, "wt", encoding="utf-8", compresslevel=9) as f:
        for w, ipa in rows:
            f.write(f"{w}\t{ipa}\n")
    size = os.path.getsize(a.out)
    raw = sum(len(w.encode()) + len(p.encode()) + 2 for w, p in rows)
    print(f"wrote {a.out}: {len(rows):,} entries, {size:,} bytes ({size / 1048576:.2f} MB gz)")
    print(f"raw table would be {raw / 1048576:.2f} MB")
    # one line for the CI log: the number that has to stay in budget
    print(f"EG_TABLE entries={len(rows)} gz_mb={size / 1048576:.2f} raw_mb={raw / 1048576:.2f} "
          f"coverage={100.0 * covered / max(1, tokens):.2f}% min_count={a.min_count}")
    # Loud, not silent: a half-built table (no espeak, wrong data dir, a broken fork) would ship
    # a voice that falls back to letter-to-sound for most words. Fail the build instead.
    cov = 100.0 * covered / max(1, tokens)
    if len(rows) < 100000 or cov < 99.0:
        print(f"::error::word table is incomplete: {len(rows):,} entries, {cov:.2f}% coverage")
        raise SystemExit(1)

if __name__ == "__main__":
    main()
