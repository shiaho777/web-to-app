from django.urls import path
from . import views

urlpatterns = [
    path('', views.dashboard),
    path('api/articles', views.articles),
    path('api/stats', views.api_stats),
]
