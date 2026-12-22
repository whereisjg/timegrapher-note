# 워치노트 – Android 프로젝트

- 패키지 ID: `app.tgnote.timegrapher` (첫 업로드 후 변경 불가)
- minSdk 24 (Android 7.0) / targetSdk 36 (Android 16)
- 구독 상품: `pro_sub` (기본 요금제 `monthly`·`yearly`, Play Billing Library 8.0.0)
- 인터넷은 익명 통계 공유를 켰을 때만 사용(기본 꺼짐). 요청하는 권한은 마이크, 알림을 켤 때의 알림 권한

## 빌드 순서
1. Android Studio 최신 버전 설치 → **Open** → 이 폴더 선택 → Gradle 동기화가 끝날 때까지 대기
   - "Android Gradle Plugin을 업그레이드하라"는 안내가 나오면 그대로 진행해도 됩니다.
2. 폰을 USB로 연결(개발자 옵션 > USB 디버깅 켜기) → ▶ 실행으로 동작 확인
3. **Build > Generate Signed App Bundle or APK > Android App Bundle**
   - 처음이면 **Create new** 로 업로드 키(keystore)를 만듭니다.
   - **keystore 파일과 비밀번호는 절대 잃어버리면 안 됩니다.** 클라우드와 USB 두 곳에 백업하세요.
   - `release` 선택 → 완료되면 `app/release/app-release.aab` 생성
4. 새 버전을 올릴 때마다 `app/build.gradle.kts` 의 `versionCode` 를 1씩 올립니다.

## 코드
Kotlin + Jetpack Compose. `app/src/main/java/app/tgnote/timegrapher/` 아래 `engine`(소리 → 오차·진폭·비트 에러), `logic`(통계·알림·착용), `data`(저장·백업·목록), `ui`(화면), 바로 아래 파일들은 안드로이드 연결(마이크·알림·결제). 자세한 설명은 `CLAUDE.md`.

## 결제 동작
- 무료: 개별 틱 측정, 시계 1개, 기록 최근 5개
- 프로(구독 `pro_sub`): 약한 소리 측정, 시계 무제한, 기록 무제한과 자세별 비교, 착용 통계 전체
- 구독 상태는 앱을 열 때마다 구글 플레이에 다시 확인합니다(해지·만료·환불 시 자동 해제, 기록은 남음).
- 결제 테스트는 앱이 테스트 트랙에 올라간 뒤, Play Console > 설정 > 라이선스 테스트에 등록한 계정으로 할 수 있습니다.
