"""Shared helpers. Keep `normalize` in sync with the Android app
(android/app/src/main/java/.../data/Normalizer.kt)."""
import re
import unicodedata


def normalize(s: str) -> str:
    """Fold a string for accent-insensitive search:
    lowercase, strip diacritics (à->a, ç->c, ï->i), l·l / l.l -> ll,
    curly apostrophes -> ', collapse whitespace."""
    s = (s or "").lower().strip()
    s = s.replace("’", "'").replace("`", "'").replace("´", "'")
    s = s.replace("l·l", "ll").replace("l.l", "ll").replace("ŀl", "ll").replace("·", "")
    s = unicodedata.normalize("NFD", s)
    s = "".join(ch for ch in s if unicodedata.category(ch) != "Mn")
    s = re.sub(r"\s+", " ", s)
    return s
