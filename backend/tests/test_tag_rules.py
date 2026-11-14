from app.services.tag_rules import (
    MAX_FUTURE_SKEW_MS,
    clamp_updated_at,
    clean_filename,
    clean_tags,
    incoming_wins,
    normalize_sha,
)


def test_clean_tags():
    assert clean_tags(["  b ", "A", "a", "", "c   d"]) == ["A", "b", "c d"]
    assert clean_tags(["x" * 100]) == ["x" * 40]
    assert len(clean_tags([f"t{i}" for i in range(300)])) == 100
    assert clean_tags(None) == []


def test_normalize_sha():
    assert normalize_sha("A" * 64) == "a" * 64
    assert normalize_sha(" " + "a" * 64 + " ") == "a" * 64
    assert normalize_sha("a" * 63) is None
    assert normalize_sha("g" * 64) is None
    assert normalize_sha(None) is None


def test_newest_wins():
    assert incoming_wins(5, None)
    assert incoming_wins(5, 4)
    assert not incoming_wins(5, 5)
    assert not incoming_wins(4, 5)


def test_clamp():
    assert clamp_updated_at(-5, 1000) == 0
    assert clamp_updated_at(10**15, 1000) == 1000 + MAX_FUTURE_SKEW_MS
    assert clamp_updated_at(500, 1000) == 500


def test_clean_filename():
    assert clean_filename("../../a/b/Holiday.jpg") == "Holiday.jpg"
    assert clean_filename("  ") is None
    assert clean_filename(None) is None
    assert len(clean_filename("x" * 400)) == 255