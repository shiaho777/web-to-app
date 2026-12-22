import os
import re
from pathlib import Path
from flask import Flask, jsonify, request, send_file

app = Flask(__name__)
app.config['MAX_CONTENT_LENGTH'] = 4 * 1024 * 1024
page = Path(__file__).with_name('sample.html')
levels = re.compile(r'(?:^|\s)(VERBOSE|DEBUG|INFO|WARN(?:ING)?|ERROR|FATAL|[VDIWEF])(?=[ /:\]]|$)', re.I)


@app.get('/')
def index():
    return send_file(page)


@app.post('/api/logs')
def logs():
    value = request.get_json()
    if not isinstance(value, dict) or not isinstance(value.get('log'), str):
        return jsonify(error='log'), 400
    lines = value['log'].split('\n')
    if lines and not lines[-1]:
        lines.pop()
    if len(lines) > 20000:
        return jsonify(error='lines'), 413
    return jsonify(levels=[match[1][0].upper() if (match := levels.search(line)) else '-' for line in lines])


if __name__ == '__main__':
    app.run(host='127.0.0.1', port=int(os.environ.get('PORT', 5000)))
