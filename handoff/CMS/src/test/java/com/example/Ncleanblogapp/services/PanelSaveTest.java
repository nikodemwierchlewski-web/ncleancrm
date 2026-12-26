package com.example.Ncleanblogapp.services;

import static com.example.Ncleanblogapp.services.PanelPhotoTest.file;
import static com.example.Ncleanblogapp.services.PanelPhotoTest.photo;
import static org.junit.jupiter.api.Assertions.*;

import com.example.Ncleanblogapp.errors.UnauthorizedException;
import com.example.Ncleanblogapp.models.*;
import com.example.Ncleanblogapp.repositories.*;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.*;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

/** Zapis z panelu na prawdziwej, jednorazowej bazie: treść i zdjęcia zmieniają się razem albo wcale. */
@SpringBootTest
class PanelSaveTest {
    static final Path FOLDER = folder();

    static Path folder() {
        try {
            return Files.createTempDirectory("panel-zdjecia");
        } catch (IOException failure) {
            throw new IllegalStateException(failure);
        }
    }

    @Test void companyDetailsHaveOneRowAndMistakesChangeNothing() {
        db.update("delete from nclean_home_most_choosed where section_name='daneFirmy'");
        assertEquals(CompanyDetails.HIDDEN, sections.company());
        sections.saveCompany(new CompanyDetails("PRZYKŁAD Jan Testowy", "ul. Próbna 1/2", "50-001 Wrocław", "123-456-32-18", false, false, false));
        var shown = new CompanyDetails("PRZYKŁAD Jan Testowy", "ul. Próbna 1/2", "50-001 Wrocław", "1234563218", true, true, false);
        sections.saveCompany(shown);
        assertThrows(FormRejected.class, () -> sections.saveCompany(new CompanyDetails("", "", "", "1234563219", false, false, false)));
        assertEquals(shown, sections.company());
        assertEquals("ul. Próbna 1/2, 50-001 Wrocław", sections.company().place());
        assertEquals(1, db.queryForObject("select count(*) from nclean_home_most_choosed where section_name='daneFirmy'", Integer.class));
        db.update("delete from nclean_home_most_choosed where section_name='daneFirmy'");
    }

    @Test void opinionsComeFromThePanelAndADamagedRowBringsBackTheFirstOnes() {
        db.update("delete from nclean_home_most_choosed where section_name='opinie'");
        int first = Opinions.first().size();
        assertEquals(first, sections.opinions().size());
        var fresh = new Opinion(" Zofia ", "", "Kanapa  jak nowa,\npolecam bardzo wszystkim znajomym!", "https://g.co/kgs/przyklad", "");
        sections.saveOpinion("", fresh);
        var top = sections.opinions().get(0);
        assertEquals("Zofia|Kanapa jak nowa, polecam bardzo wszystkim znajomym!|google", top.getAuthor() + "|" + top.getDescription() + "|" + top.getSource());
        assertThrows(FormRejected.class, () -> sections.saveOpinion("", fresh));
        for (String link : java.util.List.of("", "javascript:alert(1)", "http://g.co/kgs/x", "https://google.com.example.org/x", "https://google.com@example.org/x", "https://notgoogle.com/x"))
            assertThrows(FormRejected.class, () -> sections.saveOpinion("", new Opinion("Ala", "", "Tekst " + link, link, "")), link);
        sections.saveOpinion(top.getId(), new Opinion("Zofia", "2 maja", "Polecam", "https://www.facebook.com/x/posts/1", ""));
        assertEquals("fb", sections.opinions().get(0).getSource());
        assertEquals(first + 1, sections.opinions().size());
        assertThrows(FormRejected.class, () -> sections.deleteOpinion(top.getId()));
        sections.deleteOpinion(sections.opinions().get(0).getId());
        assertEquals(first, sections.opinions().size());
        assertEquals(1, db.queryForObject("select count(*) from nclean_home_most_choosed where section_name='opinie'", Integer.class));
        for (String damaged : java.util.List.of("{", "[null]", "null", "[{\"author\":\"Ala\"}]")) {
            db.update("update nclean_home_most_choosed set section_body=? where section_name='opinie'", damaged);
            assertEquals(first, sections.opinions().size(), damaged);
        }
        db.update("delete from nclean_home_most_choosed where section_name='opinie'");
    }

    @TestConfiguration
    static class Photos {
        @Bean @Primary FileService testFiles() {
            return new FileService(FOLDER);
        }
    }

    @Autowired PostService posts;
    @Autowired OfferService offers;
    @Autowired NcleanAdditionalPagesService pages;
    @Autowired PostRepository postTable;
    @Autowired OfferRepository offerTable;
    @Autowired NcleanAdditionalPagesRepository pageTable;
    @Autowired AccountRepository accounts;
    @Autowired org.springframework.jdbc.core.JdbcTemplate db;
    @Autowired NarcoHelperDataService mailing;
    @Autowired NarcoEmailRemoveRequestService removal;
    @Autowired NarcoDataRequestsHistoryService archive;
    @Autowired NarcoEmailClientsRepository mailingList;
    @org.springframework.test.context.bean.override.mockito.MockitoBean NcleanEmailService mail;
    @org.springframework.test.context.bean.override.mockito.MockitoBean PoloNarcoMailService newsletterMail;
    @Autowired NcleanHomeMostChoosedService sections;
    Account author;

    @Value("${spring.jpa.hibernate.ddl-auto}") String schema;

    @BeforeEach void clean() throws IOException {
        // Test kasuje wpisy, więc wolno go puścić tylko na bazie zakładanej od nowa.
        assertEquals("create", schema);
        postTable.deleteAll();
        offerTable.deleteAll();
        pageTable.deleteAll();
        try (var list = Files.list(FOLDER)) {
            for (Path old : list.toList()) Files.delete(old);
        }
        author = accounts.findOneByEmail("autor@example.invalid").orElseGet(() -> {
            var account = new Account();
            account.setEmail("autor@example.invalid");
            account.setPassword("haslo-testowe");
            account.setFirstName("Autor");
            return accounts.save(account);
        });
    }

    static Set<String> onDisk() throws IOException {
        try (var list = Files.list(FOLDER)) {
            return list.map(path -> path.getFileName().toString()).collect(Collectors.toSet());
        }
    }

    static Post form(String title) {
        var post = new Post();
        post.setTitle(title);
        post.setBody("<p>Treść wpisu</p>");
        post.setHtmlTitle(title);
        post.setHtmlDescription("Opis w Google");
        post.setImageAlt("Kanapa po praniu");
        post.setPostTag("pranie kanapy");
        return post;
    }

    static MultipartFile jpg(String name) throws Exception {
        return file(name, photo(30, 20, "jpg"));
    }

    static final MultipartFile NOTHING = new MockMultipartFile("file", "", null, new byte[0]);

    @Test void mailingCodeWorksOnceAndTheNightJobCleansUp() {
        for (String table : List.of("narco_delete_requests", "narco_data_request_modify", "email_narco_clients")) db.update("DELETE FROM " + table);
        for (String email : List.of("a@example.invalid", "b@example.invalid")) {
            var client = new NarcoEmailClients();
            client.setEmail(email);
            client.setName("Ala");
            client.setTelephone("600000001");
            mailingList.save(client);
        }
        removal.processDeleteRequest("a@example.invalid");
        String code = db.queryForObject("SELECT auth_code FROM narco_delete_requests", String.class);
        assertTrue(code.matches("[1-9][0-9]{5}"), code);
        assertThrows(RuntimeException.class, () -> mailing.confirmDeleteRequest(code.equals("100000") ? "100001" : "100000"));
        mailing.confirmDeleteRequest(code);
        assertTrue(mailingList.findOneByEmail("a@example.invalid").isEmpty());
        assertThrows(com.example.Ncleanblogapp.exceptions.InvalidAuthCodeException.class, () -> mailing.confirmDeleteRequest(code));

        mailing.createModifyRequestForUser("b@example.invalid");
        var change = new PoloNarcoDataChangeAuth();
        change.setAuthCode(db.queryForObject("SELECT auth_code FROM narco_data_request_modify", String.class));
        change.setEmail("");
        change.setTelephone("");
        change.setName("Ola");
        mailing.authorizeAndModifyUserData(change);
        assertEquals("Ola", mailingList.findOneByEmail("b@example.invalid").orElseThrow().getName());
        assertThrows(com.example.Ncleanblogapp.exceptions.InvalidAuthCodeException.class, () -> mailing.authorizeAndModifyUserData(change));

        org.springframework.test.util.AopTestUtils.<NarcoDataRequestsHistoryService>getUltimateTargetObject(archive).refreshAndArchiveRequestsTables();
        assertEquals(0, db.queryForObject("SELECT (SELECT count(*) FROM narco_delete_requests)+(SELECT count(*) FROM narco_data_request_modify)", Integer.class));
        assertEquals("Ola", mailingList.findOneByEmail("b@example.invalid").orElseThrow().getName());
    }

    @Autowired NewsletterBodyService welcome;

    @Test void newsletterListAndItsOnlyWelcomeMessage() {
        for (String table : List.of("narco_delete_requests", "narco_data_request_modify", "email_narco_clients", "newsletter")) db.update("DELETE FROM " + table);
        assertTrue(welcome.current().isEmpty());
        long id = welcome.save("Pierwszy", "<p>A</p>").getId();
        assertEquals(id, welcome.save("Drugi", "<p>B</p>").getId());
        assertEquals("Drugi", welcome.current().orElseThrow().getTitle());
        for (String name : List.of("Ala", "Ola")) {
            var client = new NarcoEmailClients();
            client.setEmail(name + "@example.invalid");
            client.setName(name);
            client.setTelephone("600000001");
            client.setApproved(name.equals("Ola"));
            client.setApprovalDate(java.time.LocalDateTime.of(2026, 5, 4, 3, 2));
            mailingList.save(client);
        }
        var people = mailingList.subscribers();
        assertEquals(List.of("Ola", "Ala"), people.stream().map(Subscriber::name).toList());
        assertEquals(new Subscriber(people.get(0).id(), "Ola", "Ola@example.invalid", "600000001", true, java.time.LocalDateTime.of(2026, 5, 4, 3, 2)), people.get(0));
        assertFalse(people.get(1).approved());
    }

    @Test void newPostGetsItsOwnAddressAndPhotos() throws Exception {
        var gallery = new MultipartFile[]{jpg("a.jpg"), NOTHING, jpg("b.jpg")};
        var first = posts.create(form("Pranie łóżka: co i jak?"), jpg("lozko.jpg"), gallery, author);
        var second = posts.create(form("Pranie łóżka: co i jak?"), jpg("lozko.jpg"), new MultipartFile[]{NOTHING}, author);
        assertEquals("pranie-lozka-co-i-jak", first.getHtmlUrl());
        assertEquals("pranie-lozka-co-i-jak-2", second.getHtmlUrl());
        assertEquals("Opis w Google", postTable.findById(first.getId()).orElseThrow().getHtmlDescription());
        assertEquals(2, first.getImages().size());
        assertEquals(4, onDisk().size());
        assertNotEquals(first.getImageFilePath(), second.getImageFilePath());
        assertThrows(FormRejected.class, () -> posts.create(form("Bez zdjęcia"), NOTHING, null, author));
    }

    @Test void badPhotoSavesNothingAndLeavesNoFiles() throws Exception {
        var broken = new MultipartFile[]{jpg("dobre.jpg"), file("zle.jpg", new byte[]{1, 2, 3})};
        assertThrows(FormRejected.class, () -> posts.create(form("Wpis"), jpg("okladka.jpg"), broken, author));
        assertEquals(0, postTable.count());
        assertEquals(Set.of(), onDisk());
        var saved = posts.create(form("Wpis"), jpg("okladka.jpg"), null, author);
        var before = onDisk();
        assertThrows(FormRejected.class, () -> posts.update(saved.getId(), form("Inny"), jpg("nowa.jpg"), broken, List.of(), author::getEmail));
        assertEquals("Wpis", postTable.findById(saved.getId()).orElseThrow().getTitle());
        assertEquals(before, onDisk());
    }

    @Test void editKeepsAddressSavesEveryFieldAndOnlyChosenPhotosChange() throws Exception {
        var saved = posts.create(form("Pierwszy tytuł"), jpg("stara.jpg"), new MultipartFile[]{jpg("a.jpg"), jpg("b.jpg")}, author);
        String cover = saved.getImageFilePath(), a = saved.getImages().get(0), b = saved.getImages().get(1);
        var form = form("Drugi tytuł");
        form.setHtmlDescription("Nowy opis");
        form.setImageAlt(null);
        posts.update(saved.getId(), form, NOTHING, new MultipartFile[]{jpg("c.jpg")}, List.of(a, "../obcy.jpg"), author::getEmail);
        var changed = postTable.findById(saved.getId()).orElseThrow();
        assertEquals("pierwszy-tytul", changed.getHtmlUrl());
        assertEquals(List.of("Drugi tytuł", "Drugi tytuł", "Nowy opis"), List.of(changed.getTitle(), changed.getHtmlTitle(), changed.getHtmlDescription()));
        assertNull(changed.getImageAlt());
        assertEquals(cover, changed.getImageFilePath());
        assertEquals(b, changed.getImages().get(0));
        assertTrue(changed.getImages().get(1).startsWith("c_"));
        assertEquals(Set.of(cover, b, changed.getImages().get(1)), onDisk());
        posts.update(saved.getId(), form, jpg("nowa.jpg"), null, null, author::getEmail);
        assertFalse(onDisk().contains(cover));
    }

    @Test void onlyTheAuthorChangesOrDeletesAPost() throws Exception {
        var saved = posts.create(form("Wpis"), jpg("a.jpg"), null, author);
        assertThrows(UnauthorizedException.class, () -> posts.update(saved.getId(), form("Cudzy"), null, null, null, () -> "inny@example.invalid"));
        assertThrows(UnauthorizedException.class, () -> posts.delete(saved.getId(), () -> "inny@example.invalid"));
        assertEquals("Wpis", postTable.findById(saved.getId()).orElseThrow().getTitle());
        assertEquals(1, onDisk().size());
    }

    NcleanAdditionalPages page(String url, String body) {
        var page = new NcleanAdditionalPages();
        page.setDocumentTitle("Tytuł");
        page.setDocumentDescription("Opis");
        page.setDocumentKeywords("słowa");
        page.setDocumentUrl(url);
        page.setPageBody(body);
        return page;
    }

    @Test void photoUsedElsewhereSurvivesDeletion() throws Exception {
        var saved = posts.create(form("Wpis"), jpg("wspolna.jpg"), new MultipartFile[]{jpg("tylko-tu.jpg"), jpg("w-usludze.jpg")}, author);
        String shared = saved.getImageFilePath(), inOffer = saved.getImages().get(1);
        pages.createNewNcleanAdditionalPage(page("strona", "<img src=\"/uploads/" + shared + "\">"));
        var offer = new Offer();
        offer.setOfferHeader("Pranie kanap");
        offer.setImgRel(new ArrayList<>(List.of("/uploads/" + inOffer)));
        offerTable.save(offer);
        posts.delete(saved.getId(), author::getEmail);
        assertEquals(Set.of(shared, inOffer), onDisk());
        offers.deleteOffer(offer.getId());
        assertEquals(Set.of(shared), onDisk());
    }

    @Test void pageBodyIsSavedAndNeverEmptied() {
        pages.createNewNcleanAdditionalPage(page("Pranie Tapicerki Żerniki", "<p>Stara</p>"));
        var saved = pages.getAdditionalPageByDocumentUrl("pranie-tapicerki-zerniki");
        var form = page("pranie-tapicerki-zerniki", "<p>Nowa treść</p>");
        form.setShowLinkInFooter(true);
        pages.newUpdateNcleanAdditionalPage(saved.getId(), form);
        saved = pages.getAdditionalPageById(saved.getId());
        assertEquals("<p>Nowa treść</p>", saved.getPageBody());
        assertTrue(saved.isShowLinkInFooter());
        long id = saved.getId();
        for (String empty : new String[]{null, "", "  "})
            assertThrows(FormRejected.class, () -> pages.newUpdateNcleanAdditionalPage(id, page("pranie-tapicerki-zerniki", empty)));
        assertEquals("<p>Nowa treść</p>", pages.getAdditionalPageById(id).getPageBody());
        assertThrows(FormRejected.class, () -> pages.createNewNcleanAdditionalPage(page("pranie-tapicerki-żerniki", "<p>Druga</p>")));
        assertThrows(FormRejected.class, () -> pages.createNewNcleanAdditionalPage(page("???", "<p>Druga</p>")));
        // Dawny adres z wielką literą zostaje co do znaku.
        var old = page("Polerowanie-Lamp", "<p>x</p>");
        long oldId = pageTable.save(old).getId();
        pages.newUpdateNcleanAdditionalPage(oldId, page("Polerowanie-Lamp", "<p>y</p>"));
        assertEquals("Polerowanie-Lamp", pages.getAdditionalPageById(oldId).getDocumentUrl());
    }

    @Test void footerListsServicesFirstAndKeepsItsOrderAfterSaving() {
        var urls = List.of("pranie-tapicerki-gaj", ServicePages.FURNITURE.slug(), "pranie-tapicerki-borek", ServicePages.CARS.slug());
        for (String url : urls) {
            var page = page(url, "<p>Treść</p>");
            page.setShowLinkInFooter(true);
            pageTable.save(page);
        }
        var expected = List.of(ServicePages.FURNITURE.slug(), ServicePages.CARS.slug(), "pranie-tapicerki-gaj", "pranie-tapicerki-borek");
        for (int round = 0; round < 2; round++) {
            assertEquals(expected, pages.getPagesForFooter().stream().map(link -> link.getDocumentUrl()).filter(urls::contains).toList());
            // PostgreSQL oddaje zmieniony wiersz na końcu, więc bez sortowania drugi raz wyszłaby inna kolejność.
            for (String url : List.of(ServicePages.FURNITURE.slug(), "pranie-tapicerki-gaj")) {
                var form = page(url, "<p>Zmiana</p>");
                form.setShowLinkInFooter(true);
                pages.newUpdateNcleanAdditionalPage(pages.getAdditionalPageByDocumentUrl(url).getId(), form);
            }
        }
    }

    @Test void otherPostsStartWithTheSameServiceAndThenTheNewest() {
        var saved = new java.util.HashMap<String, Post>();
        for (String url : List.of("plamy-na-kanapie", "zmatowiale-reflektory", "naroznik-i-kanapa", "jak-prac-kanape", "zapach-w-samochodzie")) {
            var post = new Post();
            post.setTitle("Wpis");
            post.setBody("<p>Treść wpisu</p>");
            post.setHtmlUrl(url);
            post.setAccount(author);
            saved.put(url, posts.save(post));
        }
        assertEquals(List.of("jak-prac-kanape", "naroznik-i-kanapa", "zapach-w-samochodzie"),
            posts.more(saved.get("plamy-na-kanapie")).stream().map(PostRepository.Listed::htmlUrl).toList());
        assertEquals(List.of("zapach-w-samochodzie", "jak-prac-kanape", "naroznik-i-kanapa"),
            posts.more(saved.get("zmatowiale-reflektory")).stream().map(PostRepository.Listed::htmlUrl).toList());
        assertEquals(5, posts.getPagesForSitemap().stream().filter(item -> item.getLastModified() != null).count());
    }

    static Offer service(String name) {
        var offer = new Offer();
        offer.setOfferHeader(name);
        return offer;
    }

    @Test void renamedServiceKeepsItsPageAndNamesDoNotRepeat() throws Exception {
        long id = offers.create(service("  Pranie Dywanów i Wykładzin "), jpg("a.jpg"), null).getId();
        assertThrows(FormRejected.class, () -> offers.create(service("PRANIE DYWANÓW I WYKŁADZIN"), jpg("b.jpg"), null));
        assertThrows(FormRejected.class, () -> offers.create(service("Bez zdjęcia"), NOTHING, null));
        assertThrows(FormRejected.class, () -> offers.create(service(" "), jpg("b.jpg"), null));
        assertEquals(1, onDisk().size());
        offers.update(id, service("Pranie dywanów (cała rolka)"), false, false, NOTHING, null, null);
        var renamed = offerTable.findById(id).orElseThrow();
        assertEquals("Pranie dywanów (cała rolka)", renamed.getOfferHeader());
        assertEquals("Pranie dywanów (cała rolka)", renamed.getOffcanvasHeader());
        assertEquals("pranie-dywanów-i-wykładzin", renamed.getOffcanvasOption());
        assertThrows(FormRejected.class, () -> offers.update(id, service("  "), false, false, NOTHING, null, null));
    }

    @Test void oneSaveChangesTextAndPhotosTogether() throws Exception {
        long id = offers.create(service("Pranie kanap"), jpg("kafelek.jpg"), new MultipartFile[]{jpg("a.jpg"), jpg("b.jpg")}).getId();
        var before = onDisk();
        assertEquals(3, before.size());
        String a = photosOf(id).get(0), b = photosOf(id).get(1), tile = offerTable.findById(id).orElseThrow().getFrontImageMobile();
        var broken = new MultipartFile[]{jpg("c.jpg"), file("zle.jpg", new byte[]{1})};
        assertThrows(FormRejected.class, () -> offers.update(id, service("Inna nazwa"), true, true, jpg("nowy.jpg"), broken, List.of(a)));
        assertEquals("Pranie kanap", offerTable.findById(id).orElseThrow().getOfferHeader());
        assertEquals(List.of(a, b), photosOf(id));
        assertEquals(before, onDisk());
        offers.update(id, service("Inna nazwa"), true, true, jpg("nowy.jpg"), new MultipartFile[]{jpg("c.jpg")}, List.of(a, "/uploads/obcy.jpg"));
        var saved = offerTable.findById(id).orElseThrow();
        assertTrue(saved.getFrontImageMobile().startsWith("/uploads/nowy_"));
        assertEquals(saved.getFrontImageMobile(), saved.getFrontImageDesktop());
        assertEquals(b, photosOf(id).get(0));
        assertTrue(photosOf(id).get(1).startsWith("/uploads/c_"));
        assertEquals(3, onDisk().size());
        assertFalse(onDisk().contains(a.substring(9)) || onDisk().contains(tile.substring(9)));
    }

    List<String> photosOf(long id) {
        return db.queryForList("SELECT img_rel FROM offer_img_rel WHERE offer_id=? ORDER BY ctid", String.class, id);
    }

    @Test void textAndPricesAreSavedOnlyWhenTheyWereInTheForm() throws Exception {
        var form = service("Ozonowanie");
        form.setOfferDescription(" Pierwszy\r\nDrugi ");
        form.setOffcanvasHowWeClean(new ArrayList<>(List.of("Krok, z przecinkiem", " ")));
        form.setOfferqa(new ArrayList<>(List.of(new OfferQa("Ile trwa?", "Godzinę"), new OfferQa("", null))));
        form.setPrice(new ArrayList<>(List.of(new PriceItem("Auto", "80 zł"))));
        form.setOffcanvasYoutubeUrl("https://youtu.be/ou6h3P7MLp4?si=abc");
        long id = offers.create(form, jpg("a.jpg"), null).getId();
        String state = """
            SELECT coalesce(offer_description, '') || '|' || (SELECT count(*) FROM offer_offcanvas_how_we_clean) || '|' || (SELECT count(*) FROM offer_qa)
                || '|' || (SELECT count(*) FROM offer_prices) || '|' || offcanvas_youtube_url FROM offer""";
        assertEquals("Pierwszy\nDrugi|1|1|1|ou6h3P7MLp4", db.queryForObject(state, String.class));
        offers.update(id, filmOnly(), false, false, null, null, null);
        assertEquals("Pierwszy\nDrugi|1|1|1|ou6h3P7MLp4", db.queryForObject(state, String.class));
        offers.update(id, filmOnly(), true, false, null, null, null); // usługa z własną podstroną: tekst tak, cennik nie
        assertEquals("|0|0|1|ou6h3P7MLp4", db.queryForObject(state, String.class));
        offers.update(id, filmOnly(), true, true, null, null, null);
        assertEquals("|0|0|0|ou6h3P7MLp4", db.queryForObject(state, String.class));
        form.setPrice(new ArrayList<>(List.of(new PriceItem("Auto", " "))));
        assertThrows(FormRejected.class, () -> offers.update(id, form, true, true, null, null, null));
    }

    /** Strona pokazuje listy tak, jak leżą w tabeli, a baza wstawia nowe wiersze w wolne miejsca, czasem przed pozostałe. */
    @Test void stepsQuestionsAndPricesStayInTheirOrder() throws Exception {
        var tables = java.util.Map.of("offer_offcanvas_how_we_clean", "offcanvas_how_we_clean", "offer_offcanvas_good_to_know", "offcanvas_good_to_know",
            "offer_qa", "question", "offer_prices", "item_name");
        var random = new java.util.Random(7);
        var ids = new ArrayList<Long>();
        for (int number = 0; number < 8; number++) ids.add(offers.create(longLists("Usługa " + number, 5 + number), jpg("a.jpg"), null).getId());
        for (int round = 0; round < 120; round++) {
            // To samo dzieje się na serwerze: baza oddaje miejsce po skasowanych wierszach, a połączenia się odnawiają.
            if (random.nextInt(4) == 0) for (String table : tables.keySet()) db.execute("VACUUM " + table);
            if (random.nextInt(2) == 0) db.getDataSource().unwrap(com.zaxxer.hikari.HikariDataSource.class).getHikariPoolMXBean().softEvictConnections();
            int number = random.nextInt(ids.size());
            var form = longLists("Usługa " + number, 4 + random.nextInt(9));
            offers.update(ids.get(number), form, true, true, null, null, null);
            var expected = java.util.Map.of("offer_offcanvas_how_we_clean", form.getOffcanvasHowWeClean(), "offer_offcanvas_good_to_know", form.getOffcanvasGoodToKnow(),
                "offer_qa", form.getOfferqa().stream().map(OfferQa::getQuestion).toList(), "offer_prices", form.getPrice().stream().map(PriceItem::getItemName).toList());
            for (String table : tables.keySet()) {
                assertEquals(expected.get(table), db.queryForList("SELECT " + tables.get(table) + " FROM " + table + " WHERE offer_id=?", String.class, ids.get(number)), table + ", zapis " + round);
            }
        }
    }

    static Offer longLists(String name, int rows) {
        var form = service(name);
        for (int row = 1; row <= rows; row++) {
            form.getOffcanvasHowWeClean().add(row + ". " + "krok ".repeat(45));
            form.getOffcanvasGoodToKnow().add(row + ". " + "warto ".repeat(40));
            form.getOfferqa().add(new OfferQa(row + ". Pytanie?", "Odpowiedź ".repeat(25)));
            form.getPrice().add(new PriceItem(row + ". " + "pozycja ".repeat(20), "od " + row * 10 + " zł"));
        }
        return form;
    }

    static Offer filmOnly() {
        var form = service("Ozonowanie");
        form.setOffcanvasYoutubeUrl("ou6h3P7MLp4");
        return form;
    }

    @Test void filmTakesEveryYoutubeLinkAndRejectsOthers() {
        for (String link : List.of("ou6h3P7MLp4", "https://www.youtube.com/watch?v=ou6h3P7MLp4&t=3s", "https://m.youtube.com/watch?app=desktop&v=ou6h3P7MLp4",
                "https://youtu.be/ou6h3P7MLp4", "https://youtube.com/shorts/ou6h3P7MLp4?feature=share", "https://www.youtube-nocookie.com/embed/ou6h3P7MLp4")) {
            var form = service("Film");
            form.setOffcanvasYoutubeUrl(link);
            assertEquals("ou6h3P7MLp4", offers.preview(null, form).getOffcanvasYoutubeUrl(), link);
        }
        for (String link : List.of("https://nclean.pl/", "https://www.youtube.com/@nclean", "film")) {
            var form = service("Film");
            form.setOffcanvasYoutubeUrl(link);
            assertThrows(FormRejected.class, () -> offers.preview(null, form), link);
        }
    }

    @Test void listsHaveOneFixedOrder() throws Exception {
        for (String title : List.of("Pierwszy", "Drugi", "Trzeci")) posts.create(form(title), jpg("a.jpg"), null, author);
        posts.update(posts.byAuthor(author.getId(), org.springframework.data.domain.PageRequest.of(0, 50)).getContent().get(2).getId(),
            form("Pierwszy po zmianie"), null, null, null, author::getEmail);
        assertEquals(List.of("Trzeci", "Drugi", "Pierwszy po zmianie"),
            posts.byAuthor(author.getId(), org.springframework.data.domain.PageRequest.of(0, 50)).map(Post::getTitle).getContent());
        for (String url : List.of("c", "a", "b")) {
            var page = page(url, "<p>x</p>");
            page.setDocumentTitle("Pranie " + url);
            pages.createNewNcleanAdditionalPage(page);
        }
        assertEquals(List.of("a", "b", "c"), pages.all().stream().map(NcleanAdditionalPages::getDocumentUrl).toList());
    }
}
