from datetime import date, timedelta
from pathlib import Path
import os
from flask import Flask, jsonify, request, send_file

app = Flask(__name__)
page = Path(__file__).with_name('sample.html')


@app.get('/')
def index():
    return send_file(page)


@app.get('/api/stats')
def stats():
    days = request.args.get('days', 7, type=int)
    if days not in (7, 14, 30):
        return jsonify(error='days'), 400
    series = []
    for offset in range(days - 1, -1, -1):
        day = date.today() - timedelta(days=offset)
        visits = 120 + day.toordinal() * 31 % 107 + (55 if day.weekday() < 5 else 0)
        series.append(dict(date=day.isoformat(), visits=visits, orders=visits // 12 + day.day % 8))
    return jsonify(series=series)


if __name__ == '__main__':
    app.run(host='127.0.0.1', port=int(os.environ.get('PORT', 5000)))
