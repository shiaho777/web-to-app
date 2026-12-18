import json
from pathlib import Path
from django.db import connection
from django.http import FileResponse, JsonResponse
from django.views.decorators.csrf import ensure_csrf_cookie
from django.views.decorators.http import require_http_methods
from .models import Article


def prepare():
    with connection.cursor() as cursor:
        cursor.execute('CREATE TABLE IF NOT EXISTS mysite_article (id INTEGER PRIMARY KEY AUTOINCREMENT, title VARCHAR(120) NOT NULL, body TEXT NOT NULL, published BOOLEAN NOT NULL)')


@ensure_csrf_cookie
def dashboard(request):
    return FileResponse((Path(__file__).resolve().parents[1] / 'sample.html').open('rb'))


@require_http_methods(['GET', 'POST', 'DELETE'])
def articles(request):
    prepare()
    if request.method != 'GET':
        try:
            data = json.loads(request.body)
        except ValueError:
            return JsonResponse({}, status=400)
        if not isinstance(data, dict):
            return JsonResponse({}, status=400)
        key = data.get('id')
        if key is not None and (type(key) is not int or not 0 < key < 2 ** 63):
            return JsonResponse({}, status=400)
        if request.method == 'DELETE':
            deleted, _ = Article.objects.filter(pk=key).delete()
            if not deleted:
                return JsonResponse({}, status=404)
        else:
            title, body = data.get('title'), data.get('body')
            if not isinstance(title, str) or not title.strip() or len(title) > 120 or not isinstance(body, str) or len(body) > 8000:
                return JsonResponse({}, status=400)
            post = Article.objects.filter(pk=key).first() if key else Article()
            if not post:
                return JsonResponse({}, status=404)
            post.title, post.body, post.published = title.strip(), body, data.get('published') is True
            post.save()
    return JsonResponse({'articles': list(Article.objects.order_by('-id').values())})


def api_stats(request):
    prepare()
    return JsonResponse({'total': Article.objects.count(), 'published': Article.objects.filter(published=True).count()})
