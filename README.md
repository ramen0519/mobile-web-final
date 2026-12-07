# 재료 스캔 기반 맞춤 레시피·식생활 도우미

모바일/웹서비스 프로젝트 FinalTerm

## 폴더 구성

| 폴더 | 내용 |
|---|---|
| `Edge_System/yolov5/` | YOLOv5 + YOLOE 재료 검출, 새 재료를 확정해서 서버에 게시 (`detect.py`, `changedetection.py`) |
| `Service_System/` | Django 서버 (이미지 블로그, REST API, GPT 재료 이름·레시피 추천, RAG 챗봇) |
| `Client_System/` | Android 앱 (로그인·회원가입, 내 재료 목록, 레시피 추천, 챗봇) |
| `url.txt` | 서비스 URL, 소스코드 주소, 조회용 계정 |

## 환경변수

값은 저장소에 넣지 않습니다.

| 이름 | 쓰는 곳 | 내용 |
|---|---|---|
| `DJANGO_SECRET_KEY` | Service_System | 장고 비밀키 |
| `OPENAI_API_KEY` | Service_System | OpenAI API 키 (재료 이름, 레시피 추천, 챗봇, `rag_build.py`) |
| `BLOG_HOST` | Edge_System | 게시할 서버 주소 (없으면 `http://127.0.0.1:8000`) |
| `BLOG_USERNAME` | Edge_System | 게시할 계정 |
| `BLOG_PASSWORD` | Edge_System | 게시할 계정의 비밀번호 |

## Service_System (Django 서버)

Windows PowerShell 기준

```
cd Service_System
python -m venv ./venv
.\venv\Scripts\Activate.ps1
pip install -r requirements.txt
$env:DJANGO_SECRET_KEY = '...'
$env:OPENAI_API_KEY = '...'
python manage.py migrate
python manage.py createsuperuser
python manage.py runserver
```

- `rag_index.json`은 `rag_docs/`의 문서를 잘라서 임베딩한 결과입니다. 문서를 바꾸면 `python rag_build.py`로 다시 만듭니다.
- PythonAnywhere에서는 WSGI 설정 파일에서 두 환경변수를 넣습니다. 값은 저장소 밖에 둡니다.

## Edge_System (YOLOv5 + YOLOE)

```
cd Edge_System/yolov5
python -m venv ./venv
.\venv\Scripts\Activate.ps1
pip install -r requirements.txt
$env:BLOG_HOST = 'https://ramen0519.pythonanywhere.com'
$env:BLOG_USERNAME = '...'
$env:BLOG_PASSWORD = '...'
python detect.py --weights yoloe-26s-seg.pt --conf-thres 0.15 --source 0
```

- 찾을 재료 목록은 `food_names.txt`입니다.
- YOLOE 가중치(`yoloe-26s-seg.pt`, `mobileclip2_b.ts`)는 저장소에 없고, 처음 실행할 때 자동으로 받습니다.
- YOLOv5 기본 모델로 실행하려면 `python detect.py --source 0`

## Client_System (Android 앱)

- Android Studio에서 `Client_System` 폴더를 열고 Run (minSdk 33)
- 서버 주소는 `MainActivity.java`의 `site_url`입니다. 로컬 서버 주소는 바로 아래 주석 줄에 있습니다.
- 앱에서 회원가입하거나 `url.txt`의 조회용 계정으로 로그인합니다.

## 사용 순서

1. 앱에서 회원가입 (알레르기 선택)
2. 에지를 같은 계정(`BLOG_USERNAME`)으로 실행하고 카메라 앞에 재료를 놓음 → 새 재료가 서버에 게시됨
3. 앱에서 동기화 → 레시피 추천, 챗봇에게 질문하기

앱은 로그인한 계정이 올린 재료만 보여 주므로 에지와 앱은 같은 계정을 씁니다.

## 외부 코드와 자료

- `Edge_System/yolov5/`: [ultralytics/yolov5](https://github.com/ultralytics/yolov5) (AGPL-3.0, `LICENSE` 포함)
- 서버와 앱의 기본 코드: 수업 강의 코드 (ch03, ch05, ch08)
- `Service_System/rag_docs/`: 보건복지부 「2025 한국인 영양소 섭취기준」 요약본, 「한국인을 위한 식생활지침」(2021), 질병관리청 국가건강정보포털 「식품알레르기 관리하기」 (출처는 각 문서 안)
