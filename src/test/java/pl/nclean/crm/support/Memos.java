package pl.nclean.crm.support;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import pl.nclean.crm.notes.NoteService;

/** Saves a note, a task or a goal in tests, with the fields a test does not care about left out. */
public final class Memos {
    private Memos() {}

    public static long save(
            NoteService notes,
            Long id,
            long version,
            UUID token,
            String kind,
            String title,
            String content,
            LocalDate due,
            boolean pinned,
            List<NoteService.Step> steps) {
        return notes.save(
                new NoteService.Form(id, version, token, kind, title, content, due, pinned, steps, null, null));
    }

    public static long save(
            NoteService notes,
            Long id,
            long version,
            UUID token,
            String kind,
            String title,
            String content,
            LocalDate due,
            boolean pinned,
            List<NoteService.Step> steps,
            Boolean mainChoice) {
        return notes.save(
                new NoteService.Form(id, version, token, kind, title, content, due, pinned, steps, mainChoice, null));
    }

    public static long save(
            NoteService notes,
            Long id,
            long version,
            UUID token,
            String kind,
            String title,
            String content,
            LocalDate due,
            boolean pinned,
            List<NoteService.Step> steps,
            Boolean mainChoice,
            NoteService.Options options) {
        return notes.save(new NoteService.Form(
                id, version, token, kind, title, content, due, pinned, steps, mainChoice, options));
    }
}
