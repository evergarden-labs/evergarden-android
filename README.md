# 🌱 EverGarden Android

여행 기록을 남이 그대로 가져다 쓸 수 있는 코스로 바꾸는 아카이빙 플랫폼 **에버가든**의 안드로이드 앱이에요.
iOS 앱([evergarden-ios](https://github.com/evergarden-labs/evergarden-ios))과 같은 서버([evergarden-backend](https://github.com/evergarden-labs/evergarden-backend))를 쓰고,
화면 · 색 · 글꼴 · 오류 처리 규칙을 iOS와 똑같이 맞춰요.

## 기술 스택

| | |
|---|---|
| 언어 · UI | Kotlin · Jetpack Compose (Material 3) |
| 화면 이동 | Navigation 3 |
| 서버 통신 | OkHttp · kotlinx.serialization |
| 토큰 저장 | Android Keystore로 암호화 (iOS의 Keychain 자리) |
| 최소 지원 | Android 8.0 (API 26) · 대상 API 36 |

## 폴더 구조

```
app/src/main/kotlin/com/ysj/evergarden/
├── designsystem/   색 · 글꼴 · 픽셀 배경 (iOS DesignSystem과 같은 이름)
├── network/        서버 통신 — 응답 봉투 · 오류 코드 · 날짜 형식 · 자동 토큰 재발급
│   └── auth/       토큰 저장 · 재발급 (동시에 여러 요청이 와도 한 번만)
└── ui/             화면
    └── tabs/       하단 탭 6칸
```

## 실행

Android Studio로 이 폴더를 열고 ▶︎ 를 누르면 돼요. 명령줄로는:

```bash
./gradlew installDebug          # 에뮬레이터 · 연결된 기기에 설치
./gradlew testDebugUnitTest     # 단위 테스트
```

### 어느 서버에 붙나

| 빌드 | 서버 |
|---|---|
| debug | 로컬 백엔드 `http://10.0.2.2:8080` (에뮬레이터에서 맥의 localhost) |
| release | 운영 `https://evergarden-api.space` |

출시 빌드 서명 · Play Console 내부 테스트 올리기는 [docs/release.md](docs/release.md)를 봐요.

디버그 빌드로 운영 서버에 붙어 보려면:

```bash
./gradlew installDebug -PegApiHost=https://evergarden-api.space
```

## 글꼴 라이선스

Jua · Gaegu · Noto Sans KR은 모두 SIL Open Font License예요. 원문은 [`licenses/fonts`](licenses/fonts)에 있어요.
