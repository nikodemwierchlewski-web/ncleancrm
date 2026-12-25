package com.example.Ncleanblogapp.services;

import com.example.Ncleanblogapp.errors.NotFoundException;
import com.example.Ncleanblogapp.models.NcleanHomeMostChoosed;
import com.example.Ncleanblogapp.repositories.NcleanHomeMostChoosedRepository;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Tekst zapasowy strony głównej, widoczny tylko wtedy, gdy żadna podstrona usługi nie ma cen, oraz dane firmy. */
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
        var section = seedDataFind(CompanyDetails.SECTION).orElseGet(NcleanHomeMostChoosed::new);
        section.setSectionName(CompanyDetails.SECTION);
        section.setSectionBody(company.saved());
        sections.save(section);
    }

    @Transactional
    public void updateNcleanHomeSection(String sectionName, String body) {
        NcleanHomeMostChoosed section = findOneBySectionName(sectionName);
        section.setSectionBody(body == null ? null : body.replace("\r\n", "\n"));
        sections.save(section);
    }
}
