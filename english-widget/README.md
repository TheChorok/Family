# 오늘의 영어 (english-widget)

초등학생 영어 단어·숙어 학습 앱 + 홈 화면 위젯 (안드로이드, Kotlin, minSdk 26).
월~토 하루 3문제(단어 2 + 표현 1)를 위젯에서 바로 풀고, 정답·개근·만점에 따라 용돈이 쌓입니다.

- 설치·사용: [docs/설치가이드.md](docs/설치가이드.md)
- 화면 예시: [docs/screenshots](docs/screenshots)
- 단어장 검토표: [docs/review](docs/review)

## 구조

| 경로 | 내용 |
|---|---|
| `core/` | 순수 Kotlin 로직: 출제·진도·채점·주간 정산·적립금·비밀번호 해시·백업. 단위 테스트 포함 (`./gradlew -p core test`) |
| `app/` | 안드로이드 앱: Compose 화면, Glance 위젯, 상태 저장(JSON 파일), 자정 갱신 알람 |
| `app/src/main/assets/wordbooks/` | 단어장 JSON (레벨별). 파일만 추가·교체하면 새 단어장으로 인식 |
| `tools/wordbook_tool.py` | 단어장 검사(`check`), 검토용 CSV 생성(`csv`) |
| `tools/ci_publish.py` | CI 결과를 `ci-results` 브랜치에 올릴 때 비밀값 가리기 |
| `../.github/workflows/english-widget.yml` | APK 빌드·서명·아티팩트 업로드·스크린샷 |

## 단어장 형식

```json
{ "id": "l2-w-001", "en": "borrow", "ko": "빌리다",
  "wrong": ["빌려주다", "돌려주다", "갚다"], "wrongEn": ["lend", "give back", "pay back"],
  "example": "Can I borrow your eraser?", "exampleKo": "지우개 좀 빌려도 될까?" }
```

- `words`(단어)와 `phrases`(숙어·표현)를 따로 두고, 하루에 단어 2개 + 표현 1개를 순서대로 냄
- 오답 3개는 직접 작성 (무작위 아님). 보기 순서만 날짜별로 고정해서 섞음
- 단어 수 = 표현 수 × 2 가 되게 맞추면 두 목록이 같이 끝남

## 빌드

GitHub Actions에서만 빌드합니다(Android SDK 필요). 서명용 Secrets 4개가 있어야 릴리스 APK가 만들어집니다.
결과 요약·로그·스크린샷은 `ci-results` 브랜치의 `latest/`에 매번 덮어씁니다.
