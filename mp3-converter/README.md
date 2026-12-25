# 동영상 MP3 변환기 (Android)
Android 10 이상 ARM64 스마트폰용, 로컬 동영상 파일의 첫 번째 오디오 트랙을 디코딩하고 LAME으로 128/192/320 kbps MP3를 인코딩합니다. 광고, 네트워크 권한 및 외부 서버 전송 없이 사용자의 기기에서만 변환합니다. 원본 파일은 읽기만 합니다. 결과는 Music/MP3Converter에 저장합니다.
Android 미디어 디코더가 지원하는 컨테이너/코덱 및 모노/스테레오에 한정됩니다. DRM 파일 및 오디오 트랙 없는 동영상은 지원하지 않습니다.

GitHub Actions의 Video to MP3 APK 워크플로로 빌드합니다. ARM64 NDK, Android SDK 35, JDK 17, Gradle 8.9 필요. LAME 3.100은 LGPL 라이브러리이며 별도 공유 라이브러리로 로드합니다. 원본 및 라이선스: https://lame.sourceforge.io/ 및 https://deb.debian.org/debian/pool/main/l/lame/lame_3.100.orig.tar.gz . APK assets에 LAME 라이선스 포함. 아래 워크플로 및 소스에서 라이브러리를 교체하고 다시 빌드할 수 있습니다.
