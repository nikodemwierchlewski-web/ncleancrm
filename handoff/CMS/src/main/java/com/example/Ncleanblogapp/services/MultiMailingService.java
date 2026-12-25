package com.example.Ncleanblogapp.services;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mail.MailException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import com.example.Ncleanblogapp.models.NewsletterBody;
import com.example.Ncleanblogapp.models.Subscriber;

import jakarta.mail.MessagingException;
import jakarta.mail.SendFailedException;
import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;

@Service
public class MultiMailingService {
    private static final Logger log = LoggerFactory.getLogger(MultiMailingService.class);

    @Autowired
    private JavaMailSender javaMailSender;

    @Autowired
    private EmailNarcoClientsService emailNarcoClientsService;

    private ScheduledExecutorService scheduledExecutorService = Executors.newScheduledThreadPool(10);
    
    // UCZYMY SIĘ!!!

    private static final int BATCH = 100;

    /** Wynik wysyłki: ile osób jest na liście, do ilu już poszło i czy reszta wychodzi w tle. */
    public record Sent(int all, int now, boolean more) {}

    // 1. KROK PIERWSZY -> Zbieramy emaile osób, które zgodziły się na newsletter. Jeden zły adres zatrzymałby całą paczkę, więc go pomijamy.
    public List<String> recipients(){
        return emailNarcoClientsService.subscribers().stream().filter(Subscriber::approved).map(Subscriber::email)
            .filter(MultiMailingService::usable).distinct().toList();
    }

    private static boolean usable(String email){
        try {
            new InternetAddress(email, true);
            return true;
        } catch (AddressException | NullPointerException wrong) {
            return false;
        }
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

    // 3. KROK TRZECI -> Pierwsza paczka idzie od razu, żeby kłopot z pocztą było widać na ekranie. Kolejne wychodzą w tle co dwie sekundy.
    public Sent executeMail(NewsletterBody message){
        List<String> all = recipients();
        if (all.isEmpty()) return new Sent(0, 0, false);
        List<List<String>> partitions = getPartsOfList(all, BATCH);
        int now = sendMultiMail(partitions.get(0), message);
        if (now > 0) for(int i = 1; i <partitions.size(); i++){
            List<String> batch = partitions.get(i);

            scheduledExecutorService.schedule(() -> sendMultiMail(batch,message), i * 2, TimeUnit.SECONDS);
            
        }
        return new Sent(all.size(), now, partitions.size() > 1);
    }


    /** Zwraca, do ilu osób poczta przyjęła wiadomość. */
    int sendMultiMail(List<String> addresses, NewsletterBody content){
        try {
            // Tworzenie wiadomości i wysyłka
            MimeMessage message = javaMailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "utf-8");

            helper.setFrom("\"POLONARKO\" <komityw@polonarko.com>");
            helper.setBcc(addresses.toArray(new String[0])); // Lista odbiorców
            helper.setSubject(content.getTitle());
            helper.setText(content.getBody() + NcleanEmailService.POLO_FOOTER, true);

            javaMailSender.send(message);
            log.info("Wysłano paczkę: {} odbiorców", addresses.size());
            return addresses.size();
        } catch (MessagingException | MailException e) {
            // Treść błędu potrafi zawierać adresy odbiorców.
            int accepted = accepted(e);
            log.error("Nie wysłano do {} z {} odbiorców, {}", addresses.size() - accepted, addresses.size(), e.getClass().getSimpleName());
            return accepted;
        }
    }

    /** Poczta potrafi odrzucić kilka adresów, a do pozostałych wysłać. */
    private static int accepted(Exception failure){
        int accepted = 0;
        if (failure instanceof MailSendException some)
            for (Exception reason : some.getMessageExceptions())
                if (reason instanceof SendFailedException partial && partial.getValidSentAddresses() != null) accepted += partial.getValidSentAddresses().length;
        return accepted;
    }
    
}
