package pl.nclean.crm.records;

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
        String phone = text(value, 30, true).replaceAll("[\\s()-]", "");
        if (phone.matches("[1-9][0-9]{8}")) phone = "+48" + phone;
        if (!phone.matches("\\+[1-9][0-9]{6,14}"))
            throw new IllegalArgumentException("Podaj poprawny telefon z prefiksem lub polski numer 9-cyfrowy.");
        return phone;
    }

    static void changed(int rows) {
        if (rows != 1)
            throw new IllegalArgumentException("Rekord zmienił się lub nie istnieje. Odśwież stronę przed ponowną edycją.");
    }
}
