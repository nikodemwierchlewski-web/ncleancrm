package com.example.Ncleanblogapp.services;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import com.example.Ncleanblogapp.models.MultiMailingBody;
import com.example.Ncleanblogapp.models.NarcoEmailClients;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;

@Service
public class MultiMailingService {
    private static final Logger log = LoggerFactory.getLogger(MultiMailingService.class);

    @Autowired
    private JavaMailSender javaMailSender;

    @Autowired
    private EmailNarcoClientsService emailNarcoClientsService;

    private ScheduledExecutorService scheduledExecutorService = Executors.newScheduledThreadPool(10);
    
    @Value("${spring.mail.username}")
    private String fromMail;

    // UCZYMY SIĘ!!!

    // 1. KROK PIERWSZY -> Zbieramy listę emaili z obiektu NarcoEmailClients
    public List<String> getAllEmailFromEmailNarcoClients(List<NarcoEmailClients> allOfObcjects){                                                                         //steamujemy kolekcje po czym mapujemy(wyszukujemy emaili) po czym uzywamy collect(i za pomocą Collectors zbieramy je do listy)
        // 1.1. Wyciągamy same emaile i wpychamy je do nowej listy za pomocą metody stream().map()
        List<String> onlyEmailsFromAllObjects = allOfObcjects.stream().map(NarcoEmailClients::getEmail).collect(Collectors.toList()); 
        // 1.2. Zwracamy posortowaną listę
        return onlyEmailsFromAllObjects;
        // Zasada SRP (Single Responsibility Principle): Tworzymy metodę, która zajmuje się tylko jedną rzeczą – wyciąganiem adresów e-mail. Dzięki temu kod jest bardziej czytelny i łatwiej go testować.
    }

    // 2. KROK DRUGI -> Sortujemy liste na mniejsze listy za pomocą stworzenia funkcji Która bedzie Listą w środku której będą inne listy. Przyjmujemy tutaj za argument Liste stringów oraz int czyli liczbę która będzie dzielnikiem
    public List<List<String>> getPartsOfList(List<String> listOfAll, int size){
        // 2.1. Tworzymy nową listę w liście
        List<List<String>> partitions = new ArrayList<>();
        // 2.2. Za pomocą pętli for Inicjalizacja: Zaczynamy od i = 0.
        // Krok iteracji: W każdej iteracji zwiększamy i o size, co przesuwa "start" podlisty do kolejnego segmentu.
        // Podział: Za każdym razem dodajemy podlistę, która zawiera maksymalnie size elementów lub mniej (jeśli to ostatnia partia).
        // Koniec pętli: Pętla kończy się, gdy i osiągnie rozmiar listy (listOfAll.size()).
        for(int i = 0; i < listOfAll.size(); i += size){
            // Wkładamy tutaj do naszej Listy list za pomocą subList podzielone listy stringów gdzie  zaczynamy od i = 0 a element toIndex z funkcji sublist wypełniamy Math.min która z obszaru dwóch liczb wybiera tą mniejszą tzn.
            // i + size dla size 100 powoduje to że pierwsza iteracja piętli stworzy sublistę od i = 0 do Math.min(100,np. 300) czyli od 0 do 100.
            partitions.add(listOfAll.subList(i, Math.min(i + size, listOfAll.size())));

            // Przykład działania
                // Załóżmy, że:
                // listOfAll = ["A", "B", "C", "D", "E", "F", "G"] (7 elementów).
                // size = 3.
                // Iteracja 1:
                // i = 0
                // i + size = 3
                // Math.min(3, 7) = 3
                // subList(0, 3) → Zwraca ["A", "B", "C"]
                // Dodajemy ["A", "B", "C"] do partitions.
                // Iteracja 2:
                // i = 3
                // i + size = 6
                // Math.min(6, 7) = 6
                // subList(3, 6) → Zwraca ["D", "E", "F"]
                // Dodajemy ["D", "E", "F"] do partitions.
                // Iteracja 3:
                // i = 6
                // i + size = 9
                // Math.min(9, 7) = 7
                // subList(6, 7) → Zwraca ["G"]
                // Dodajemy ["G"] do partitions.
                // Wynik:
                // partitions = [["A", "B", "C"], ["D", "E", "F"], ["G"]]


                // Dlaczego Math.min jest potrzebne?
                    // Gdybyśmy nie używali Math.min, mogłoby dojść do sytuacji, w której i + size wykracza poza rozmiar listy (listOfAll.size()), np.:

                    // Jeśli listOfAll ma 7 elementów, a i = 6 i size = 3, to:
                    // i + size = 9, ale lista ma tylko 7 elementów.
                    // subList(6, 9) rzuciłoby wyjątek IndexOutOfBoundsException.
                    // Użycie Math.min upewnia nas, że koniec podlisty nigdy nie przekroczy rzeczywistego rozmiaru listy.
        }
        // Zwracamy tutaj Liste list.
        return partitions;
    }

    // 3
    public void executeMail(MultiMailingBody multiMailingBody){
        List<List<String>> partitions = getPartsOfList(getAllEmailFromEmailNarcoClients(emailNarcoClientsService.getAll()), 100);

        for(int i = 0; i <partitions.size(); i++){
            List<String> batch = partitions.get(i);

            scheduledExecutorService.schedule(() -> sendMultiMail(batch,multiMailingBody), i * 2, TimeUnit.SECONDS);
            
        }
    }


    public String sendMultiMail(List<String> addresses,MultiMailingBody multiMailingBody){
        try {
            // Tworzenie wiadomości i wysyłka
            MimeMessage message = javaMailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true);

            helper.setFrom("\"POLONARKO\" <komityw@polonarko.com>");
            helper.setBcc(addresses.toArray(new String[0])); // Lista odbiorców
            helper.setSubject(multiMailingBody.getMailTitle());
            helper.setText(multiMailingBody.getMailBody(), true);

            javaMailSender.send(message);
            log.info("Wysłano paczkę: {} odbiorców", addresses.size());
        } catch (MessagingException | MailException e) {
            // Treść błędu potrafi zawierać adresy odbiorców.
            log.error("Nie wysłano paczki: {} odbiorców, {}", addresses.size(), e.getClass().getSimpleName());
        }

        return "blabla";

    }
    
}
