package pl.nclean.crm.shared;

import java.util.Locale;

/** Search that ignores letter case, Polish accents and word order. */
public final class SearchText {
    private static final String ACCENTED="ąćęłńóśźż";
    private static final String PLAIN="acelnoszz";

    private SearchText() {}

    /** Every typed word must occur in the column; the only parameter is words(query), where blank matches all. */
    public static String matches(String column){
        return "NOT EXISTS (SELECT 1 FROM unnest(string_to_array(?,' ')) word WHERE position(word in translate(lower("
            +column+"),'"+ACCENTED+"','"+PLAIN+"'))=0)";
    }
    public static String words(String query){
        String text=query==null ? "" : query.strip().toLowerCase(Locale.ROOT).replaceAll("\\s+"," ");
        for(int i=0;i<ACCENTED.length();i++)text=text.replace(ACCENTED.charAt(i),PLAIN.charAt(i));
        return text;
    }
}
