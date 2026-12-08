# 출시용 빌드의 R8 규칙.
#
# kotlinx.serialization · OkHttp · Coil · Compose · Navigation3는 라이브러리 안에 규칙이 들어 있어서
# 여기 적지 않는다. 아래는 공식 문서가 "직접 넣으라"고 한 것과, 스택 트레이스를 읽기 위한 것뿐이다.

# 크래시 스택 트레이스의 줄 번호를 남긴다. 파일 이름은 감춘다.
# (Play Console에 mapping.txt가 올라가면 원래 이름으로 풀어 준다)
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# 카카오맵 (공식 가이드: 지도 엔진이 네이티브 코드에서 이름으로 클래스를 찾는다)
-keep class com.kakao.vectormap.** { *; }
-keep interface com.kakao.vectormap.**

# 카카오 로그인 (공식 가이드: 응답 모델을 Gson이 필드 이름으로 채운다)
-keep class com.kakao.sdk.**.model.* { <fields>; }
-keep class * extends com.google.gson.TypeAdapter
-keep interface com.kakao.sdk.**.*Api

# 네이버 로그인 (공식 가이드)
-keep public class com.nhn.android.naverlogin.** { public protected *; }
-keep class com.navercorp.nid.** { *; }
