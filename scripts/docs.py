"""Prints the ER diagram (mermaid) from V1__schema.sql and the endpoint table from the controllers."""
import re, sys, pathlib
root = pathlib.Path(__file__).resolve().parent.parent / 'backend' / 'src' / 'main'
what = sys.argv[1]
if what == 'er':
    sql = (root / 'resources/db/migration/common/V1__schema.sql').read_text()
    print('erDiagram')
    rels = []
    for m in re.finditer(r'CREATE TABLE (\w+)\s*\((.*?)\n\);', sql, re.S):
        table, body = m.group(1), m.group(2)
        cols = []
        for line in body.split('\n'):
            line = line.strip().rstrip(',')
            c = re.match(r'(\w+)\s+([A-Z]+)', line)
            if c and c.group(1).upper() not in ('PRIMARY', 'CONSTRAINT', 'UNIQUE', 'FOREIGN', 'KEY', 'INDEX', 'CHECK'):
                key = ' PK' if 'PRIMARY KEY' in line else ''
                cols.append((c.group(1), c.group(2).lower(), key))
            for fk in re.finditer(r'(?:FOREIGN KEY\s*\((\w+)\)\s*)?REFERENCES\s+(\w+)', line):
                col = fk.group(1) or (c.group(1) if c else '')
                rels.append((fk.group(2), table, col))
        fkcols = {r[2] for r in rels if r[1] == table}
        print(f'  {table} {{')
        for name, typ, key in cols:
            key = key or (' FK' if name in fkcols else '')
            print(f'    {typ} {name}{key}')
        print('  }')
    for parent, child, col in rels:
        print(f'  {parent} ||--o{{ {child} : "{col}"')
else:
    codes = {'OK': '200', 'CREATED': '201', 'NO_CONTENT': '204'}
    for f in sorted((root / 'java/kz/techshop/web').rglob('*Controller.java')):
        lines = f.read_text().split('\n')
        base = next((re.search(r'@RequestMapping\("([^"]*)"\)', l).group(1) for l in lines if '@RequestMapping(' in l), '')
        for i, line in enumerate(lines):
            m = re.search(r'@(Get|Post|Put|Delete)Mapping(?:\("([^"]*)"\))?', line)
            if not m:
                continue
            code = 'OK'
            for nxt in lines[i + 1:i + 4]:
                st = re.search(r'HttpStatus\.(\w+)', nxt)
                if '@ResponseStatus' in nxt and st:
                    code = st.group(1)
            role = 'ADMIN' if base.startswith('/api/admin') else ''
            print(f'| {m.group(1).upper()} | `{base + (m.group(2) or "")}` | {codes.get(code, code)} | {f.stem.replace("Controller", "")} |')
