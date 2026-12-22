#!/usr/bin/env python3
"""Puts the prepared service pages into the CMS database, with a file that restores the previous ones.

PGSERVICE=<CMS service> cms_content.py plan                     shows what would change, changes nothing
PGSERVICE=<CMS service> cms_content.py apply SAVED.json [url]   saves the present pages, then writes all pages or one
PGSERVICE=<CMS service> cms_content.py undo SAVED.json          puts the saved pages back

Pages from pages.json are replaced whole. In the pages listed in zamiany.json only the given phrases change.

A page edited in the panel since the prepared version was written is refused, never overwritten.
"""
import json
import os
from pathlib import Path
import subprocess
import sys

CONTENT = Path(__file__).resolve().parents[2] / 'handoff/CMS/content'
FIELDS = ('document_title', 'document_description', 'page_body')


def sql(query, **values):
    # Values travel through standard input as JSON, never through the command line.
    script = 'BEGIN;\nCREATE TEMP TABLE input ON COMMIT DROP AS SELECT $json$' + json.dumps(values) + '$json$::jsonb AS v;\n' + query + '\nCOMMIT;\n'
    if json.dumps(values).count('$json$'):
        raise ValueError('Unsupported text in content')
    return subprocess.run(['psql', '-XqAt', '-v', 'ON_ERROR_STOP=1'], input=script, text=True, check=True,
                          stdout=subprocess.PIPE).stdout.strip()


def same(a, b):
    return ''.join((a or '').split()) == ''.join((b or '').split())


def state(urls):
    text = sql("SELECT coalesce(json_agg(to_jsonb(p)),'[]') FROM nclean_additional_pages p, input "
               "WHERE p.document_url IN (SELECT jsonb_array_elements_text(v->'urls'));", urls=urls)
    return {row['document_url']: row for row in json.loads(text)}


def prepare(only=None):
    wanted = [p for p in json.loads((CONTENT / 'pages.json').read_text('utf-8')) if only in (None, p['url'])]
    phrases = json.loads((CONTENT / 'zamiany.json').read_text('utf-8'))
    listed = [url for url in phrases['pages'] if only in (None, url)]
    if not wanted and not listed:
        raise ValueError('No such page')
    current = state([p['url'] for p in wanted] + listed)
    result = []
    for page in wanted:
        row = current.get(page['url'])
        body = (CONTENT / (page['url'] + '.html')).read_text('utf-8')
        if row is None:
            status = 'nowa' if page.get('new') else 'BRAK STRONY'
        elif same(row['page_body'], body) and row['document_title'] == page['title'] and row['document_description'] == page['description']:
            status = 'gotowe'
        elif page.get('new') or not same(row['page_body'], (CONTENT / (page['url'] + '-przed.html')).read_text('utf-8')):
            status = 'ZMIENIONA W PANELU'
        else:
            status = 'do zmiany'
        result.append((page, body, row, status))
    for url in listed:
        row = current.get(url)
        body = row['page_body'] if row else ''
        for old, new in phrases['replace']:
            body = body.replace(old, new)
        page = {'url': url, 'title': row and row['document_title'], 'description': row and row['document_description']}
        result.append((page, body, row, 'BRAK STRONY' if row is None else 'gotowe' if body == row['page_body'] else 'do zmiany'))
    return result


def plan(only=None):
    pages = prepare(only)
    for page, _, _, status in pages:
        print(status + ': /wroclaw/' + page['url'])
    return pages


def apply(saved, only=None):
    pages = plan(only)
    if any(status in ('BRAK STRONY', 'ZMIENIONA W PANELU') for _, _, _, status in pages):
        raise ValueError('Nic nie zmieniono. Sprawdź strony wypisane wielkimi literami.')
    changes = [(page, body, row) for page, body, row, status in pages if status != 'gotowe']
    if not changes:
        return
    # O_EXCL: an earlier copy is never overwritten.
    with open(os.open(saved, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600), 'w', encoding='utf-8') as out:
        json.dump([{'url': page['url'], 'before': row, 'written': {'document_title': page['title'],
                    'document_description': page['description'], 'page_body': body}} for page, body, row in changes], out)
    rows = [{'url': page['url'], 'title': page['title'], 'description': page['description'], 'body': body,
             'keywords': page.get('keywords', ''), 'old': row and row['page_body']} for page, body, row in changes]
    count = sql("""
        CREATE TEMP TABLE done(url text) ON COMMIT DROP;
        WITH r AS (SELECT x.* FROM input, jsonb_to_recordset(v->'rows') AS x(url text,title text,description text,body text,old text)),
        u AS (UPDATE nclean_additional_pages p SET document_title=r.title,document_description=r.description,page_body=r.body
              FROM r WHERE r.old IS NOT NULL AND p.document_url=r.url AND p.page_body=r.old RETURNING p.document_url)
        INSERT INTO done SELECT document_url FROM u;
        INSERT INTO nclean_additional_pages(document_title,document_description,document_keywords,document_url,page_body,show_link_in_footer)
        SELECT r.title,r.description,r.keywords,r.url,r.body,true FROM input,
            jsonb_to_recordset(v->'rows') AS r(url text,title text,description text,keywords text,body text,old text) WHERE r.old IS NULL;
        SELECT 1/(CASE WHEN (SELECT count(*) FROM done)=(SELECT count(*) FROM input,jsonb_array_elements(v->'rows') e WHERE e->>'old' IS NOT NULL)
                       THEN 1 ELSE 0 END);
        SELECT jsonb_array_length(v->'rows') FROM input;
        """, rows=rows)
    print('Zapisano stron: ' + count.splitlines()[-1] + '. Cofnięcie: undo ' + str(saved))


def undo(saved):
    pages = json.loads(Path(saved).read_text('utf-8'))
    current = state([p['url'] for p in pages])
    for page in pages:
        row = current.get(page['url'])
        if row is None or any(row[f] != page['written'][f] for f in FIELDS):
            raise ValueError('Strona ' + page['url'] + ' zmieniła się po wgraniu. Nic nie cofnięto.')
    sql("""
        UPDATE nclean_additional_pages p SET document_title=b->>'document_title',document_description=b->>'document_description',page_body=b->>'page_body'
        FROM input, jsonb_array_elements(v->'pages') e, LATERAL (SELECT e->'before' AS b) x
        WHERE jsonb_typeof(b)='object' AND p.document_url=e->>'url';
        DELETE FROM nclean_additional_pages p USING input, jsonb_array_elements(v->'pages') e
        WHERE jsonb_typeof(e->'before')='null' AND p.document_url=e->>'url';
        """, pages=pages)
    print('Przywrócono stron: ' + str(len(pages)))


if __name__ == '__main__':
    try:
        if not os.getenv('PGSERVICE'):
            raise ValueError('Ustaw PGSERVICE dla bazy CMS.')
        command, args = (sys.argv[1:2] or [''])[0], sys.argv[2:]
        if command == 'plan' and len(args) <= 1:
            plan(*args)
        elif command == 'apply' and len(args) in (1, 2):
            apply(*args)
        elif command == 'undo' and len(args) == 1:
            undo(*args)
        else:
            sys.exit(__doc__)
    except (ValueError, OSError, subprocess.CalledProcessError) as error:
        sys.exit('Przerwano: ' + (str(error) if not isinstance(error, subprocess.CalledProcessError) else 'baza odrzuciła zmianę, nic nie zapisano.'))
