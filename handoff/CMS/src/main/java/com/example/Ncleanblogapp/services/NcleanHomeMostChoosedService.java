package com.example.Ncleanblogapp.services;

import java.util.Collections;
import java.util.List;
import java.util.Optional;

import javax.management.RuntimeErrorException;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import com.example.Ncleanblogapp.models.NcleanAdditionalPages;
import com.example.Ncleanblogapp.models.NcleanHomeMostChoosed;
import com.example.Ncleanblogapp.repositories.NcleanHomeMostChoosedRepository;

import jakarta.transaction.Transactional;

@Service
public class NcleanHomeMostChoosedService {
    @Autowired
    private NcleanHomeMostChoosedRepository ncleanHomeMostChoosedRepository;

    public Optional<NcleanHomeMostChoosed> seedDataFind(String sectionName){
        return ncleanHomeMostChoosedRepository.findOneBySectionName(sectionName);
    }
    public NcleanHomeMostChoosed findOneBySectionName(String sectionName){
        return ncleanHomeMostChoosedRepository.findOneBySectionName(sectionName).orElseThrow(() -> new RuntimeException("Nie znaleziono sekcji o podanej nazwie!"));
    }

    public NcleanHomeMostChoosed findOneById(Long id){
        return ncleanHomeMostChoosedRepository.findById(id).orElseThrow(() -> new RuntimeException("Nie znaleziono sekcji o podanej nazwie!"));
    }

    public Page<NcleanHomeMostChoosed> getPaginatedList(Pageable page){
        int pageSize = page.getPageSize();
        int currentPage = page.getPageNumber();
        int startItem = currentPage * pageSize;

        List<NcleanHomeMostChoosed> list;

        if(ncleanHomeMostChoosedRepository.findAll().size() < startItem) {
            list = Collections.emptyList();
        } else {
            int toIndex = Math.min(startItem + pageSize, ncleanHomeMostChoosedRepository.findAll().size());
            list = ncleanHomeMostChoosedRepository.findAll().subList(startItem,toIndex);
        }
        Page<NcleanHomeMostChoosed> additionalSections = new PageImpl<NcleanHomeMostChoosed>(list, PageRequest.of(currentPage,pageSize),ncleanHomeMostChoosedRepository.findAll().size());
        return additionalSections;
    }

    @Transactional(rollbackOn = Exception.class)
    public void createNcleanHomeSection(NcleanHomeMostChoosed ncleanHomeMostChoosed){
        ncleanHomeMostChoosedRepository.save(ncleanHomeMostChoosed);
    }

    @Transactional(rollbackOn = Exception.class)
    public void updateNcleanHomeSection(Long id,NcleanHomeMostChoosed ncleanHomeMostChoosed){
        NcleanHomeMostChoosed sectionToUpdate = ncleanHomeMostChoosedRepository.findById(id).orElseThrow(() -> new RuntimeException("Nie znaleziono sekcji!"));
        String body = ncleanHomeMostChoosed.getSectionBody();
        sectionToUpdate.setSectionBody(body == null ? null : body.replace("\r\n", "\n"));
        ncleanHomeMostChoosedRepository.save(sectionToUpdate);
    }
}
