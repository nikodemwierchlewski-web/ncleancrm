package pl.nclean.crm.records;

import pl.nclean.crm.shared.PhoneNumber;

/** Checks shared by every record typed into a form. Other modules reach them through CrmRecords. */
final class RecordInput {
    private RecordInput() {}

    static String text(String value, int max, boolean required) {
        String text = value == null ? "" : value.strip();
        if (text.length() > max || (required && text.isBlank()))
            throw new IllegalArgumentException("Uzupełnij wymagane pola i sprawdź długość tekstu.");
        return text;
    }

    static String phone(String value) {
        return PhoneNumber.full(text(value, 60, true));
    }

    static void changed(int rows) {
        if (rows != 1)
            throw new IllegalArgumentException("Rekord zmienił się lub nie istnieje. Odśwież stronę przed ponowną edycją.");
    }
}
