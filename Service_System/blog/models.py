from django.db import models
from django.utils import timezone

class Post(models.Model):
    author = models.ForeignKey('auth.User', on_delete=models.CASCADE)
    title = models.CharField(max_length=200)
    text = models.TextField()
    created_date = models.DateTimeField(default=timezone.now)
    published_date = models.DateTimeField(blank=True, null=True)
    image = models.ImageField(upload_to='images/%Y/%m/%d/', default='images/default_error.png')

    def publish(self):
        self.published_date = timezone.now()
        self.save()

    def __str__(self):
        return self.title

ALLERGIES = ['달걀', '우유', '밀', '대두', '땅콩', '호두', '메밀', '새우', '게', '고등어']
COOK_METHODS = ['끓이기', '볶기', '굽기', '찌기', '튀기기', '전자레인지', '불 없이']

# 회원가입 때 받는 내 조건
class Profile(models.Model):
    user = models.OneToOneField('auth.User', on_delete=models.CASCADE)
    allergies = models.CharField(max_length=200, blank=True) # 쉼표로 구분
    dislikes = models.CharField(max_length=200, blank=True) # 안 먹는 재료 (직접 입력)
    cook_methods = models.CharField(max_length=200, blank=True) # 할 수 있는 조리방식

    def __str__(self):
        return self.user.username