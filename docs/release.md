# 출시 빌드 · Play Console 내부 테스트

## 1. 업로드 키 만들기 (한 번만)

키와 비밀번호는 저장소에 올리지 않아요 (`.gitignore`에 `*.jks` · `keystore.properties`).
잃어버리면 Play Console에서 업로드 키 재설정을 요청해야 하니 **비밀번호 관리자 등에 따로 보관**해 주세요.

```bash
keytool -genkeypair -v -keystore ~/evergarden-keys/evergarden-upload.jks -alias upload -keyalg RSA -keysize 2048 -validity 10000
```

비밀번호와 이름(CN) 등을 물어보면 직접 입력해요.

## 2. keystore.properties

저장소 맨 위(`evergarden-android/keystore.properties`)에 만들어요.

```properties
storeFile=/Users/<나>/evergarden-keys/evergarden-upload.jks
storePassword=<키 저장소 비밀번호>
keyAlias=upload
keyPassword=<키 비밀번호>
```

이 파일이 없으면 출시 빌드는 서명 없이 만들어져요 (Play Console엔 못 올림).

## 3. 빌드

```bash
./gradlew bundleRelease
```

결과: `app/build/outputs/bundle/release/app-release.aab`

- 서버: 운영 `https://evergarden-api.space`
- 소셜 로그인 키는 `local.properties`에서 읽어요 (디버그와 같음)
- 두 번째 업로드부터는 versionCode를 올려야 해요: `./gradlew bundleRelease -PegVersionCode=2`
  (또는 `app/build.gradle.kts`의 기본값을 올려 두기)

## 4. Play Console — 내부 테스트

1. 앱 만들기 (이름 EverGarden · 앱 · 무료)
2. 테스트 및 출시 › 내부 테스트 › 새 버전 만들기
   - Play 앱 서명은 '사용'(기본값) — 구글이 배포용 키를 보관하고, 우리는 업로드 키로만 서명해요
   - `app-release.aab` 올리기 → 출시 노트 → 검토 및 출시
3. 테스터 탭 › 이메일 목록 만들기 → 테스터 구글 계정 추가 → 참여 링크 공유
4. 내부 테스트는 심사 없이 몇 분 안에 받을 수 있어요

## 5. 소셜 로그인 — 출시 서명 등록 (안 하면 출시 빌드에서 로그인 실패)

Play로 받은 앱은 **Play 앱 서명 키**로 서명돼요. 디버그 키와 달라서 각 콘솔에 따로 등록해야 해요.
Play Console › 설정 › 앱 서명(앱 무결성)에서 'SHA-1 인증서 지문'을 확인해요 (앱 서명 키 · 업로드 키 둘 다 등록 권장).

| 제공자 | 등록할 것 | 위치 |
|---|---|---|
| 구글 | 패키지 `com.ysj.evergarden` + SHA-1 → Android OAuth 클라이언트 | Google Cloud Console › 사용자 인증 정보 |
| 카카오 | 키 해시 (SHA-1을 base64로) | Kakao Developers › 내 애플리케이션 › 플랫폼 › Android |
| 네이버 | 패키지 이름 `com.ysj.evergarden` | 네이버 개발자센터 › 내 애플리케이션 › API 설정 › Android |

카카오 키 해시 만들기 (SHA-1 `AA:BB:...`을 넣어요):

```bash
echo "AA:BB:CC:..." | tr -d ':' | xxd -r -p | openssl base64
```

## 6. 정식 출시 전에 필요한 것 (내부 테스트엔 없어도 됨)

- 앱 아이콘 (지금은 안드로이드 기본 아이콘 — iOS에도 아직 아이콘 그림이 없음)
- 개인정보처리방침 주소
- 데이터 보안 양식: 계정 정보(닉네임 · 이메일 · 소셜 로그인), 사진 · 영상(촬영 시각 · 위치 EXIF), 여행 일정 · 게시물 · 댓글
  - 앱 권한은 인터넷 · 네트워크 상태뿐이에요 (사진은 시스템 사진 선택기로 골라서 권한 없음)
- **앱 안 계정 삭제 + 웹에서 삭제 요청 링크** (마이 메뉴 단계에서 만들 예정)
- 콘텐츠 등급 설문, 대상 연령, 광고 없음 표시
- 심사용 계정 안내 (로그인이 필요한 앱 — 앱 액세스 항목)
- 개인 개발자 계정이면 정식 출시 전 비공개 테스트 12명 · 14일
- 줄이기(R8) 켜기 검토 — 지금은 꺼 둠 (소셜 로그인 SDK · 직렬화 규칙 확인 후)
