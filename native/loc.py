"""Physical production lines for the APK, by implementation language."""
from pathlib import Path
from collections import Counter

root = Path(__file__).resolve().parent
sources = [*root.glob('src/*.blood'), *root.glob('platform/*.kt'),
           *root.parent.glob('audio/*.blood'),
           *root.glob('bridge/*.blood'), *root.glob('src/*.c'), *root.glob('bridge/*.c'),
           *root.parent.glob('app/src/main/res/raw/*.agsl')]
counts = Counter()
for source in sources:
    if source.name == 'package.blood' or not source.is_file():
        continue
    test = block = False
    for original in source.read_text().splitlines():
        line = original.strip()
        if line.startswith('test "'):
            test = True
        if test:
            if original == '}':
                test = False
            continue
        if line.startswith("/*"):
            block = True
        if block:
            block = "*/" not in line
            continue
        if line and not line.startswith("//"):
            counts[source.suffix] += 1
total = sum(counts.values())
for name, count in counts.most_common():
    print(f'{name:8} {count:5} {count/total:7.2%}')
print(f'total    {total:5}')
