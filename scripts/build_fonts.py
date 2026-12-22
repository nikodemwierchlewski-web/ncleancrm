"""Build the two CRM web fonts from their OFL sources: pip install fonttools brotli.

Pixelify Sans draws C, E, Z, e and j so that they read as O, a rounded E, 2, a reversed 3 and J.
NCLEAN Pixel keeps the typeface and redraws only those letters; accented versions follow by reference.
"""
from pathlib import Path
from fontTools.pens.ttGlyphPen import TTGlyphPen
from fontTools.subset import Options, Subsetter
from fontTools.ttLib import TTFont
from fontTools.varLib import instancer

FONTS = Path(__file__).parents[1] / 'src/main/resources/static/font'
SOURCES = Path(__file__).parent / 'fonts'
KEEP = [*range(0x20, 0x7f), *range(0xa0, 0x180), *range(0x2010, 0x2027), 0x202f, 0x2039, 0x203a, 0x20ac,
        0x2116, 0x2122, *range(0x2190, 0x2194), 0x2212, 0x2248, 0x2264, 0x2265]


def box(left, bottom, right, top, hole=False):
    points = [(left, bottom), (left, top), (right, top), (right, bottom)]
    return points[::-1] if hole else points


LETTERS = {
    'C': [[(150, -11), (150, 75), (61, 75), (61, 548), (150, 548), (150, 636), (446, 636), (446, 548), (536, 548),
           (536, 424), (417, 424), (417, 511), (179, 511), (179, 113), (417, 113), (417, 200), (536, 200), (536, 75),
           (446, 75), (446, -11)]],
    'E': [[(61, -11), (61, 636), (536, 636), (536, 511), (179, 511), (179, 374), (447, 374), (447, 251), (179, 251),
           (179, 113), (536, 113), (536, -11)]],
    'Z': [[(61, -11), (61, 213), (160, 213), (160, 312), (280, 312), (280, 411), (400, 411), (400, 511), (61, 511),
           (61, 636), (536, 636), (536, 411), (430, 411), (430, 312), (310, 312), (310, 213), (190, 213), (190, 113),
           (536, 113), (536, -11)]],
    'e': [[(150, -11), (150, 75), (61, 75), (61, 374), (150, 374), (150, 461), (446, 461), (446, 374), (536, 374),
           (536, 175), (179, 175), (179, 95), (500, 95), (500, -11)], box(179, 258, 417, 345, True)],
    'j': [[(150, -12), (150, 75), (61, 75), (61, 200), (179, 200), (179, 113), (328, 113), (328, 461), (447, 461),
           (447, 75), (358, 75), (358, -12)], box(328, 511, 447, 636)],
}


def save(font, target):
    options = Options(flavor='woff2', layout_features=['*'], notdef_outline=True)
    options.name_IDs = ['*']
    subset = Subsetter(options)
    subset.populate(unicodes=KEEP)
    subset.subset(font)
    font.flavor = 'woff2'
    font.save(FONTS / target)
    print(target, (FONTS / target).stat().st_size)


pixel = instancer.instantiateVariableFont(TTFont(SOURCES / 'PixelifySans.ttf'), {'wght': 600})
for letter, contours in LETTERS.items():
    pen = TTGlyphPen(None)
    for contour in contours:
        pen.moveTo(contour[0])
        for point in contour[1:]:
            pen.lineTo(point)
        pen.closePath()
    pixel['glyf'][pixel.getBestCmap()[ord(letter)]] = pen.glyph()
for record in pixel['name'].names:
    if record.nameID in (1, 3, 4, 16):
        record.string = 'NCLEAN Pixel'
    if record.nameID == 6:
        record.string = 'NCLEANPixel-SemiBold'
save(pixel, 'NCLEANPixel.woff2')
save(TTFont(SOURCES / 'Montserrat-VariableFont_wght.ttf'), 'Montserrat.woff2')
