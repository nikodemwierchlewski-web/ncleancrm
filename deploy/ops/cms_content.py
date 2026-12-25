#!/usr/bin/env python3
"""Puts the prepared service pages into the CMS database, with a file that restores the previous ones.

PGSERVICE=<CMS service> cms_content.py plan                     shows what would change, changes nothing
PGSERVICE=<CMS service> cms_content.py apply SAVED.json [url]   saves the present pages, then writes all pages or one
PGSERVICE=<CMS service> cms_content.py undo SAVED.json [url]    puts the saved pages back, all or one
cms_content.py photos UPLOADS                                   copies photos already on the site under the names used by the new posts and districts
                                                                 and checks that the new photos from the owner are there

Pages from pages.json are replaced whole. "photos" there are new photos, which the owner sends as an archive. In the pages listed in zamiany.json the titles, the descriptions and the
given phrases change, the sections or questions listed in "cut" disappear, and so does all text that fits "drop".
"photos" replaces the section with the photo: a new heading, a new text and photos under names with the district. The
copies carry a description, the author and the rights (EXIF), and nothing else from the phone that took them.
"questions" are the district's own questions, added at the end of its list.
In the blog posts from posts.json the titles, the descriptions for Google and of the photos, and the given phrases change,
and "drop" works there too.
A post marked "new" is added with the text from its own file, signed by the author of the newest post. Undo removes it.
In the services from uslugi.json single texts change: the description and the items of "Jak czyścimy", "Warto wiedzieć"
and "Pytania i odpowiedzi". "replace" gives the old and the new text, "remove" the items that disappear. A text the owner
has already changed in the panel stays as the owner wrote it.

A page edited in the panel since the prepared version was written is refused, never overwritten.
"""
import html
import json
import os
from pathlib import Path
import re
import shutil
import struct
import subprocess
import sys

CONTENT = Path(__file__).resolve().parents[2] / 'handoff/CMS/content'
FIELDS = ('document_title', 'document_description', 'page_body')
POST_FIELDS = ('title', 'html_title', 'html_description', 'image_alt', 'body')


def sql(query, **values):
    # Values travel through standard input as JSON, never through the command line.
    script = 'BEGIN;\nCREATE TEMP TABLE input ON COMMIT DROP AS SELECT $json$' + json.dumps(values) + '$json$::jsonb AS v;\n' + query + '\nCOMMIT;\n'
    if json.dumps(values).count('$json$'):
        raise ValueError('Unsupported text in content')
    return subprocess.run(['psql', '-XqAt', '-v', 'ON_ERROR_STOP=1'], input=script, text=True, check=True,
                          stdout=subprocess.PIPE).stdout.strip()


# All posts or none: a post changed in the meantime stops the whole transaction. The date of an old post stays.
POST_UPDATE = """
        CREATE TEMP TABLE done_posts(url text) ON COMMIT DROP;
        WITH u AS (UPDATE post p SET title=e->'new'->>'title',html_title=e->'new'->>'html_title',
                   html_description=e->'new'->>'html_description',image_alt=e->'new'->>'image_alt',body=e->'new'->>'body'
                   FROM input, jsonb_array_elements(v->'posts') e WHERE p.html_url=e->>'url' AND p.body=e->'old'->>'body'
                   AND jsonb_typeof(e->'new')='object' RETURNING p.html_url),
        n AS (INSERT INTO post(html_url,title,html_title,html_description,image_alt,image_file_path,body,images,published,created_at,updated_at,account_id)
              SELECT e->>'url',e->'new'->>'title',e->'new'->>'html_title',e->'new'->>'html_description',e->'new'->>'image_alt',e->>'photo',e->'new'->>'body',
                     '{}',true,localtimestamp,localtimestamp,(SELECT account_id FROM post ORDER BY created_at DESC,id DESC LIMIT 1)
              FROM input, jsonb_array_elements(v->'posts') e WHERE jsonb_typeof(e->'old')='null'
              AND NOT EXISTS (SELECT 1 FROM post WHERE html_url=e->>'url') RETURNING html_url),
        d AS (DELETE FROM post p USING input, jsonb_array_elements(v->'posts') e WHERE jsonb_typeof(e->'new')='null'
              AND p.html_url=e->>'url' AND p.body=e->'old'->>'body' RETURNING p.html_url)
        INSERT INTO done_posts SELECT html_url FROM u UNION ALL SELECT html_url FROM n UNION ALL SELECT html_url FROM d;
        SELECT 1/(CASE WHEN (SELECT count(*) FROM done_posts)=(SELECT jsonb_array_length(v->'posts') FROM input) THEN 1 ELSE 0 END);
        """


# The texts of a service are replaced whole, only when they still are what was read before.
OFFER_LISTS = """
        coalesce(o.offer_description,'') AS description,
        (SELECT coalesce(jsonb_agg(h.offcanvas_how_we_clean ORDER BY h.ctid),'[]') FROM offer_offcanvas_how_we_clean h WHERE h.offer_id=o.id) AS how,
        (SELECT coalesce(jsonb_agg(g.offcanvas_good_to_know ORDER BY g.ctid),'[]') FROM offer_offcanvas_good_to_know g WHERE g.offer_id=o.id) AS good,
        (SELECT coalesce(jsonb_agg(jsonb_build_array(q.question,q.answer) ORDER BY q.ctid),'[]') FROM offer_qa q WHERE q.offer_id=o.id) AS qa
        """
OFFER_UPDATE = """
        CREATE TEMP TABLE done_offers ON COMMIT DROP AS SELECT x.id, e->'new' AS lists FROM input, jsonb_array_elements(v->'offers') e
            JOIN (SELECT o.id,o.offcanvas_option,""" + OFFER_LISTS + """ FROM offer o) x
            ON x.offcanvas_option=e->>'offer' AND x.good=e->'old'->'good' AND x.qa=e->'old'->'qa'
            AND x.how=e->'old'->'how' AND x.description=e->'old'->>'description';
        SELECT 1/(CASE WHEN (SELECT count(*) FROM done_offers)=(SELECT jsonb_array_length(v->'offers') FROM input) THEN 1 ELSE 0 END);
        UPDATE offer o SET offer_description=d.lists->>'description' FROM done_offers d WHERE o.id=d.id AND coalesce(o.offer_description,'')<>d.lists->>'description';
        -- The lists have no column with their order. The site shows them as the rows lie in the table, and a new row may land
        -- in free space before the others. Every attempt leaves its deleted rows there, so the next one has less of it.
        DO $do$ BEGIN FOR attempt IN 1..50 LOOP
            DELETE FROM offer_offcanvas_how_we_clean WHERE offer_id IN (SELECT id FROM done_offers);
            DELETE FROM offer_offcanvas_good_to_know WHERE offer_id IN (SELECT id FROM done_offers);
            DELETE FROM offer_qa WHERE offer_id IN (SELECT id FROM done_offers);
            INSERT INTO offer_offcanvas_how_we_clean(offer_id,offcanvas_how_we_clean)
                SELECT id,t FROM done_offers, jsonb_array_elements_text(lists->'how') WITH ORDINALITY AS l(t,n) ORDER BY id,n;
            INSERT INTO offer_offcanvas_good_to_know(offer_id,offcanvas_good_to_know)
                SELECT id,t FROM done_offers, jsonb_array_elements_text(lists->'good') WITH ORDINALITY AS l(t,n) ORDER BY id,n;
            INSERT INTO offer_qa(offer_id,question,answer)
                SELECT id,t->>0,t->>1 FROM done_offers, jsonb_array_elements(lists->'qa') WITH ORDINALITY AS l(t,n) ORDER BY id,n;
            EXIT WHEN NOT EXISTS (SELECT 1 FROM done_offers d JOIN (SELECT o.id,""" + OFFER_LISTS + """ FROM offer o) x ON x.id=d.id
                WHERE x.how<>d.lists->'how' OR x.good<>d.lists->'good' OR x.qa<>d.lists->'qa');
        END LOOP; END $do$;
        """


def same(a, b):
    return ''.join((a or '').split()) == ''.join((b or '').split())


def state(urls):
    text = sql("SELECT coalesce(json_agg(to_jsonb(p)),'[]') FROM nclean_additional_pages p, input "
               "WHERE p.document_url IN (SELECT jsonb_array_elements_text(v->'urls'));", urls=urls)
    return {row['document_url']: row for row in json.loads(text)}


def post_state(urls):
    text = sql("SELECT coalesce(json_agg(json_build_object('html_url',html_url,'title',title,'html_title',html_title,"
               "'html_description',html_description,'image_alt',image_alt,'body',body)),'[]') FROM post, input "
               "WHERE html_url IN (SELECT jsonb_array_elements_text(v->'urls'));", urls=urls)
    return {row['html_url']: row for row in json.loads(text)}


def prepare_posts(only=None):
    """[(url, before or None, after, status)]"""
    wanted = [p for p in json.loads((CONTENT / 'posts.json').read_text('utf-8')) if only in (None, p['url'])]
    drop = json.loads((CONTENT / 'zamiany.json').read_text('utf-8'))['drop']
    current = post_state([p['url'] for p in wanted])
    result = []
    for post in wanted:
        row = current.get(post['url'])
        if post.get('new'):
            after = {**post['after'], 'body': (CONTENT / (post['url'] + '.html')).read_text('utf-8')}
            before = row and {field: row[field] for field in POST_FIELDS}
            result.append((post['url'], before, after, 'nowy' if row is None else 'gotowe' if before == after else 'ZMIENIONY W PANELU'))
            continue
        if row is None:
            result.append((post['url'], None, None, 'BRAK WPISU'))
            continue
        before = {field: row[field] for field in POST_FIELDS}
        after = dict(before)
        edited = False
        for field, value in post['after'].items():
            edited = edited or (before[field] or '').strip() not in (post['before'][field].strip(), value)
            after[field] = value
        for old, new in post['replace']:
            if old in after['body']:
                after['body'] = after['body'].replace(old, new)
            else:
                edited = edited or new not in after['body']
        for pattern in drop:
            after['body'] = re.sub(pattern, '', after['body'])
        result.append((post['url'], before, after, 'ZMIENIONY W PANELU' if edited else 'gotowe' if before == after else 'do zmiany'))
    return result


def offer_state(names):
    text = sql("SELECT coalesce(json_agg(x),'[]') FROM (SELECT o.offcanvas_option," + OFFER_LISTS + " FROM offer o, input "
               "WHERE o.offcanvas_option IN (SELECT jsonb_array_elements_text(v->'names'))) x;", names=names)
    return {row.pop('offcanvas_option'): row for row in json.loads(text)}


def prepare_offers(only=None):
    """[(name, before or None, after, status)]"""
    wanted = [o for o in json.loads((CONTENT / 'uslugi.json').read_text('utf-8')) if only in (None, o['offer'])]
    current = offer_state([o['offer'] for o in wanted])
    result = []
    for offer in wanted:
        row = current.get(offer['offer'])
        if row is None:
            result.append((offer['offer'], None, None, 'nie ma, pominięta'))
            continue
        # Teksty zmienia się i usuwa po treści, więc dopisane i poprawione w panelu zostają.
        gone = [''.join(text.split()) for text in offer.get('remove', ())]
        fresh = {''.join(old.split()): new for old, new in offer.get('replace', ())}
        change = lambda text: fresh.get(''.join((text or '').split()), text)
        left = [change(text) for text in row['good'] if ''.join((text or '').split()) not in gone]
        questions = [[change(text) for text in pair] for pair in row['qa'] if ''.join((pair[0] or '').split()) not in gone]
        if len(questions) != len(row['qa']):
            questions = [[re.sub(r'^\s*\d+\.', f'{number}.', text or '') for text in pair] for number, pair in enumerate(questions, 1)]
        after = {'description': change(row['description']), 'how': [change(text) for text in row['how']], 'good': left, 'qa': questions}
        result.append((offer['offer'], row, after, 'gotowe' if after == row else 'do zmiany'))
    return result


def cut(body, tag, phrase):
    """Removes the innermost <tag> that holds the phrase."""
    at = body.find(phrase)
    if at < 0:
        return body
    start, end, depth = -1, -1, 0
    for mark in reversed(list(re.finditer(rf'<(/?){tag}\b', body[:at]))):
        depth += 1 if mark[1] else -1
        if depth < 0:
            start = mark.start()
            break
    depth = 0
    for mark in re.finditer(rf'<(/?){tag}\b[^>]*>', body[at:]):
        depth += -1 if mark[1] else 1
        if depth < 0:
            end = at + mark.end()
            break
    if start < 0 or end < 0:
        raise ValueError('Nie można wyciąć fragmentu: ' + phrase)
    return body[:start] + body[end:]


def with_photos(body, photos):
    """Puts the photos of a district in place of the section with the old one. A page that has them stays as it is."""
    names = [name for name, *_ in photos['files']]
    if all('/uploads/' + name in body for name in names) or '<img' not in body:
        return body
    at = body.index('<img')
    start, end = body.rfind('<section', 0, at), body.find('</section>', at)
    if start < 0 or end < 0:
        raise ValueError('Nie ma sekcji ze zdjęciem: ' + names[0])
    anchor = re.match(r'<section[^>]*?\sid="([^"]+)"', body[start:])
    frames = [f'<div style="position: relative;"><img src="../../../uploads/{name}" alt="{html.escape(alt)}" loading="lazy">'
              f'<div class="nclean-badge">{html.escape(caption, quote=False)}</div></div>' for name, _, alt, caption in photos['files']]
    return (body[:start] + '<section' + (f' id="{anchor[1]}"' if anchor else '') + '>\n<h2>' + html.escape(photos['title'], quote=False)
            + '</h2>\n<p>' + html.escape(photos['text'], quote=False) + '</p>\n<div class="nclean-grid-3">\n' + '\n'.join(frames)
            + '\n</div>\n<p class="nclean-small-text">Zdjęcia z naszych prac we Wrocławiu i okolicach.</p>\n' + body[end:])


def with_questions(body, questions):
    """Adds the district's own questions after the last one on the page. A question that is there stays as it is."""
    for question, answer in questions:
        at = body.rfind('</details>')
        if at < 0:
            raise ValueError('Nie ma listy pytań: ' + question)
        if question not in body:
            body = (body[:at] + '</details>\n<details><summary>' + html.escape(question, quote=False) + '</summary><p>'
                    + html.escape(answer, quote=False) + '</p></details>' + body[at + len('</details>'):])
    return body


def changed(url, body, phrases):
    """The page after all changes from zamiany.json. Done twice it gives the same."""
    own = phrases['each'][url]
    for old, new in phrases['replace']:
        body = body.replace(old, new)
    for tag, phrase in own['cut']:
        body = cut(body, tag, phrase)
    for old, new in own['replace']:
        body = body.replace(old, new)
    if own.get('photos'):
        body = with_photos(body, own['photos'])
    body = with_questions(body, own.get('questions', []))
    for pattern in phrases['drop']:
        body = re.sub(pattern, '', body)
    return body


def prepare(only=None):
    wanted = [p for p in json.loads((CONTENT / 'pages.json').read_text('utf-8')) if only in (None, p['url'])]
    phrases = json.loads((CONTENT / 'zamiany.json').read_text('utf-8'))
    listed = [url for url in phrases['pages'] if only in (None, url)]
    if not wanted and not listed and not prepare_posts(only) and not prepare_offers(only):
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
        body = changed(url, row['page_body'], phrases) if row else ''
        own = phrases['each'][url]
        page = {'url': url, 'title': own['title'][1], 'description': own['description'][1]}
        if row is None:
            status = 'BRAK STRONY'
        elif not any(same(row['document_title'], text) for text in own['title']) or not any(same(row['document_description'], text) for text in own['description']):
            status = 'ZMIENIONA W PANELU'
        else:
            status = 'gotowe' if (body, page['title'], page['description']) == (row['page_body'], row['document_title'], row['document_description']) else 'do zmiany'
        result.append((page, body, row, status))
    return result


def plan(only=None):
    pages = prepare(only)
    for page, _, _, status in pages:
        print(status + ': /wroclaw/' + page['url'])
    posts = prepare_posts(only)
    for url, _, _, status in posts:
        print(status + ': /blog/' + url)
    offers = prepare_offers(only)
    for name, _, _, status in offers:
        print(status + ': usługa ' + name)
    return pages, posts, offers


def apply(saved, only=None):
    pages, posts, offers = plan(only)
    if any(status.isupper() for *_, status in pages + posts + offers):
        raise ValueError('Nic nie zmieniono. Sprawdź strony wypisane wielkimi literami.')
    changes = [(page, body, row) for page, body, row, status in pages if status != 'gotowe']
    post_changes = [{'post': url, 'before': before, 'written': after} for url, before, after, status in posts if status != 'gotowe']
    offer_changes = [{'offer': name, 'before': before, 'written': after} for name, before, after, status in offers if status == 'do zmiany']
    if not changes and not post_changes and not offer_changes:
        return
    # O_EXCL: an earlier copy is never overwritten.
    with open(os.open(saved, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600), 'w', encoding='utf-8') as out:
        json.dump([{'url': page['url'], 'before': row, 'written': {'document_title': page['title'],
                    'document_description': page['description'], 'page_body': body}} for page, body, row in changes] + post_changes + offer_changes, out)
    rows = [{'url': page['url'], 'title': page['title'], 'description': page['description'], 'body': body,
             'keywords': page.get('keywords', ''), 'old': row and row['page_body']} for page, body, row in changes]
    photos = {post['url']: post.get('photo') for post in json.loads((CONTENT / 'posts.json').read_text('utf-8'))}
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
        """ + POST_UPDATE + OFFER_UPDATE + """
        SELECT jsonb_array_length(v->'rows') FROM input;
        """, rows=rows, offers=[{'offer': o['offer'], 'old': o['before'], 'new': o['written']} for o in offer_changes], posts=[{'url': p['post'], 'old': p['before'], 'new': p['written'], 'photo': photos[p['post']]} for p in post_changes])
    print('Zapisano stron: ' + count.splitlines()[-1] + ', wpisów: ' + str(len(post_changes)) + ', usług: ' + str(len(offer_changes)) + '. Cofnięcie: undo ' + str(saved))


def exif(description):
    """What the photo shows, who took it and whose it is. Windows reads only the UTF-16 title, the rest of the world the first tag."""
    texts = [(0x010E, 2, description.encode() + b'\0'), (0x013B, 2, b'NCLEAN\0'), (0x8298, 2, 'NCLEAN, nclean.pl'.encode() + b'\0'),
             (0x9C9B, 1, description.encode('utf-16-le') + b'\0\0')]
    table, data, at = b'', b'', 8 + 2 + 12 * len(texts) + 4
    for tag, kind, text in texts:
        table += struct.pack('<HHII', tag, kind, len(text), at + len(data))
        data += text + b'\0' * (len(text) & 1)
    return b'II*\0' + struct.pack('<IH', 8, len(texts)) + table + struct.pack('<I', 0) + data


def described(photo, description):
    """The same picture with our description in place of everything the phone wrote there. The picture itself is not touched."""
    note = exif(description)
    if photo[:2] == b'\xff\xd8':
        kept, at = b'', 2
        while photo[at] == 0xFF and photo[at + 1] != 0xDA:
            size = 2 + struct.unpack('>H', photo[at + 2:at + 4])[0]
            part = photo[at:at + size]
            if part[1] == 0xE1 and part[4:10] == b'Exif\0\0' and turned(part[10:]):
                raise ValueError('Zdjęcie jest zapisane na boku. Obróć je i zapisz jeszcze raz.')
            # APP1 to EXIF i XMP, APP13 to IPTC, FE to komentarz.
            if part[1] not in (0xE1, 0xED, 0xFE):
                kept += part
            at += size
        return b'\xff\xd8' + b'\xff\xe1' + struct.pack('>H', len(note) + 8) + b'Exif\0\0' + note + kept + photo[at:]
    if photo[:4] == b'RIFF' and photo[8:12] == b'WEBP':
        parts, at = [], 12
        while at + 8 <= len(photo):
            size = struct.unpack('<I', photo[at + 4:at + 8])[0]
            if photo[at:at + 4] not in (b'EXIF', b'XMP '):
                parts.append((photo[at:at + 4], photo[at + 8:at + 8 + size]))
            at += 8 + size + (size & 1)
        kind, first = parts[0]
        if kind == b'VP8X':
            parts[0] = kind, bytes([first[0] & ~0x04 | 0x08]) + first[1:]
        elif kind == b'VP8 ':
            width, height = (value & 0x3FFF for value in struct.unpack('<HH', first[6:10]))
            parts.insert(0, (b'VP8X', b'\x08\0\0\0' + struct.pack('<I', width - 1)[:3] + struct.pack('<I', height - 1)[:3]))
        else:
            raise ValueError('Nieznany rodzaj zdjęcia WebP')
        body = b''.join(name + struct.pack('<I', len(data)) + data + b'\0' * (len(data) & 1) for name, data in [*parts, (b'EXIF', note)])
        return b'RIFF' + struct.pack('<I', len(body) + 4) + b'WEBP' + body
    raise ValueError('To nie jest zdjęcie JPEG ani WebP')


def turned(tiff):
    """Whether the phone was held sideways and the picture relies on that note."""
    order = '<' if tiff[:2] == b'II' else '>'
    start = struct.unpack(order + 'I', tiff[4:8])[0]
    count = struct.unpack(order + 'H', tiff[start:start + 2])[0]
    tags = (struct.unpack(order + 'HHIH', tiff[start + 2 + 12 * n:start + 12 + 12 * n]) for n in range(count))
    return any(tag == 0x0112 and value > 1 for tag, _, _, value in tags)


def photos(uploads):
    """The old files stay: other pages and Google use their addresses. All copies or none, an existing name is never overwritten."""
    folder = Path(uploads)
    wanted = [(folder / old, folder / new, None) for post in json.loads((CONTENT / 'posts.json').read_text('utf-8'))
              for new, old in post.get('photos', {}).items()]
    wanted += [(folder / old, folder / new, f"{alt}. NCLEAN, pranie tapicerki z dojazdem do klienta: {own['photos']['place']}, Wrocław")
               for own in json.loads((CONTENT / 'zamiany.json').read_text('utf-8'))['each'].values() if own.get('photos')
               for new, old, alt, _ in own['photos']['files']]
    missing = [old.name for old, new, _ in wanted if not new.exists() and not old.is_file()]
    sent = [name for page in json.loads((CONTENT / 'pages.json').read_text('utf-8')) for name in page.get('photos', []) if not (folder / name).is_file()]
    if sent:
        raise ValueError('Brak nowych zdjęć w ' + str(folder) + ': ' + ', '.join(sent) + '. Rozpakuj tam paczkę zdjęć od właściciela. Nic nie skopiowano.')
    if missing:
        raise ValueError('Brak zdjęć w ' + str(folder) + ': ' + ', '.join(missing) + '. Nic nie skopiowano.')
    fresh = []
    for old, new, description in wanted:
        if new.exists():
            continue
        try:
            fresh.append((old, new, description and described(old.read_bytes(), description)))
        except (ValueError, IndexError, struct.error) as broken:
            raise ValueError(f'Zdjęcie {old.name}: {broken}. Nic nie skopiowano.') from None
    for old, new, ready in fresh:
        new.write_bytes(ready) if ready else shutil.copyfile(old, new)
        new.chmod(0o644)
    print('Skopiowano zdjęć: ' + str(len(fresh)) + ', było już: ' + str(len(wanted) - len(fresh)))


def equal(a, b):
    """The lists of a service have no order in the database, so only what is in them counts."""
    return a == b if not isinstance(a, list) else sorted(map(json.dumps, a)) == sorted(map(json.dumps, b))


def undone(row, saved, fields):
    """Already as before, for example put back alone earlier."""
    before = saved['before']
    return row is None if before is None else row is not None and all(equal(row[f], before[f]) for f in fields)


def undo(saved, only=None):
    everything = [item for item in json.loads(Path(saved).read_text('utf-8')) if only in (None, item.get('url'), item.get('post'), item.get('offer'))]
    if only and not everything:
        raise ValueError('W tym pliku nie ma strony ' + only + '. Nic nie cofnięto.')
    pages = [p for p in everything if 'url' in p]
    posts = [p for p in everything if 'post' in p]
    offers = [o for o in everything if 'offer' in o]
    current = state([p['url'] for p in pages])
    pages = [p for p in pages if not undone(current.get(p['url']), p, FIELDS)]
    for page in pages:
        row = current.get(page['url'])
        if row is None or any(row[f] != page['written'][f] for f in FIELDS):
            raise ValueError('Strona ' + page['url'] + ' zmieniła się po wgraniu. Nic nie cofnięto.')
    current = post_state([p['post'] for p in posts])
    posts = [p for p in posts if not undone(current.get(p['post']), p, POST_FIELDS)]
    for post in posts:
        row = current.get(post['post'])
        if row is None or any(row[f] != post['written'][f] for f in POST_FIELDS):
            raise ValueError('Wpis ' + post['post'] + ' zmienił się po wgraniu. Nic nie cofnięto.')
    # Kopia sprzed rozszerzenia ma tylko część tekstów usługi. Reszta zostaje taka, jaka jest.
    services = offer_state([o['offer'] for o in offers])
    offers = [o for o in offers if not undone(services.get(o['offer']), o, o['before'])]
    for offer in offers:
        now = services.get(offer['offer'])
        if now is None or not all(equal(now[field], text) for field, text in offer['written'].items()):
            raise ValueError('Usługa ' + offer['offer'] + ' zmieniła się po wgraniu. Nic nie cofnięto.')
    sql("""
        UPDATE nclean_additional_pages p SET document_title=b->>'document_title',document_description=b->>'document_description',page_body=b->>'page_body'
        FROM input, jsonb_array_elements(v->'pages') e, LATERAL (SELECT e->'before' AS b) x
        WHERE jsonb_typeof(b)='object' AND p.document_url=e->>'url';
        DELETE FROM nclean_additional_pages p USING input, jsonb_array_elements(v->'pages') e
        WHERE jsonb_typeof(e->'before')='null' AND p.document_url=e->>'url';
        """ + POST_UPDATE + OFFER_UPDATE, pages=pages, offers=[{'offer': o['offer'], 'old': services[o['offer']], 'new': {**services[o['offer']], **o['before']}} for o in offers], posts=[{'url': p['post'], 'old': p['written'], 'new': p['before']} for p in posts])
    print('Przywrócono stron: ' + str(len(pages)) + ', wpisów: ' + str(len(posts)) + ', usług: ' + str(len(offers)))


if __name__ == '__main__':
    try:
        command, args = (sys.argv[1:2] or [''])[0], sys.argv[2:]
        if command != 'photos' and not os.getenv('PGSERVICE'):
            raise ValueError('Ustaw PGSERVICE dla bazy CMS.')
        if command == 'photos' and len(args) == 1:
            photos(*args)
        elif command == 'plan' and len(args) <= 1:
            plan(*args)
        elif command == 'apply' and len(args) in (1, 2):
            apply(*args)
        elif command == 'undo' and len(args) in (1, 2):
            undo(*args)
        else:
            sys.exit(__doc__)
    except (ValueError, OSError, subprocess.CalledProcessError) as error:
        sys.exit('Przerwano: ' + (str(error) if not isinstance(error, subprocess.CalledProcessError) else 'baza odrzuciła zmianę, nic nie zapisano.'))
