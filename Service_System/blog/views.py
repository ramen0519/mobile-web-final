from django.shortcuts import render, get_object_or_404, redirect
from django.utils import timezone
from django.contrib.auth.decorators import login_required
from django.contrib.auth.forms import UserCreationForm
import base64
import json
from django.conf import settings
from openai import OpenAI, OpenAIError
from langchain_core.output_parsers import StrOutputParser
from langchain_core.prompts import ChatPromptTemplate
from langchain_core.vectorstores import InMemoryVectorStore
from langchain_openai import ChatOpenAI, OpenAIEmbeddings
from .models import Post, Profile
from .forms import PostForm
from rest_framework import viewsets
from rest_framework.authtoken.models import Token
from rest_framework.decorators import action, api_view, permission_classes
from rest_framework.permissions import IsAuthenticated, AllowAny
from rest_framework.response import Response
from .serializers import PostSerializer, ProfileSerializer

def post_list(request):
    posts = Post.objects.filter(
        published_date__lte=timezone.now()
    ).order_by('published_date')
    return render(request, 'blog/post_list.html', {'posts': posts})

def post_detail(request, pk):
    post = get_object_or_404(Post, pk=pk)
    return render(request, 'blog/post_detail.html', {'post': post})

@login_required
def post_new(request):
    if request.method == "POST":
        form = PostForm(request.POST)
        if form.is_valid():
            post = form.save(commit=False)
            post.author = request.user
            post.published_date = timezone.now()
            post.save()
            return redirect('post_detail', pk=post.pk)
    else:
        form = PostForm()
    return render(request, 'blog/post_edit.html', {'form': form})

@login_required
def post_edit(request, pk):
    post = get_object_or_404(Post, pk=pk)
    if request.method == "POST":
        form = PostForm(request.POST, instance=post)
        if form.is_valid():
            post = form.save(commit=False)
            post.author = request.user
            post.published_date = timezone.now()
            post.save()
            return redirect('post_detail', pk=post.pk)
    else:
        form = PostForm(instance=post)
    return render(request, 'blog/post_edit.html', {'form': form})

def js_test(request):
    return render(request, 'blog/js_test.html', {})

class BlogImages(viewsets.ModelViewSet):
    queryset = Post.objects.all()
    serializer_class = PostSerializer

    def perform_create(self, serializer):
        serializer.save(author=self.request.user) # 토큰 주인을 글쓴이로

    # 로그인한 사람의 글 목록 (/api_root/Post/mine/)
    @action(detail=False, permission_classes=[IsAuthenticated])
    def mine(self, request):
        posts = Post.objects.filter(author=request.user).order_by('-published_date')
        serializer = self.get_serializer(posts, many=True)
        return Response(serializer.data)

# 오류 중 첫 번째 메시지 (앱에 그대로 보여줌)
def first_error(errors):
    for messages in errors.values():
        return messages[0]

# 앱 회원가입 (/api_root/signup/)
@api_view(['POST'])
@permission_classes([AllowAny])
def signup(request):
    form = UserCreationForm(request.data) # 아이디 중복, 비밀번호 확인은 장고 기본 폼으로
    serializer = ProfileSerializer(data=request.data)
    if not form.is_valid():
        return Response({'error': first_error(form.errors)}, status=400)
    if not serializer.is_valid():
        return Response({'error': first_error(serializer.errors)}, status=400)
    user = form.save()
    serializer.save(user=user)
    token = Token.objects.create(user=user)
    return Response({'token': token.key}, status=201)

# GPT에게 받을 답의 모양
RECIPE_SCHEMA = {
    'type': 'object',
    'properties': {
        'names': {'type': 'array', 'items': {'type': 'string'}}, # 사진 순서대로 재료 이름
        'recipes': {
            'type': 'array',
            'items': {
                'type': 'object',
                'properties': {
                    'name': {'type': 'string'}, # 레시피 이름
                    'ingredients': {'type': 'array', 'items': {'type': 'string'}}, # 쓰는 재료
                    'extra': {'type': 'array', 'items': {'type': 'string'}}, # 더 필요한 재료
                    'steps': {'type': 'array', 'items': {'type': 'string'}}, # 만드는 법
                },
                'required': ['name', 'ingredients', 'extra', 'steps'],
                'additionalProperties': False,
            },
        },
    },
    'required': ['names', 'recipes'],
    'additionalProperties': False,
}

PROMPT = """사진은 집에 있는 재료를 하나씩 찍은 것이다.
1. names: 사진마다 재료 이름을 한국어로 짧게 적는다 (사진 순서대로). 식재료가 아니면 "식재료 아님"으로 적고 레시피에 쓰지 않는다.
2. recipes: 레시피 2개를 만든다.
   첫 번째는 지금 재료만으로 만드는 것 (extra는 빈 목록).
   두 번째는 재료를 3개까지 더 사서 만드는 것 (extra에 더 살 재료).
- 사진 속 재료를 되도록 여러 개 쓴다. 케첩, 머스타드 같은 소스도 사진에 있으면 재료로 쓸 수 있다.
- 소금, 설탕, 간장, 식용유 같은 기본양념은 있다고 보고 재료에 적지 않는다.
- 알레르기 재료와 안 먹는 재료는 쓰지 않는다. 알레르기 성분이 들어 있는 양념도 쓰지 않는다.
- 할 수 있는 조리방식으로만 만든다.
- steps는 한 단계씩 짧게 적는다.

알레르기: {allergies}
안 먹는 재료: {dislikes}
할 수 있는 조리방식: {cook_methods}"""

# 레시피 추천 (/api_root/recipe/)
@api_view(['POST'])
@permission_classes([IsAuthenticated])
def recipe(request):
    # 오늘 올라온 내 사진만
    posts = list(Post.objects.filter(author=request.user, created_date__date=timezone.localdate()).order_by('created_date'))
    if not posts:
        return Response({'error': '오늘 올라온 사진이 없습니다.'}, status=400)

    profile, created = Profile.objects.get_or_create(user=request.user)
    text = PROMPT.format(allergies=profile.allergies or '없음',
                         dislikes=profile.dislikes or '없음',
                         cook_methods=profile.cook_methods or '제한 없음')
    content = [{'type': 'input_text', 'text': text}]
    for post in posts:
        with open(post.image.path, 'rb') as file:
            b64_image = base64.b64encode(file.read()).decode('utf-8')
        content.append({'type': 'input_image', 'image_url': 'data:image/jpeg;base64,' + b64_image})

    try:
        client = OpenAI(timeout=55, max_retries=0) # 키는 환경변수 OPENAI_API_KEY, 앱이 60초 기다림
        response = client.responses.create(
            model='gpt-6.2-sol',
            reasoning={'effort': 'high'},
            input=[{'role': 'user', 'content': content}],
            text={'format': {'type': 'json_schema', 'name': 'recipe', 'schema': RECIPE_SCHEMA, 'strict': True}},
        )
    except OpenAIError as e:
        print(e)
        return Response({'error': 'GPT를 부르지 못했습니다.'}, status=502)
    print(response.usage) # 사용한 토큰 수
    result = json.loads(response.output_text)

    # GPT가 붙인 이름으로 글 제목을 바꿈
    for post, name in zip(posts, result['names']):
        post.title = name
        post.save()
    return Response({'recipes': result['recipes']})

CHAT_PROMPT = ChatPromptTemplate.from_template("""아래 문서 내용만 보고 질문에 답한다.
문서에 없는 내용이면 "문서에서 찾지 못했습니다"라고 답한다.
휴대폰 화면에 보이므로 짧게, 마크다운 기호(**, #) 없이 쓴다.

문서: {context}
질문: {question}""")

database = None # rag_build.py로 만든 임베딩 (처음 질문할 때 불러옴)

# 식생활 질문 (/api_root/chat/)
@api_view(['POST'])
@permission_classes([IsAuthenticated])
def chat(request):
    global database
    question = request.data.get('question', '').strip()
    if not question:
        return Response({'error': '질문을 입력하세요.'}, status=400)

    try:
        if database is None:
            embedding = OpenAIEmbeddings(model='text-embedding-3-large')
            database = InMemoryVectorStore.load(str(settings.BASE_DIR / 'rag_index.json'), embedding)
        docs = database.similarity_search(question, k=4)
        context = '\n\n'.join(doc.page_content for doc in docs)

        llm = ChatOpenAI(model='gpt-6.2-sol', reasoning={'effort': 'low'}, timeout=55, max_retries=0)
        chain = CHAT_PROMPT | llm | StrOutputParser()
        answer = chain.invoke({'context': context, 'question': question})
    except OpenAIError as e:
        print(e)
        return Response({'error': 'GPT를 부르지 못했습니다.'}, status=502)
    return Response({'answer': answer})
