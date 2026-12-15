"""Entry point for ArzTts.java: Egyptian text -> the model's token stream.

Everything here is wiring. The work is done by two modules copied unchanged from the model's own
repository (oddadmix/tiny-voca-neural-egyptian-code-switching, Apache-2.0):

  arz_frontend/   the Egyptian front end (normalization, lexicon, gender, sandhi, Cairene stress).
                  phonemize.py is the one file that differs: instead of calling the espeak-ng-arz
                  fork it reads eg_table.tsv.gz, the word -> IPA table the build generates from the
                  books and the UI. espeak-ng-arz is GPL-3.0 and stays on the build machine; only
                  its output ships. Words the table does not have go through oov_fallback.py.
  tiny_voca/      the model's own tokenizer: it splits Arabic runs (arz_frontend) from English
                  runs (dizione) and emits the 84-symbol ids plus the stress feature. Reusing it
                  is what keeps the tokens inside the distribution the model was trained on.

init(table_path, voice_dir) is called once from Java; tokens(text) is called per sentence.
"""

import os

_tokenizer = None

# The table may arrive gzipped (what the build generates) or plain. Both are fine: the phonemizer
# reads either. This only has to find the one that is actually there.
_TABLE_NAMES = ("eg_table.tsv.gz", "eg_table.tsv")


def _table_file(path, voice_dir):
    """Return the table that exists: the one we were given, else either form beside it."""
    if os.path.isfile(path):
        return path
    for name in _TABLE_NAMES:
        cand = os.path.join(voice_dir, name)
        if os.path.isfile(cand):
            return cand
    return path


def init(table_path, voice_dir):
    """Point the front end at the unpacked voice directory and load it once."""
    global _tokenizer
    if _tokenizer is not None:
        return True
    voice_dir = os.path.abspath(voice_dir)
    # The phonemizer: the table, read by arz_frontend/phonemize.py. Set before the front end is
    # imported so its first call already has it. Either form is accepted (gzipped or plain): the
    # phonemizer picks its reader by extension and by the magic bytes, so nothing has to be
    # rewritten here - the path is passed through and the table is left exactly as it shipped.
    os.environ["ARZ_TABLE"] = _table_file(os.path.abspath(table_path), voice_dir)
    # the lexicon lives at <voice_dir>/tools-arz/lexicon and is found from this root
    os.environ["ARZ_ESPEAK_ROOT"] = voice_dir
    # the prebuilt paradigm dump: <voice_dir>/cache/arz_frontend/tags-*.tsv.gz
    os.environ["XDG_CACHE_HOME"] = os.path.join(voice_dir, "cache")
    # dizione's built data (lexicon.tsv, g2p.npz, ...) for the English runs
    os.environ.setdefault("DIZIONE_DATA", os.path.join(voice_dir, "phonemizer"))
    from tiny_voca import text as T
    T.set_frontend("arzcs")
    # Warm it here, on the init thread, so the first spoken sentence is not the one that pays
    # for the lexicon load (0.9 s measured with the dump; 71 s if the dump is missing).
    T.phonemize("أهلا بيك")
    _tokenizer = T
    return True


def tokens(text):
    """text -> [n, id0..idn-1, stress0..stressn-1], the layout ArzTts.java unpacks."""
    if _tokenizer is None:
        raise RuntimeError("arz_tts.init was not called")
    ph = _tokenizer.phonemize(text)
    ids = list(ph.ids)
    stress = list(ph.stress)
    return [len(ids)] + ids + stress


def phonemes(text):
    """The IPA the model is about to say, for the diagnostics screen."""
    if _tokenizer is None:
        raise RuntimeError("arz_tts.init was not called")
    return " | ".join(str(x) for x in _tokenizer.phonemize(text).diacritized)
