import sqlite3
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
    from pydantic import BaseModel, constr, confloat

    class BookInput(BaseModel):
        title: constr(strip_whitespace=True, min_length=1, max_length=120)
        author: constr(strip_whitespace=True, min_length=1, max_length=120)
        price: confloat(ge=0, le=99999)


root = Path(__file__).parent
app = FastAPI(title='Books', version='1.0')


@contextmanager
def database():
    db = sqlite3.connect(root / 'books.sqlite')
    db.row_factory = sqlite3.Row
    try:
        with db:
            yield db
    finally:
        db.close()


with database() as db:
    db.execute('BEGIN IMMEDIATE')
    if not db.execute("SELECT 1 FROM sqlite_master WHERE name='books'").fetchone():
        db.execute('CREATE TABLE books(id INTEGER PRIMARY KEY AUTOINCREMENT,title TEXT,author TEXT,price REAL)')
        db.executemany('INSERT INTO books(title,author,price) VALUES (?,?,?)', [
            ('The Secret Garden', 'Frances Hodgson Burnett', 12),
            ('The Time Machine', 'H. G. Wells', 9),
            ('Little Women', 'Louisa May Alcott', 15)
        ])


@app.get('/')
def home():
    return FileResponse(root / 'sample.html')


@app.get('/api/books')
def books():
    with database() as db:
        return [dict(row) for row in db.execute('SELECT * FROM books ORDER BY id DESC')]


@app.get('/api/books/{book_id}')
def book(book_id: int):
    with database() as db:
        row = db.execute('SELECT * FROM books WHERE id=?', (book_id,)).fetchone()
        if not row:
            raise HTTPException(404)
        return dict(row)


@app.post('/api/books', status_code=201)
def add_book(data: BookInput):
    with database() as db:
        result = db.execute('INSERT INTO books(title,author,price) VALUES (?,?,?)', (data.title, data.author, data.price))
        return dict(id=result.lastrowid, **data.dict())


@app.delete('/api/books/{book_id}')
def remove_book(book_id: int):
    with database() as db:
        if not db.execute('DELETE FROM books WHERE id=?', (book_id,)).rowcount:
            raise HTTPException(404)
        return dict(id=book_id)


@app.get('/api/health')
def health():
    with database() as db:
        return dict(status='healthy', books_count=db.execute('SELECT count(*) FROM books').fetchone()[0])
