from django.db import models


class Article(models.Model):
    title = models.CharField(max_length=120)
    body = models.TextField()
    published = models.BooleanField(default=False)
