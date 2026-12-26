package com.example.Ncleanblogapp.services;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.Pattern;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import static org.junit.jupiter.api.Assertions.*;

/** Nowy wygląd podstron nie może zgubić niczego, za co stronę pokazuje Google. */
class PageLookTest {
    static java.util.stream.Stream<Path> pages() throws Exception {
        return Files.list(Path.of("content")).filter(file->file.toString().endsWith(".html")).sorted();
    }

    static Element all(PageLook.Look look) {
        return Jsoup.parseBodyFragment(String.join("\n",List.of(Objects.toString(look.hero(),""),Objects.toString(look.lead(),""),
            Objects.toString(look.intro(),""),look.before(),look.after()))).body();
    }

    static List<String> words(Element body) {
        Element copy=body.clone();
        // Plakietki zmieniają się w podpisy albo znikają, a numer kroku rysuje arkusz stylów.
        copy.select(".nclean-badge, .caption, .proof").remove();
        return Pattern.compile("\\p{L}+").matcher(copy.text().toLowerCase(Locale.ROOT)).results().map(found->found.group()).toList();
    }

    @ParameterizedTest @MethodSource("pages") void keepsEveryWordHeadingLinkAndAnchor(Path file) throws Exception {
        String html=Files.readString(file);
        Element before=Jsoup.parseBodyFragment(html).body();
        Element after=!html.contains("nclean-hero-inner") ? Jsoup.parseBodyFragment(PageLook.article(html,"meble")).body() : all(PageLook.of(html,"meble",false,true));
        var left=new HashMap<String,Integer>();
        for(String word:words(after)) left.merge(word,1,Integer::sum);
        var lost=new TreeMap<String,Integer>();
        for(String word:words(before)) if(left.merge(word,-1,Integer::sum)<0) lost.merge(word,1,Integer::sum);
        // Drugi przycisk „Zadzwoń” znika, gdy obok stoi duży numer telefonu.
        lost.remove("zadzwoń");
        assertEquals(Map.of(),lost,file.toString());
        assertEquals(before.select("h1").eachText(),!html.contains("nclean-hero-inner") ? before.select("h1").eachText() : after.select("h1").eachText());
        for(Element heading:before.select("h2, h3")) assertTrue(after.select("h1, h2, h3").eachText().contains(heading.text()),heading.text());
        for(Element link:before.select("a[href]")) {
            String href=link.attr("href").replaceFirst("^(?:\\.\\./)+","/");
            // Cena z pierwszego ekranu prowadzi teraz od razu do wyceny.
            assertTrue(!after.select("a[href=\""+href+"\"]").isEmpty() || href.startsWith("#") && link.text().contains("zł"),href);
        }
        // ncleanMaster to ramka edytora wokół całego wpisu, nic do niej nie prowadzi.
        for(Element target:before.select("[id]:not(#ncleanMaster)")) assertNotNull(after.getElementById(target.id()),target.id());
        for(Element image:before.select("img[alt]")) assertTrue(after.select("img").eachAttr("alt").contains(image.attr("alt")),image.attr("alt"));
    }

    @ParameterizedTest @MethodSource("pages") void nothingKeepsTheOldStyles(Path file) throws Exception {
        String html=Files.readString(file);
        Element after=html.contains("nclean-hero-inner") ? all(PageLook.of(html,"auta",false,false)) : Jsoup.parseBodyFragment(PageLook.article(html,"auta")).body();
        assertEquals(List.of(),after.select("[style]").eachAttr("style"),file.toString());
        assertEquals(List.of(),after.select("[class*=nclean]").eachAttr("class"),file.toString());
        for(Element call:after.select(".band--deep, .callout")) {
            assertEquals(1,call.select("a[href^=tel:]").size(),call.outerHtml());
            // Okolice Wrocławia obejmują wszystkie usługi, więc ich przycisk nie wybiera żadnej.
            assertEquals(1,call.select(file.endsWith(ServicePages.SUBURBS+".html") ? "a.btn[href=/#Kontakt]" : "a.btn[href*=usluga]").size(),call.outerHtml());
        }
    }

    static String page(String rest) {
        return "<div class=\"nclean-page\"><section class=\"nclean-hero-inner\" style=\"background: #111 !important\"><h1>Pranie</h1><p style=\"color: #ffffff !important\">Wstęp.</p></section>"+rest+"</div>";
    }

    @Test void serviceWithoutPricesKeepsItsButtonsOnTheFirstScreen() throws Exception {
        String wash=Files.readString(Path.of("content/mobilne-mycie-samochodu-wroclaw.html")).replace("150–250 zł","po zdjęciu auta");
        var look=PageLook.of(wash,"mycie",false,true);
        assertTrue(look.hero().contains("usluga=mycie") && look.hero().contains("około godziny") && look.hero().contains("Nie jedziesz na myjnię"),look.hero());
        assertNull(look.lead());
        // Na stronie osiedla w tym miejscu jest okno wyceny.
        assertFalse(PageLook.of(wash,"mycie",true,true).hero().contains("usluga=mycie"));
    }

    @Test void carModelInACaptionKeepsItsCapitalLetter() throws Exception {
        String paint=PageLook.of(Files.readString(Path.of("content/polerowanie-lakieru-wroclaw.html")),"lakier",false,true).toString();
        assertTrue(paint.contains(">Czarne Audi A7<") && paint.contains(">Biały lakier, Audi Q5<"),paint);
        assertTrue(paint.contains("8–10 godzin") && paint.contains("2–3 dni") && !paint.contains("zrobione po myciu"),paint);
    }

    @Test void shortSentenceStaysUnderTheButtonsAndTheLongOneGoesLower() throws Exception {
        String cars=Files.readString(Path.of("content/pranie-tapicerki-samochodowej-wroclaw.html"));
        assertTrue(PageLook.of(cars,"auta",false,true).hero().contains("Nie potrzebujemy prądu ani wody."));
        var longer=PageLook.of(cars.replaceFirst("</section>","<p>"+"Dłuższy opis usługi. ".repeat(12)+"</p></section>"),"auta",false,true);
        assertTrue(longer.hero().contains("Nie potrzebujemy prądu ani wody."));
        assertFalse(longer.hero().contains("Dłuższy opis"));
        assertTrue(longer.intro().contains("Dłuższy opis"));
        assertTrue(PageLook.of(Files.readString(Path.of("content/Polerowanie-reflektorow-wroclaw.html")),"reflektory",false,true).hero().contains("12 miesięcy gwarancji."));
    }

    @Test void foldedQuestionsStayHeadings() throws Exception {
        for (String url : List.of("pranie-tapicerki-meblowej-wroclaw","pranie-tapicerki-samochodowej-wroclaw","Polerowanie-reflektorow-wroclaw","pranie-kanapy-i-naroznika-wroclaw","pranie-materacy-wroclaw","pranie-dywanow-i-wykladzin-wroclaw")) {
            var page=all(PageLook.of(Files.readString(Path.of("content/"+url+".html")),"meble",false,true));
            assertFalse(page.select(".qa > details").isEmpty(),url);
            for (Element summary : page.select(".qa > details > summary")) assertEquals(1,summary.select("> h3").size(),url+": "+summary.text());
        }
        assertEquals("Jak zmierzyć narożnik?",all(PageLook.of(Files.readString(Path.of("content/pranie-kanapy-i-naroznika-wroclaw.html")),"meble",false,true)).selectFirst("details#mierzenie > summary").text());
    }

    @Test void districtCardsFoldAndKeepTheirText() {
        String cards="<section><h2>Co pierzemy</h2><div class=\"nclean-grid-3\">"+"<div style=\"background: #ffffff !important; border-left: 5px solid #075f89 !important\"><h3>Kanapa</h3><p>Opis karty</p></div>".repeat(4)+"</div></section>";
        var district=all(PageLook.of(page(cards),"meble",false,true));
        assertEquals(4,district.select(".qa > details > summary > h3").size());
        assertEquals(4,district.select(".qa > details > p").size());
        // Mało kart albo karty z linkiem zostają otwarte, tak samo strona usługi z cennikiem.
        assertTrue(all(PageLook.of(page(cards.replaceFirst("<div style.*?</div>","").replaceFirst("<div style.*?</div>","")),"meble",false,true)).select("details").isEmpty());
        assertTrue(all(PageLook.of(page(cards.replace("Opis karty","<a href=\"/cennik\">Cennik</a>")),"meble",false,true)).select("details").isEmpty());
        assertTrue(all(PageLook.of(page(cards+"<section><h2>Ceny</h2><div class=\"nclean-price-grid\"><div><h3>Kanapa</h3><p>Opis</p><div>Od 120 zł</div></div></div></section>"),"meble",false,true)).select("details").isEmpty());
    }

    @Test void galleryStandsAfterProofOrPrices() {
        String prices="<section><h2>Ceny</h2><div class=\"nclean-price-grid\"><div><h3>Kanapa</h3><p>Opis</p><div>Od 120 zł</div></div></div></section>", proof="<section><h2>Efekt przed i po</h2><p>Opis</p></section>", rest="<section><h2>Reszta</h2><p>Opis</p></section>";
        var both=PageLook.of(page(prices+proof+rest),"meble",false,true);
        assertTrue(both.before().contains("Efekt przed i po") && both.after().contains("Reszta") && !both.before().contains("Reszta"));
        var noProof=PageLook.of(page(prices+rest),"meble",false,true);
        assertTrue(noProof.before().contains("Ceny") && noProof.after().contains("Reszta"));
        // Dodanie z cennika otwiera wycenę z tą pozycją, a bez skryptu prowadzi do formularza.
        assertEquals("/?usluga=meble#Kontakt",all(noProof).selectFirst("a[data-pozycja=Kanapa]").attr("href"));
        // Białe i jasnoniebieskie sekcje idą na zmianę także z galerią pośrodku.
        assertEquals(List.of(false,true),List.of(noProof.before().contains("band--mist"),noProof.mistGallery()));
        assertFalse(noProof.after().contains("band--mist"));
    }

    @Test void listsOfLinksFramesAndNotesGetTheirPlace() {
        var look=PageLook.of(page("<section><h2>Zobacz także</h2><a style=\"padding: 1px\" href=\"/a\">Pierwsza</a><br><a href=\"/b\">Druga</a><br></section>"
            +"<section><h2>Jeden</h2><p>A</p><h2>Dwa</h2><p>B</p></section><section><h2>Sam tekst</h2><p>C</p></section>"
            +"<section><h2>Pytania</h2><div style=\"display: grid !important\"><details><summary>Czy?</summary><p>Tak.</p></details></div></section>"
            +"<section><h2>Oferty</h2><div style=\"display: grid !important\"><div style=\"background: #ffffff !important; border-left: 0.4rem solid #1a7f3c !important\"><h3>Jedna</h3></div>"
            +"<div style=\"background: rgba(255,255,255,0.12) !important; color: #ffffff !important\"><h3>Druga oferta</h3></div></div></section><!-- notatka autora -->"),null,false,false);
        Element body=all(look);
        assertEquals(List.of("Pierwsza","Druga"),body.select(".linkCards > .linkCard > strong").eachText());
        assertEquals(1,body.select(".band--split").size());
        assertTrue(body.selectFirst(".band--split").text().contains("Sam tekst"));
        assertEquals("<div class=\"qa\">",body.selectFirst(".qa").outerHtml().lines().findFirst().orElse("").replaceFirst(">.*",">"));
        assertTrue(body.select(".point").isEmpty());
        assertEquals(List.of("Jedna","Druga oferta"),body.select(".cards > .card").eachText());
        assertFalse(body.html().contains("notatka") || body.html().contains("style="),body.html());
    }

    @Test void photosFromThePanelFitTheScreen() {
        String photo="<img src=\"../images/a%20b.jpg\" alt=\"Kanapa\">", frame="<div style=\"overflow: hidden !important\">"+photo+"</div>";
        var alone=all(PageLook.of(page("<section><h2>Zdjęcie</h2>"+frame+"</section>"),null,false,false)).selectFirst("img");
        assertEquals("/uploads/mini/800/a%20b.jpg",alone.attr("src"));
        assertTrue(alone.attr("srcset").contains("/uploads/mini/560/a%20b.jpg 560w"));
        assertTrue(alone.attr("sizes").endsWith(" 92vw"));
        // Dwa zdjęcia stoją obok siebie także na telefonie, więc wystarczą mniejsze.
        var pair=all(PageLook.of(page("<section><h2>Efekt</h2><div class=\"nclean-grid-2\">"+frame+frame+"</div></section>"),null,false,false));
        assertEquals(2,pair.select(".shots img[sizes$=46vw]").size(),pair.html());
        assertTrue(PageLook.article(photo,null).contains("44rem"));
        // Trzy zdjęcia osiedla: pierwsze na całą szerokość telefonu, dwa pod nim obok siebie. Każde z podpisem.
        String signed="<div style=\"position: relative;\">"+photo+"<div class=\"nclean-badge\">Kanapa po praniu</div></div>";
        var three=all(PageLook.of(page("<section><h2>Zdjęcia</h2><div class=\"nclean-grid-3\">"+signed.repeat(3)+"</div></section>"),null,true,false)).selectFirst(".shots");
        assertEquals(List.of("92vw","46vw","46vw"),three.select("img").stream().map(img->img.attr("sizes").replaceFirst(".*, ","")).toList());
        assertEquals("Kanapa po praniu",three.select("figcaption").last().text());
    }

    @Test void pageWithoutTheKnownLayoutIsShownAsItIs() {
        var look=PageLook.of("<h1>Nowa</h1><p>Treść</p>",null,false,false);
        assertNull(look.hero());
        assertEquals("<h1>Nowa</h1><p>Treść</p>",look.before()+look.after());
        assertEquals("",PageLook.article(null,null));
    }
}
