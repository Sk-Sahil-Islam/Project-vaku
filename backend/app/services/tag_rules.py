"""Pure rules for photo tags. No database or web code in here, so they are easy to test."""
import re

MAX_TAG_LENGTH = 40
MAX_TAGS_PER_PHOTO = 100
# An edit time further in the future than this is clamped, so one phone with a wrong clock can't win forever.
MAX_FUTURE_SKEW_MS = 5 * 60 * 1000
# GET /images/tags?since= looks this far back, so a record committed while the previous pull was running is not missed.
SINCE_LOOKBACK_MS = 5_000

_SHA_RE = re.compile(r"^[0-9a-f]{64}$")


def normalize_sha(value: str | None) -> str | None:
    """Lower-case SHA-256 hex, or None if it is not one."""
    if value is None:
        return None
    sha = value.strip().lower()
    return sha if _SHA_RE.match(sha) else None


def clean_tags(tags: list[str] | None) -> list[str]:
    """Trim, collapse inner spaces, drop empty ones, cut to 40 chars, remove duplicates ignoring case (the first
    spelling wins), sort A to Z and keep at most 100."""
    seen: set[str] = set()
    out: list[str] = []
    for raw in tags or []:
        tag = " ".join(raw.split())[:MAX_TAG_LENGTH].strip()
        if not tag:
            continue
        key = tag.casefold()
        if key in seen:
            continue
        seen.add(key)
        out.append(tag)
    out.sort(key=str.casefold)
    return out[:MAX_TAGS_PER_PHOTO]


def clamp_updated_at(updated_at: int, now_ms: int) -> int:
    return max(0, min(updated_at, now_ms + MAX_FUTURE_SKEW_MS))


def incoming_wins(incoming: int, stored: int | None) -> bool:
    """Newest edit wins. Equal times keep what is stored."""
    return stored is None or incoming > stored


def clean_filename(name: str | None) -> str | None:
    if not name:
        return None
    cleaned = name.replace("\\", "/").split("/")[-1].strip()
    return cleaned[:255] or None