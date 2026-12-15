"""Letter-to-sound for words the table does not have. Apache-2.0, ours.

The table covers 100% of the tokens in the books and every word in the UI; this is the floor
under everything else (a new name, a prefixed form the books never used, a page nobody read yet). It is deliberately small:
Egyptian consonants, the article, and enough vowel insertion to keep the word pronounceable.

It is NOT a replacement for the table: it does not know ج→g vs dʒ per word, ق→ʔ vs q, or where
the stress goes. It only has to make an unknown word sayable instead of silent.
"""
import re

CONS = {
    "ب": "b", "ت": "t", "ث": "s", "ج": "ɡ", "ح": "ħ", "خ": "x", "د": "d", "ذ": "z",
    "ر": "r", "ز": "z", "س": "s", "ش": "ʃ", "ص": "s", "ض": "d", "ط": "t", "ظ": "z",
    "ع": "ʕ", "غ": "ɣ", "ف": "f", "ق": "ʔ", "ك": "k", "ل": "l", "م": "m", "ن": "n",
    "ه": "h", "ء": "ʔ", "ئ": "ʔ", "ؤ": "ʔ",
}
SEMI = {"و": "w", "ي": "j", "ى": "j"}
LONG = {"ا": "aː", "و": "uː", "ي": "iː", "ى": "aː", "آ": "ʔaː", "أ": "ʔa", "إ": "ʔi", "ٱ": "a"}
SHORT = {"َ": "a", "ُ": "u", "ِ": "i", "ً": "an", "ٌ": "un", "ٍ": "in", "ْ": "", "ّ": "", "ـ": ""}
SUN = set("تثدذرزسشصضطظلن")
VOWELS = set("aeiou")

def _article(word):
    """ال at the start -> il-, assimilated before a sun letter (الشمس -> iʃʃams)."""
    m = re.match(r"^(و|ف|ب|ك|ل)?(ال|لل)(.*)$", word)
    if not m:
        return None
    pre, art, rest = m.group(1) or "", m.group(2), m.group(3)
    if not rest:
        return None
    pre_ipa = {"و": "w", "ف": "f", "ب": "b", "ك": "k", "ل": "l"}.get(pre, "")
    if art == "لل":
        return pre_ipa + "ill", rest
    if rest[0] in SUN:
        return pre_ipa + "i" + CONS.get(rest[0], ""), rest      # gemination is the sandhi pass's job
    return pre_ipa + "il", rest

def article_head(word):
    """(head IPA, rest) for a word written with the article, or None.

    phonemize.py uses this to rebuild a prefixed word it has no entry for: the head comes from
    here (ال assimilates before a sun letter), the rest comes from the table.
    """
    return _article(word)


def ipa(word):
    """One Arabic word -> IPA-ish, no stress. Empty string when there is nothing to say."""
    word = re.sub(r"[\u064B-\u0652\u0670\u06D6-\u06ED]", lambda m: SHORT.get(m.group(0), ""), word)
    if not word:
        return ""
    out = []
    art = _article(word)
    if art:
        head, rest = art
        out.append(head)
        word = rest
    i = 0
    while i < len(word):
        ch = word[i]
        if ch in CONS:
            out.append(CONS[ch])
            i += 1
            continue
        if ch in LONG:
            out.append(LONG[ch])
            i += 1
            continue
        if ch in SEMI:
            nxt = word[i + 1] if i + 1 < len(word) else ""
            out.append(SEMI[ch] if nxt in CONS or nxt == "" else LONG.get(ch, SEMI[ch]))
            i += 1
            continue
        if ch in ("ة",):
            out.append("a")
            i += 1
            continue
        if ch == " ":
            i += 1
            continue
        i += 1
    s = "".join(out)
    return _epenthesis(s)

def _epenthesis(s):
    """Break consonant runs the way Egyptian does: at the start a run of two gets a vowel,
    anywhere a run of three or more gets one after every other consonant
    (maħmd -> maħamd, ʃrʔt -> ʃaraʔt, bluːtuːs -> biluːtuːs)."""
    if not s:
        return s
    units, i = [], 0
    while i < len(s):
        if i + 1 < len(s) and s[i] in _C and s[i + 1] == "\u02d0":
            units.append(s[i:i + 2]); i += 2
        else:
            units.append(s[i]); i += 1
    out, run = [], 0
    for u in units:
        if u in _C:
            run += 1
            out.append(u)
            if run % 2 == 1:                      # after the 1st, 3rd, 5th consonant of a run
                out.append("i" if (run == 1 and len(out) == 1) else "a")
                run = 0
        else:
            out.append(u); run = 0
    return "".join(out)

_C = set("btdk\u0261qvp\u0283\u0292x\u0263\u0127\u0295hmnlrwj\u0294\u03b8\u00f0sz")
