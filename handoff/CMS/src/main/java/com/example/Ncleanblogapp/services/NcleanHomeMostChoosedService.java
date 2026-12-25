package com.example.Ncleanblogapp.services;

import com.example.Ncleanblogapp.errors.NotFoundException;
import com.example.Ncleanblogapp.models.NcleanHomeMostChoosed;
import com.example.Ncleanblogapp.models.Opinion;
import com.example.Ncleanblogapp.repositories.NcleanHomeMostChoosedRepository;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Tekst zapasowy strony głównej, widoczny tylko wtedy, gdy żadna podstrona usługi nie ma cen, oraz dane firmy i opinie. */
@Service
@RequiredArgsConstructor
public class NcleanHomeMostChoosedService {
    private final NcleanHomeMostChoosedRepository sections;

    public Optional<NcleanHomeMostChoosed> seedDataFind(String sectionName) {
        return sections.findOneBySectionName(sectionName);
    }

    public NcleanHomeMostChoosed findOneBySectionName(String sectionName) {
        return seedDataFind(sectionName).orElseThrow(NotFoundException::new);
    }

    @Transactional
    public void createNcleanHomeSection(NcleanHomeMostChoosed section) {
        sections.save(section);
    }

    /** Dane firmy leżą w tej samej tabeli, więc wdrożenie nie zmienia bazy. */
    public CompanyDetails company() {
        return seedDataFind(CompanyDetails.SECTION).map(section -> CompanyDetails.read(section.getSectionBody())).orElse(CompanyDetails.HIDDEN);
    }

    @Transactional
    public void saveCompany(CompanyDetails company) {
        company.check();
        save(CompanyDetails.SECTION, company.saved());
    }

    /** Opinie z panelu. Dopóki właściciel nic nie zmieni, są te z kodu. */
    public List<Opinion> opinions() {
        return seedDataFind(Opinions.SECTION).map(section -> Opinions.read(section.getSectionBody())).orElseGet(Opinions::first);
    }

    /** @param id puste, gdy opinia jest nowa */
    @Transactional
    public void saveOpinion(String id, Opinion opinion) {
        save(Opinions.SECTION, Opinions.saved(Opinions.with(opinions(), id, opinion)));
    }

    @Transactional
    public void deleteOpinion(String id) {
        save(Opinions.SECTION, Opinions.saved(Opinions.without(opinions(), id)));
    }

    private void save(String name, String body) {
        var section = seedDataFind(name).orElseGet(NcleanHomeMostChoosed::new);
        section.setSectionName(name);
        section.setSectionBody(body);
        sections.save(section);
    }

    @Transactional
    public void updateNcleanHomeSection(String sectionName, String body) {
        NcleanHomeMostChoosed section = findOneBySectionName(sectionName);
        section.setSectionBody(body == null ? null : body.replace("\r\n", "\n"));
        sections.save(section);
    }
}
