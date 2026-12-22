package com.example.Ncleanblogapp.services;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.example.Ncleanblogapp.dto.NcleanAdditionalPagesDto;
import com.example.Ncleanblogapp.models.NcleanAdditionalPages;
import com.example.Ncleanblogapp.repositories.NcleanAdditionalPagesRepository;

import jakarta.transaction.Transactional;

@Service
public class NcleanAdditionalPagesService {
    
    @Autowired
    private  NcleanAdditionalPagesRepository ncleanAdditionalPagesRepository;
    @Autowired
    private FileService fileService;

    public Page<NcleanAdditionalPages> getPaginatedList(Pageable page){
        int pageSize = page.getPageSize();
        int currentPage = page.getPageNumber();
        int startItem = currentPage * pageSize;

        List<NcleanAdditionalPages> list;

        if(ncleanAdditionalPagesRepository.findAll().size() < startItem) {
            list = Collections.emptyList();
        } else {
            int toIndex = Math.min(startItem + pageSize, ncleanAdditionalPagesRepository.findAll().size());
            list = ncleanAdditionalPagesRepository.findAll().subList(startItem,toIndex);
        }
        Page<NcleanAdditionalPages> additionalPage = new PageImpl<NcleanAdditionalPages>(list, PageRequest.of(currentPage,pageSize),ncleanAdditionalPagesRepository.findAll().size());
        return additionalPage;
    }

    // Tworzenie podstrony
    @Transactional(rollbackOn = Exception.class)
    public void createNcleanAdditionalPage(NcleanAdditionalPages ncleanAdditionalPages,MultipartFile pageImageMobile,MultipartFile pageImageDesktop){
        List<String> uploadedFiles = new ArrayList<>();
        if(ncleanAdditionalPagesRepository.existsByDocumentUrl(ncleanAdditionalPages.getDocumentUrl())){
            throw new RuntimeException("URL już istnieje!");
        }
        try{
            if(!pageImageMobile.isEmpty()) {
                String path = fileService.saveSingle(pageImageMobile);
                ncleanAdditionalPages.setPageMobileImage(path);
                uploadedFiles.add(path);
            }
            if(!pageImageDesktop.isEmpty()) {
                String path = fileService.saveSingle(pageImageDesktop);
                ncleanAdditionalPages.setPageDesktopImage(path);
                uploadedFiles.add(path);
            }

            String buttonAction = "tel:"+ncleanAdditionalPages.getPageButtonNumber();
            ncleanAdditionalPages.setPageButtonNumber(buttonAction);
            ncleanAdditionalPagesRepository.save(ncleanAdditionalPages);
        } catch (Exception e) {
            for(String path : uploadedFiles){
                try{
                    fileService.deleteFiles(path.replace("/uploads/", ""));
                } catch (IOException ignored){}
            }
            throw new RuntimeException("Błąd podczas tworzenia podstrony!",e);
        }
    }

    // Nowe Tworzenie podstrony
    @Transactional(rollbackOn = Exception.class)
    public void createNewNcleanAdditionalPage(NcleanAdditionalPages ncleanAdditionalPages){
        if(ncleanAdditionalPagesRepository.existsByDocumentUrl(ncleanAdditionalPages.getDocumentUrl())){
            throw new RuntimeException("URL już istnieje!");
        }

        try{
            ncleanAdditionalPages.setPageButtonNumber(null);
            ncleanAdditionalPages.setPageButtonText(null);
            ncleanAdditionalPages.setPageDesktopImage(null);
            ncleanAdditionalPages.setPageMobileImage(null);
            ncleanAdditionalPages.setPageImageAlt(null);
            ncleanAdditionalPages.setPageTags(null);
            ncleanAdditionalPagesRepository.save(ncleanAdditionalPages);
        } catch (Exception e){
            throw new RuntimeException("Błąd podczas tworzenia podstrony!",e);
        }
    }
    // Aktualizowanie podstrony
    @Transactional(rollbackOn = Exception.class)
    public void updateNcleanAdditionalPage(Long id, NcleanAdditionalPages ncleanAdditionalPages,MultipartFile pageMobileImage,MultipartFile pageDesktopImage){
        boolean urlExists = ncleanAdditionalPagesRepository.existsByDocumentUrlAndIdNot(ncleanAdditionalPages.getDocumentUrl(), id);
        if(urlExists){
            throw new RuntimeException("Podany URL '" + ncleanAdditionalPages.getDocumentUrl() + "' jest już zajęty przez inną podstronę!");
        }
        List<String> uploadedFiles = new ArrayList<>();
        NcleanAdditionalPages ncleanAdditionalPageToUpdate = ncleanAdditionalPagesRepository.findById(id).orElseThrow(() -> new RuntimeException("Nie znaleziono podstrony do edycji!"));
        try{
            ncleanAdditionalPageToUpdate.setDocumentTitle(ncleanAdditionalPages.getDocumentTitle());
            ncleanAdditionalPageToUpdate.setDocumentDescription(ncleanAdditionalPages.getDocumentDescription());
            ncleanAdditionalPageToUpdate.setDocumentUrl(ncleanAdditionalPages.getDocumentUrl());
            ncleanAdditionalPageToUpdate.setDocumentKeywords(ncleanAdditionalPages.getDocumentKeywords());
            ncleanAdditionalPageToUpdate.setPageTitle(ncleanAdditionalPages.getPageTitle());
            if(pageMobileImage != null && !pageMobileImage.isEmpty()){
                String newPath = fileService.saveSingle(pageMobileImage);
                String oldPath = ncleanAdditionalPageToUpdate.getPageMobileImage();

                ncleanAdditionalPageToUpdate.setPageMobileImage(newPath);
                uploadedFiles.add(newPath);
                if(oldPath != null && !oldPath.isEmpty()){
                    try{
                        String fileNameToDelete = oldPath.replace("/uploads/", "");
                        fileService.deleteFiles(fileNameToDelete);
                    } catch (IOException e) {
                        System.out.println("Nie udało sie usunąć starego pliku Mobilnego AdditionalPages: " + oldPath);
                    }
                }
            }
            if(pageDesktopImage != null && !pageDesktopImage.isEmpty()){
                String newPath = fileService.saveSingle(pageDesktopImage);
                String oldPath = ncleanAdditionalPageToUpdate.getPageDesktopImage();
                ncleanAdditionalPageToUpdate.setPageDesktopImage(newPath);
                uploadedFiles.add(newPath);
                if(oldPath != null && !oldPath.isEmpty()){
                    try {
                        String fileNameToDelete = oldPath.replace("/uploads/", "");
                        fileService.deleteFiles(fileNameToDelete);

                    } catch (IOException e) {
                        System.out.println("Nie udało się usunąć starego pliku Desktop AdditionalPages: " + oldPath);
                    }
                }
            }
            ncleanAdditionalPageToUpdate.setPageImageAlt(ncleanAdditionalPages.getPageImageAlt());
            ncleanAdditionalPageToUpdate.setPageBody(ncleanAdditionalPages.getPageBody());
            ncleanAdditionalPageToUpdate.setPageButtonText(ncleanAdditionalPages.getPageButtonText());
            String buttonUrl = "tel:"+ncleanAdditionalPages.getPageButtonNumber();
            ncleanAdditionalPageToUpdate.setPageButtonNumber(buttonUrl);
            ncleanAdditionalPageToUpdate.setPageTags(ncleanAdditionalPages.getPageTags());
            ncleanAdditionalPageToUpdate.setShowLinkInFooter(ncleanAdditionalPages.isShowLinkInFooter());
            ncleanAdditionalPagesRepository.save(ncleanAdditionalPageToUpdate);

        } catch (Exception e) {
            for (String path : uploadedFiles){
                try{
                    fileService.deleteFiles(path.replace("/uploads/", ""));
                } catch (IOException ignored){}
            }
            throw new RuntimeException("Błąd podczas aktualizacji podstrony. Zmiany zostały wycofane.",e);
        }
    }

    // Nowa aktualizacja podstrony
    @Transactional(rollbackOn = Exception.class)
    public void newUpdateNcleanAdditionalPage(Long id,NcleanAdditionalPages ncleanAdditionalPages){
        boolean urlExists = ncleanAdditionalPagesRepository.existsByDocumentUrlAndIdNot(ncleanAdditionalPages.getDocumentUrl(), id);
        if(urlExists){
            throw new RuntimeException("Podany URL '" + ncleanAdditionalPages.getDocumentUrl() + "' jest już zajęty przez inną podstronę!");
        }
        NcleanAdditionalPages ncleanAdditionalPageToUpdate = ncleanAdditionalPagesRepository.findById(id).orElseThrow(() -> new RuntimeException("Nie znaleziono podstrony do edycji!"));

        try{
            ncleanAdditionalPageToUpdate.setDocumentTitle(ncleanAdditionalPages.getDocumentTitle());
            ncleanAdditionalPageToUpdate.setDocumentDescription(ncleanAdditionalPages.getDocumentDescription());
            ncleanAdditionalPageToUpdate.setDocumentUrl(ncleanAdditionalPages.getDocumentUrl());
            ncleanAdditionalPageToUpdate.setDocumentKeywords(ncleanAdditionalPages.getDocumentKeywords());
            ncleanAdditionalPageToUpdate.setPageTitle(ncleanAdditionalPages.getPageTitle());
            ncleanAdditionalPageToUpdate.setShowLinkInFooter(ncleanAdditionalPages.isShowLinkInFooter());
            ncleanAdditionalPagesRepository.save(ncleanAdditionalPageToUpdate);

        } catch (Exception e){
            throw new RuntimeException("Błąd podczas aktualizacji podstrony. Zmiany zostały wycofane: ", e);
        }
    }
    // Pobranie jednej podstrony po id
    public NcleanAdditionalPages getAdditionalPageById(Long id){
        return ncleanAdditionalPagesRepository.findById(id).orElseThrow(() -> new RuntimeException("Nie znaleziono danej podstrony!"));
    }
    // Pobranie podstrony po documentUrl
    public boolean exists(String documentUrl) {
        return ncleanAdditionalPagesRepository.existsByDocumentUrl(documentUrl);
    }

    public NcleanAdditionalPages getAdditionalPageByDocumentUrl(String documentUrl){
        return ncleanAdditionalPagesRepository.getAdditionalPageByDocumentUrl(documentUrl);
    }

    // Usuwanie podstrony
    @Transactional(rollbackOn = Exception.class)
    public void deleteNcleanAdditionalPage(Long id){
        NcleanAdditionalPages additionalPages = ncleanAdditionalPagesRepository.findById(id).orElseThrow(() -> new RuntimeException("Podstrona nie została znaleziona!"));
        if(additionalPages.getPageMobileImage() != null && !additionalPages.getPageMobileImage().isEmpty()) {
            String oldPath = additionalPages.getPageMobileImage();
            try{
                String filePathToDelete = oldPath.replace("/uploads/", "");
                fileService.deleteFiles(filePathToDelete);
            } catch (IOException e) {
                System.out.println("Nie udało sie usunąc pliku mobilnego AdditionalPages: " + oldPath);
            }

        }
        if(additionalPages.getPageDesktopImage() != null && !additionalPages.getPageDesktopImage().isEmpty()) {
            String oldPath = additionalPages.getPageDesktopImage();
            try {
                String filePathToDelete = oldPath.replace("/uploads/", "");
                fileService.deleteFiles(filePathToDelete);
            } catch (IOException e){
                System.out.println("Nie udało sie usunąć pliku desktopowego AdditionalPages: " + oldPath);
            }
        }
        ncleanAdditionalPagesRepository.delete(additionalPages);

    }

    public List<NcleanAdditionalPagesDto> getPagesForSitemap() {
        return ncleanAdditionalPagesRepository.findAll().stream().map(this::convertToDtoForFooter).collect(Collectors.toList());
    }

    public List<NcleanAdditionalPagesDto> getPagesForFooter() {
    return ncleanAdditionalPagesRepository.findAllByShowLinkInFooterTrue()
            .stream()
            .map(this::convertToDtoForFooter)
            .collect(Collectors.toList());
    }

    private NcleanAdditionalPagesDto convertToDtoForFooter (NcleanAdditionalPages ncleanAdditionalPages){
        String documentTitle = ncleanAdditionalPages.getDocumentTitle();
        String htmlUrl = ncleanAdditionalPages.getDocumentUrl();
        return new NcleanAdditionalPagesDto(documentTitle,htmlUrl);
    }
}
