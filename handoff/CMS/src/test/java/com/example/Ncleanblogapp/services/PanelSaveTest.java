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
        offers.saveOffer(offer);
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

    @Test void renamedServiceKeepsItsPageAndNamesDoNotRepeat() {
        var offer = new Offer();
        offer.setOfferHeader("  Pranie Dywanów i Wykładzin ");
        offers.createFullOffcanva(offer, NOTHING, NOTHING, null);
        assertEquals("pranie-dywanów-i-wykładzin", offer.getOffcanvasOption());
        var same = new Offer();
        same.setOfferHeader("PRANIE DYWANÓW I WYKŁADZIN");
        assertThrows(FormRejected.class, () -> offers.createFullOffcanva(same, NOTHING, NOTHING, null));
        offers.rename(offer.getId(), "Pranie dywanów (cała rolka)");
        var renamed = offerTable.findById(offer.getId()).orElseThrow();
        assertEquals("Pranie dywanów (cała rolka)", renamed.getOfferHeader());
        assertEquals("Pranie dywanów (cała rolka)", renamed.getOffcanvasHeader());
        assertEquals("pranie-dywanów-i-wykładzin", renamed.getOffcanvasOption());
        assertThrows(FormRejected.class, () -> offers.rename(offer.getId(), "  "));
    }

    @Test void tilePhotoStaysUntilTheNewOneIsSaved() throws Exception {
        var offer = new Offer();
        offer.setOfferHeader("Pranie kanap");
        offers.createFullOffcanva(offer, jpg("tel.jpg"), jpg("komputer.jpg"), new MultipartFile[]{jpg("g.jpg")});
        long id = offer.getId();
        var before = onDisk();
        assertEquals(3, before.size());
        assertThrows(FormRejected.class, () -> offers.replaceFrontImage(id, NOTHING, false));
        assertThrows(FormRejected.class, () -> offers.replaceFrontImage(id, file("zle.jpg", new byte[]{1}), false));
        assertEquals(before, onDisk());
        assertEquals(offer.getFrontImageMobile(), offerTable.findById(id).orElseThrow().getFrontImageMobile());
        offers.replaceFrontImage(id, jpg("nowe.jpg"), false);
        String now = offerTable.findById(id).orElseThrow().getFrontImageMobile();
        assertTrue(now.startsWith("/uploads/nowe_"));
        assertEquals(3, onDisk().size());
        assertTrue(onDisk().contains(now.substring(9)));
        assertThrows(FormRejected.class, () -> offers.createFullOffcanva(new Offer(), NOTHING, NOTHING, null));
    }
}
