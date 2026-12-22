import sqlite3
from urllib.parse import urlsplit
from pathlib import Path
from contextlib import contextmanager
import sys


@contextmanager
def eager_model_annotations():
    if sys.version_info < (3, 14):
        yield
        return

    import annotationlib
    from pydantic.main import ModelMetaclass

    original = ModelMetaclass.__new__

    def create_model(cls, name, bases, namespace, **kwargs):
        annotate = annotationlib.get_annotate_from_class_namespace(namespace)
        if annotate and '__annotations__' not in namespace:
            namespace['__annotations__'] = annotationlib.call_annotate_function(
                annotate, annotationlib.Format.FORWARDREF
            )
        return original(cls, name, bases, namespace, **kwargs)

    ModelMetaclass.__new__ = staticmethod(create_model)
    try:
        yield
    finally:
        ModelMetaclass.__new__ = staticmethod(original)


with eager_model_annotations():
    from fastapi import FastAPI, HTTPException
    from fastapi.responses import FileResponse
    from pydantic import BaseModel, constr

    class SiteInput(BaseModel):
        name: constr(strip_whitespace=True, min_length=1, max_length=120)
        url: constr(strip_whitespace=True, min_length=1, max_length=2048)
        category: constr(strip_whitespace=True, max_length=120) = ''


root = Path(__file__).parent
app = FastAPI(title='WebToApp Sites', version='1.0')


@contextmanager
def database():
    db = sqlite3.connect(root / 'sites.sqlite')
    db.row_factory = sqlite3.Row
    try:
        with db:
            yield db
    finally:
        db.close()


with database() as db:
    db.execute('CREATE TABLE IF NOT EXISTS sites(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT, url TEXT, category TEXT)')


@app.get('/')
def home():
    return FileResponse(root / 'sample.html')


@app.get('/api/sites')
def sites():
    with database() as db:
        return [dict(row) for row in db.execute('SELECT * FROM sites ORDER BY id DESC')]


def fields(site):
    try:
        parsed = urlsplit(site.url)
        if parsed.scheme not in ('https', 'http') or not parsed.hostname or parsed.username is not None:
            raise ValueError()
        if any(c.isspace() or c == '\\' for c in site.url) or parsed.port == 0:
            raise ValueError()
    except ValueError:
        raise HTTPException(422, 'url')
    return site.name, site.url, site.category


@app.post('/api/sites', status_code=201)
def create(site: SiteInput):
    with database() as db:
        row = db.execute('INSERT INTO sites(name,url,category) VALUES (?,?,?)', fields(site))
        return dict(id=row.lastrowid)


@app.put('/api/sites/{site_id}')
def update(site_id: int, site: SiteInput):
    with database() as db:
        if not db.execute('UPDATE sites SET name=?, url=?, category=? WHERE id=?', (*fields(site), site_id)).rowcount:
            raise HTTPException(404)
        return dict(id=site_id)


@app.delete('/api/sites/{site_id}')
def remove(site_id: int):
    with database() as db:
        if not db.execute('DELETE FROM sites WHERE id=?', (site_id,)).rowcount:
            raise HTTPException(404)
        return dict(id=site_id)
