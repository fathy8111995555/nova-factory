"""Word -> IPA from the shipped table. No espeak at runtime, no GPL code in the app.

This file replaces the fork's ``code/arz_frontend/phonemize.py`` when the front end is copied
into ``app/src/main/python`` (the build step does the copy). The module API is the one the rest
of the front end calls — ``phonemize_words``, ``phonemize``, ``resolve_espeak``,
``verify_arz_voice`` — so nothing else in ``arz_frontend`` changes.

What changed and why: the fork's phonemizer called ``espeak-ng -v arz`` through ctypes and needed
``libespeak-ng.so`` plus the whole ``espeak-ng-data`` tree on the phone (17.4 MB, GPL-3.0).
espeak-ng-arz is GPL-3.0, so it cannot ship in the app. Its *output* can: ``eg_table.tsv.gz`` is
a word -> IPA table generated at build time from the books and the UI (``gen_eg_table.py``,
247,514 words, 1.68 MB), and that table is what this module reads.

Words the table does not have are rebuilt first: strip a prefix the books never used (هتنزل ->
ه + تنزل, المعادي -> ال + معادي, بتاعه -> بتاع + ه) and take the table entry of what is left, so
the word keeps the table's vowels and stress. That lifts everyday Egyptian from 90.9% to 96.7%
of tokens hitting the table. Only when no rule fits does ``oov_fallback`` run: Egyptian
letter-to-sound, the article, and enough epenthesis to keep the word pronounceable. It never
returns "" — a silent word is worse than an approximate one.

Measured: swapping espeak for the table changes the audio of 45 of 50 book sentences by nothing
at all (byte-identical) and the ASR round trip on the same 50 sentences stays within 0.9 WER
point of espeak (moonshine-ar, bar was 2), 15 Dec 2026.

Environment:
  ARZ_TABLE  the ``eg_table.tsv.gz`` to read. Default: next to this file.
"""

import gzip
import os
import threading

_LOCK = threading.RLock()
_TABLE = None


# Accepted forms of the table, gzipped first: the build generates the .gz, but a plain TSV is
# read just as well, so a release cannot be lost to which form was packed.
_TABLE_NAMES = ("eg_table.tsv.gz", "eg_table.tsv")

# Below this many entries the table is not a table. Counted on the loaded mapping, so the check
# does not depend on which form shipped or on how well it compressed.
_MIN_ENTRIES = 1000


def _table_path():
    p = os.environ.get("ARZ_TABLE")
    if p:
        return p
    here = os.path.dirname(os.path.abspath(__file__))
    for name in _TABLE_NAMES:
        cand = os.path.join(here, name)
        if os.path.isfile(cand):
            return cand
    return os.path.join(here, _TABLE_NAMES[0])


def _open_table(path):
    """Open the table for text, gzip or plain, decided by the name and then by the magic bytes."""
    gz = path.endswith(".gz")
    if not gz:
        with open(path, "rb") as b:
            gz = b.read(2) == b"\x1f\x8b"
    if gz:
        return gzip.open(path, "rt", encoding="utf-8")
    return open(path, "rt", encoding="utf-8")


def _load():
    """Read the table once per process. A missing or empty table is a hard error: without it
    every word would fall back to letter-to-sound and the voice would be audibly wrong."""
    global _TABLE
    with _LOCK:
        if _TABLE is not None:
            return _TABLE
        path = _table_path()
        if not os.path.isfile(path):
            raise RuntimeError(f"word table not found: {path!r} (set ARZ_TABLE)")
        table = {}
        with _open_table(path) as f:
            for line in f:
                word, _, ipa = line.rstrip("\n").partition("\t")
                if ipa:
                    table[word] = ipa
        if len(table) < _MIN_ENTRIES:
            raise RuntimeError(f"word table {path!r} has {len(table)} entries, expected at least {_MIN_ENTRIES}")
        _TABLE = table
        return table


def _fallback():
    try:
        from . import oov_fallback as rules
    except ImportError:                       # copied in as a sibling module, not a package
        import oov_fallback as rules
    return rules


def resolve_espeak(espeak_root=None):
    """Kept for the callers that pass a root. There is no espeak at runtime: the table is it."""
    return espeak_root or os.environ.get("ARZ_ESPEAK_ROOT") or "", ""


def verify_arz_voice(espeak_root=None):
    """Raise unless the table loads. The old check loaded the espeak library and selected `arz`;
    the table is the whole phonemizer now, so loading it is the equivalent check."""
    _load()


# A prefixed form the books never used: هتنزل, المعادي, بتاعه. Rebuilt from the table entry of
# what is left after the prefix, so the word keeps the table's vowels and stress instead of the
# letter-to-sound guess. Consulted ONLY when the whole word is missing: a word the table has is
# never re-read, so nothing that used to be right can change.
_PREFIX_IPA = (("و", "wa"), ("ف", "fa"), ("ب", "bi"), ("ك", "ki"), ("ل", "li"), ("ه", "ha"))


def _recover(word, table, rules):
    """(IPA, how) for a word the table does not have, or (None, None) when no rule fits."""
    head_rest = rules.article_head(word)
    if head_rest:
        head, rest = head_rest
        if len(rest) >= 2 and rest in table:
            if head.startswith("i"):        # the table writes the article as ʔil- / ʔim-
                head = "ʔ" + head
            return head + table[rest], "article+" + rest
    for prefix, ipa in _PREFIX_IPA:
        rest = word[len(prefix):]
        if word.startswith(prefix) and len(rest) >= 3 and rest in table:
            stem = table[rest]
            if prefix in ("و", "ف") and stem.startswith("ʔi"):
                # hamzat al-wasl loses its vowel after و/ف: و + اقراه -> waʔrˈaːh, not waʔiʔrˈaːh
                stem = stem[2:]
            return ipa + stem, prefix + "+" + rest
    if word.endswith("ه") and len(word) >= 4 and word[:-1] in table:
        # the possessive ه written where the table has the bare word: بتاعه -> bitˈaːʕu
        return table[word[:-1]] + "u", word[:-1] + "+ه"
    return None, None


def _one(word, table, rules):
    """One word -> its IPA. A multi-word lexicon phrase (espeak's own entries contain spaces)
    is phonemized word by word and joined, which is what the front end expects to see."""
    if word in table:
        return table[word]
    if " " in word.strip():
        return " ".join(_one(w, table, rules) for w in word.split())
    got, _how = _recover(word, table, rules)
    if got:
        return got
    return rules.ipa(word)


def phonemize_words(words, espeak_root=None, chunk_size=20000):
    """Phonemize single words (or the voice's multi-word lexicon phrases), one record each.

    The old implementation batched these into one espeak call and bisected when a record came
    back as two clauses. A dict lookup has neither problem, so the signature keeps its
    ``chunk_size`` for callers and ignores it.
    """
    table = _load()
    rules = _fallback()
    return [_one(w, table, rules) for w in words]


def phonemize(texts, espeak_root=None, chunk_size=10000):
    """Phonemize texts, 1:1 with the input. Same records, same order as before."""
    table = _load()
    rules = _fallback()
    return [_one(t, table, rules) if t and t.strip() else "" for t in texts]
