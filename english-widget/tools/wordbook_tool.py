#!/usr/bin/env python3
"""단어장(JSON) 검증 + 검토용 CSV 생성 도구.

사용법:
  python3 tools/wordbook_tool.py check            # 모든 단어장 검증 (오류 있으면 종료 코드 1)
  python3 tools/wordbook_tool.py csv              # docs/review/<id>.csv 생성 (엑셀용 BOM 포함)

단어장 위치: app/src/main/assets/wordbooks/*.json
진행 순서(놓친 날 없다고 가정): n번째 날 = 단어[2n], 단어[2n+1], 표현[n]
"""
import csv
import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
BOOK_DIR = ROOT / "app" / "src" / "main" / "assets" / "wordbooks"
REVIEW_DIR = ROOT / "docs" / "review"
DAYS = ["월", "화", "수", "목", "금", "토"]
ID_RE = re.compile(r"^l\d+-[wp]-\d{3}$")


def load_books():
    books = []
    for p in sorted(BOOK_DIR.glob("*.json")):
        with p.open(encoding="utf-8") as f:
            books.append((p, json.load(f)))
    return books


def norm(s: str) -> str:
    """비교용: 소문자, 문장부호 제거, 공백 정리."""
    return re.sub(r"\s+", " ", re.sub(r"[^\w\s']", " ", s.lower())).strip()


def check_book(path, book):
    errors, warnings = [], []
    for key in ("schema", "id", "level", "title", "words", "phrases"):
        if key not in book:
            errors.append(f"필수 필드 없음: {key}")
    if errors:
        return errors, warnings

    seen_ids, seen_en = set(), {}
    for kind in ("words", "phrases"):
        for i, it in enumerate(book[kind]):
            tag = f"{kind}[{i}] {it.get('id', '?')}"
            for key in ("id", "en", "ko", "wrong", "example", "exampleKo"):
                if not it.get(key):
                    errors.append(f"{tag}: '{key}' 비어 있음")
            if errors and not it.get("wrong"):
                continue
            if not ID_RE.match(it["id"]):
                errors.append(f"{tag}: id 형식 오류 (예: l1-w-001)")
            if ("-w-" in it["id"]) != (kind == "words"):
                errors.append(f"{tag}: id의 유형(w/p)이 목록과 다름")
            if it["id"] in seen_ids:
                errors.append(f"{tag}: id 중복")
            seen_ids.add(it["id"])

            key_en = norm(it["en"])
            if key_en in seen_en:
                errors.append(f"{tag}: 영어 '{it['en']}'가 {seen_en[key_en]}와 중복")
            seen_en[key_en] = it["id"]

            wrong = it["wrong"]
            if len(wrong) != 3:
                errors.append(f"{tag}: 오답은 정확히 3개여야 함 (현재 {len(wrong)}개)")
            options = [it["ko"]] + list(wrong)
            if len({o.strip() for o in options}) != len(options):
                errors.append(f"{tag}: 보기 4개 중 같은 문구가 있음 {options}")
            if "wrongEn" in it and len(it["wrongEn"]) != len(wrong):
                errors.append(f"{tag}: wrongEn 개수가 wrong과 다름")
            if any(norm(w) == key_en for w in it.get("wrongEn", [])):
                errors.append(f"{tag}: wrongEn에 정답 영어가 들어 있음")

            # 예문에 표제어가 그대로 들어 있는지(활용형이면 경고만)
            if norm(it["en"]) not in norm(it["example"]):
                warnings.append(f"{tag}: 예문에 '{it['en']}' 원형이 없음 (활용형이면 무시) → {it['example']}")

    nw, np_ = len(book["words"]), len(book["phrases"])
    if nw != 2 * np_:
        warnings.append(f"단어 {nw}개 / 표현 {np_}개: 하루 2+1 비율이 맞지 않음 (모자란 쪽이 먼저 끝남)")
    return errors, warnings


def cmd_check():
    total_err = 0
    for path, book in load_books():
        errors, warnings = check_book(path, book)
        nw, np_ = len(book.get("words", [])), len(book.get("phrases", []))
        print(f"== {path.name} ({book.get('title')}) 단어 {nw} / 표현 {np_} → {min(nw // 2, np_)}일치")
        for e in errors:
            print(f"  [오류] {e}")
        for w in warnings:
            print(f"  [경고] {w}")
        total_err += len(errors)
    print("결과:", "통과" if total_err == 0 else f"오류 {total_err}건")
    return 1 if total_err else 0


def cmd_csv():
    REVIEW_DIR.mkdir(parents=True, exist_ok=True)
    for path, book in load_books():
        out = REVIEW_DIR / f"{book['id']}.csv"
        words, phrases = book["words"], book["phrases"]
        days = min(len(words) // 2, len(phrases))
        with out.open("w", encoding="utf-8-sig", newline="") as f:
            w = csv.writer(f)
            w.writerow(["주차", "요일", "번호", "유형", "ID", "영어", "정답(뜻)",
                        "오답1", "오답1 영어", "오답2", "오답2 영어", "오답3", "오답3 영어",
                        "예문", "예문 해석", "검토 의견"])
            for n in range(days):
                items = [("단어", words[2 * n]), ("단어", words[2 * n + 1]), ("표현", phrases[n])]
                for k, (kind, it) in enumerate(items, 1):
                    wen = it.get("wrongEn", ["", "", ""])
                    row = [n // 6 + 1, DAYS[n % 6], k, kind, it["id"], it["en"], it["ko"]]
                    for j in range(3):
                        row += [it["wrong"][j], wen[j]]
                    row += [it["example"], it["exampleKo"], ""]
                    w.writerow(row)
        print(f"생성: {out.relative_to(ROOT)} ({days}일치, {days * 3}문항)")
    return 0


if __name__ == "__main__":
    cmd = sys.argv[1] if len(sys.argv) > 1 else "check"
    sys.exit({"check": cmd_check, "csv": cmd_csv}[cmd]())
