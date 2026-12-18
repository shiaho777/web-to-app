import subprocess
import shutil
from pathlib import Path
from tempfile import TemporaryDirectory

samples = Path(__file__).resolve().parents[1] / 'app/src/main/assets/sample_projects'
runtimes = {
    'vue-demo': {'vue': 'dist/vue.runtime.global.prod.js'},
    'react-demo': {'react': 'umd/react.production.min.js', 'react-dom': 'umd/react-dom.production.min.js'}
}

def bundle(name, packages, root):
    for filename in ['package.json', 'package-lock.json']:
        shutil.copy(samples / name / filename, root)
    subprocess.run(['npm', 'ci', '--ignore-scripts', '--no-audit', '--no-fund'], cwd=root, check=True)
    modules = root / 'node_modules'
    sources = []
    notices = []
    for package, script in packages.items():
        sources.append((modules / package / script).read_text())
        notices.append(package + '\n' + (modules / package / 'LICENSE').read_text())
    result = subprocess.run(
        [modules / '.bin/esbuild', '--minify-whitespace', '--legal-comments=none'],
        input=';\n'.join(sources), capture_output=True, text=True, check=True
    )
    (samples / 'ui' / f'{name}.runtime.js').write_text(result.stdout)
    (samples / 'ui' / f'{name}.notice.txt').write_text('\n'.join(notices))

if __name__ == '__main__':
    for name, packages in runtimes.items():
        with TemporaryDirectory() as temp:
            bundle(name, packages, Path(temp))
