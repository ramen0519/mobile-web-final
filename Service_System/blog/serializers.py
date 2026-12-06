from blog.models import Post, Profile, ALLERGIES, COOK_METHODS
from rest_framework import serializers

class PostSerializer(serializers.ModelSerializer):
    class Meta:
        model = Post
        fields = ('author', 'title', 'text', 'created_date', 'published_date', 'image')
        read_only_fields = ('author',) # 글쓴이는 서버가 정함

# 쉼표로 나눠서 정해진 목록에 있는지 확인
def check_list(value, choices):
    items = [s.strip() for s in value.split(',') if s.strip()]
    for item in items:
        if item not in choices:
            raise serializers.ValidationError(item + ' 항목은 고를 수 없습니다.')
    return ','.join(items)

class ProfileSerializer(serializers.ModelSerializer):
    class Meta:
        model = Profile
        fields = ('allergies', 'dislikes', 'cook_methods')
        extra_kwargs = {'cook_methods': {'required': True}}

    def validate_allergies(self, value):
        return check_list(value, ALLERGIES)

    def validate_cook_methods(self, value):
        value = check_list(value, COOK_METHODS)
        if value == '':
            raise serializers.ValidationError('조리방식을 하나 이상 고르세요.')
        return value
