# 출시 빌드 · Play Console 테스트와 출시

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

## 6. 비공개 테스트 (개인 개발자 계정은 정식 출시 전에 꼭 필요)

2023년 11월 이후 만든 개인 계정은 **테스터 12명 이상이 14일 동안 계속 참여**해야 정식 출시를 신청할 수 있어요.
같은 사람이 계정을 여러 개 만들어 채우는 건 정책 위반이에요 (계정 정지 위험).

1. 테스터 모으기: 구글 그룹 `evergarden-testers@googlegroups.com` (가입: 누구나 · 회원 목록: 관리자만)
2. 테스트 및 출시 › 테스트 › 비공개 테스트 › 트랙 관리
   - 테스터 탭 › Google 그룹에 위 주소, 의견 보낼 주소 입력
   - 국가/지역: 대한민국
   - 새 버전 만들기 → `app-release.aab` → 출시 노트 → 검토를 위해 보내기
3. 첫 검토는 며칠 걸려요. 통과하면 테스터 탭에 '웹에서 참여' 링크가 생겨요
4. 14일은 테스터가 참여한 날부터 세요. 받은 의견과 고친 내용을 적어 두면 정식 출시 신청 설문에 써요

## 7. 정식 출시 전 체크리스트

### 이미 준비된 것
- [x] 앱 아이콘 — 꽃 화분 픽셀 그림 (`app/src/main/ic_launcher-playstore.png`, 512×512)
- [x] 개인정보 처리방침 — `https://evergarden-api.space/privacy`
- [x] 앱 안 계정 삭제 (마이 › 회원 탈퇴, 30일 안 복구) + 웹 안내 `https://evergarden-api.space/account-deletion`
- [x] 탈퇴 30일 뒤 실제 삭제 (백엔드 `WithdrawalDataPurger`)
- [x] 줄이기(R8) 켜짐 — `bundleRelease`가 줄여서 만들고, 매핑 파일은 AAB에 들어가 Play가 알아서 써요
- [x] 스토어 그래픽 이미지 `docs/store/feature-graphic.png` (1024×500) · 폰 스크린샷 `docs/store/phone/` 8장 (1080×1920)

### Play Console에서 할 것
- [ ] 스토어 등록정보 — 이름 · 간단한 설명 · 자세한 설명 · 카테고리(여행 및 지역정보) · 연락처
  - 출처 한 줄: 지도와 장소 검색은 카카오맵, 관광 정보는 한국관광공사
  - 스크린샷 속 예시 사진 출처: Wikimedia Commons (CC BY-SA 4.0 등)
- [ ] 앱 콘텐츠
  - 광고: 없음 · 타겟층: 13세 이상
  - 콘텐츠 등급: 사용자끼리 소통 있음(커뮤니티 · 공동 편집 · 타임캡슐 보내기), 위치를 남에게 공유 안 함, 디지털 상품 없음
  - 앱 액세스: 심사용 구글 계정(2단계 인증 끔)과 로그인 안내 — 계정 정보는 Play Console에만 적어요
- [ ] 데이터 보안 (전송 암호화 예 · 삭제 요청 가능 예 · 다른 회사에 공유 안 함)

  | 항목 | 모음 | 필수 |
  |---|---|---|
  | 위치 (대략적 · 정확한) — 지역 인증 · 위치 캡슐 · 주변 추천, 앱 쓰는 동안만 | 예 | 아니요 |
  | 사용자 ID — 소셜 회원 번호 | 예 | 예 |
  | 사진 · 동영상 — 아카이브 · 캡슐 · 프로필 (촬영 정보 EXIF 포함될 수 있음) | 예 | 아니요 |
  | 기타 앱 내 메시지 — 다른 사람에게 보내는 타임캡슐 | 예 | 아니요 |
  | 기타 사용자 생성 콘텐츠 — 일정 · 아카이브 글 · 게시물 · 댓글 | 예 | 아니요 |
  | 이름 · 이메일 · 전화번호 · 비정상 종료 기록 · 분석 · 광고 ID | 아니요 | |

  - 권한: 인터넷 · 네트워크 상태 · 위치(포그라운드만, 백그라운드 위치 없음)
  - 사진은 시스템 사진 선택기로 고른 것만 받아서 사진 권한 없음
  - 알림은 앱 안 알림함뿐 (푸시 · 알림 권한 · FCM 없음)

### 로그인 (안 하면 테스터 · 심사자가 로그인 못 해요)
- [ ] Play 앱 서명 SHA-1을 구글 OAuth 안드로이드 클라이언트와 카카오 키 해시에 등록 (5번)
- [ ] Google Cloud › OAuth 동의 화면 게시 상태를 '프로덕션'으로
- [ ] 네이버 개발자센터 검수 요청 → '서비스 적용' 상태로
