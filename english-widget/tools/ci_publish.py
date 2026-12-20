#!/usr/bin/env python3
"""CI 결과(요약·로그·스크린샷)를 ci-results 브랜치에 올릴 폴더로 정리.

- 비밀값(환경변수 SECRET_*)이 파일에 들어 있으면 *** 로 가림
- 로그는 마지막 N줄만 남기고, Kotlin 컴파일 오류(e: ...)와 FAILURE 부분은 따로 모음

사용: python3 tools/ci_publish.py <수집 폴더> <출력 폴더>
"""
import os
import re
import shutil
import sys
from pathlib import Path

MAX_LOG_LINES = 1500


def secrets():
    vals = []
    for k, v in os.environ.items():
        if k.startswith("SECRET_") and v and len(v) >= 4:
            vals.append(v)
            # base64 값은 줄바꿈이 섞여 있을 수 있어 줄 단위로도 추가
            vals.extend(line for line in v.splitlines() if len(line) >= 8)
    return sorted(set(vals), key=len, reverse=True)


def scrub(text: str, secs) -> str:
    for s in secs:
        text = text.replace(s, "***")
    return text


def main(src: Path, dst: Path):
    secs = secrets()
    dst.mkdir(parents=True, exist_ok=True)
    errors = []
    for f in sorted(src.rglob("*")):
        if f.is_dir():
            continue
        rel = f.relative_to(src)
        out = dst / rel
        out.parent.mkdir(parents=True, exist_ok=True)
        if f.suffix in {".png", ".jpg", ".webp"}:
            shutil.copyfile(f, out)
            continue
        if f.suffix not in {".txt", ".log", ".md", ".xml", ".csv"}:
            continue
        text = scrub(f.read_text(encoding="utf-8", errors="replace"), secs)
        lines = text.splitlines()
        if f.suffix == ".log":
            for i, line in enumerate(lines):
                if re.match(r"^e: ", line) or "FAILURE:" in line or "What went wrong" in line:
                    errors.extend(lines[i:i + 8] if not line.startswith("e: ") else [line])
            if len(lines) > MAX_LOG_LINES:
                lines = [f"... (앞부분 {len(lines) - MAX_LOG_LINES}줄 생략)"] + lines[-MAX_LOG_LINES:]
        out.write_text("\n".join(lines) + "\n", encoding="utf-8")
    if errors:
        (dst / "errors.txt").write_text(scrub("\n".join(errors), secs) + "\n", encoding="utf-8")


if __name__ == "__main__":
    main(Path(sys.argv[1]), Path(sys.argv[2]))
