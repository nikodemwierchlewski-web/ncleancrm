package pl.nclean.crm.notes;

import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pl.nclean.crm.persistence.RequestReplay;
import pl.nclean.crm.shared.BusinessDates;

@Service
@Transactional(readOnly = true)
public class NoteService {
    public record Step(UUID id, String text, boolean done) {
        private boolean valid() {
            return id != null && text != null && !text.isBlank() && text.length() <= 300;
        }
    }

    public record Entry(
            Long id,
            long version,
            UUID token,
            String kind,
            String title,
            String content,
            LocalDate due,
            boolean pinned,
            boolean completed,
            boolean archived,
            boolean mainGoal,
            boolean todayPinned,
            List<Step> steps) {
        public String label() {
            return switch (kind) {
                case "TASK" -> "Zadanie";
                case "GOAL" -> "Cel";
                default -> "Notatka";
            };
        }

        public Step nextStep() {
            return completed
                    ? null
                    : steps.stream().filter(s -> !s.done).findFirst().orElse(null);
        }

        private boolean unfinished() {
            return steps.stream().anyMatch(s -> !s.done);
        }

        public long doneSteps() {
            return steps.stream().filter(Step::done).count();
        }

        public boolean overdue() {
            return !kind.equals("NOTE")
                    && !completed
                    && !archived
                    && due != null
                    && due.isBefore(BusinessDates.today());
        }
    }

    public record Page(List<Entry> entries, long total, int page) {
        public boolean more() {
            return (page + 1L) * 50 < total;
        }
    }

    private final JdbcTemplate db;
    private final RequestReplay replay;
    private final pl.nclean.crm.tycoon.AchievementService achievements;
    private final ReminderService reminders;
    private final pl.nclean.crm.notifications.EntityReminderService entityReminders;

    public NoteService(
            RequestReplay replay,
            JdbcTemplate db,
            pl.nclean.crm.tycoon.AchievementService achievements,
            ReminderService reminders,
            pl.nclean.crm.notifications.EntityReminderService entityReminders) {
        this.replay = replay;
        this.db = db;
        this.achievements = achievements;
        this.reminders = reminders;
        this.entityReminders = entityReminders;
    }

    public ReminderSchedule.Config reminderConfiguration(Long id) {
        return reminders.configuration(id);
    }

    public record Options(
            Boolean todayPinned,
            ReminderSchedule.Config reminder,
            LocalTime dueTime,
            boolean timePresent,
            pl.nclean.crm.notifications.ReminderPlan.Edit entityReminders) {
        /** The form did not say anything about these fields, so they stay as they are. */
        static final Options NONE = new Options(null, null);

        public Options(Boolean todayPinned, ReminderSchedule.Config reminder) {
            this(todayPinned, reminder, null, false, null);
        }
    }

    public LocalTime dueTime(Long id) {
        if (id == null) return null;
        var value = db.queryForObject("SELECT due_time FROM memo_entry WHERE id=?", java.sql.Time.class, id);
        return value == null ? null : value.toLocalTime();
    }

    public Entry draft() {
        return new Entry(
                null, 0, UUID.randomUUID(), "NOTE", "", "", null, false, false, false, false, false, List.of());
    }

    private void lock() {
        db.queryForObject("SELECT id FROM memo_write_guard WHERE id=1 FOR UPDATE", Integer.class);
    }

    private Entry read(Map<String, Object> r) {
        long id = ((Number) r.get("id")).longValue();
        var steps = db.query(
                "SELECT * FROM memo_step WHERE entry_id=? ORDER BY position",
                (rs, n) -> new Step(rs.getObject("id", UUID.class), rs.getString("text"), rs.getBoolean("done")),
                id);
        return new Entry(
                id,
                ((Number) r.get("version")).longValue(),
                (UUID) r.get("request_token"),
                (String) r.get("kind"),
                (String) r.get("title"),
                (String) r.get("content"),
                r.get("due") == null ? null : ((java.sql.Date) r.get("due")).toLocalDate(),
                (Boolean) r.get("pinned"),
                (Boolean) r.get("completed"),
                (Boolean) r.get("archived"),
                (Boolean) r.get("main_goal"),
                (Boolean) r.get("today_pinned"),
                steps);
    }

    public Entry get(long id) {
        return db.queryForList("SELECT * FROM memo_entry WHERE id=?", id).stream()
                .findFirst()
                .map(this::read)
                .orElseThrow(() -> new IllegalArgumentException("Nie znaleziono wpisu."));
    }

    public Page list(String state, String query, boolean pinned, int page) {
        return list(state, query, pinned, false, page);
    }

    public Page list(String state, String query, boolean pinned, boolean todayPinned, int page) {
        if (!Set.of("active", "done", "archived").contains(state)
                || page < 0
                || page > 200000
                || query == null
                || query.length() > 120) throw new IllegalArgumentException("Sprawdź filtr lub wyszukiwanie.");
        String filter =
                " WHERE (CASE WHEN ?='archived' THEN archived WHEN ?='done' THEN completed AND NOT archived ELSE NOT completed AND NOT archived END) AND (NOT ? OR pinned) AND (NOT ? OR today_pinned) AND "
                        + pl.nclean.crm.shared.SearchText.matches("title||' '||content");
        Object[] args = {state, state, pinned, todayPinned, pl.nclean.crm.shared.SearchText.words(query)};
        long total = db.queryForObject("SELECT count(*) FROM memo_entry" + filter, Long.class, args);
        var parameters = new ArrayList<>(Arrays.asList(args));
        parameters.add(page * 50);
        var entries = db
                .queryForList(
                        "SELECT * FROM memo_entry" + filter
                                + " ORDER BY pinned DESC,due NULLS LAST,updated_at DESC,id DESC LIMIT 50 OFFSET ?",
                        parameters.toArray())
                .stream()
                .map(this::read)
                .toList();
        return new Page(entries, total, page);
    }

    private String todayFilter(Set<Long> covered) {
        return " WHERE today_pinned AND NOT main_goal AND NOT completed AND NOT archived"
                + (covered.isEmpty()
                        ? ""
                        : " AND id NOT IN (" + String.join(",", Collections.nCopies(covered.size(), "?")) + ")");
    }

    public List<Entry> todayPinned() {
        return todayPinned(Set.of());
    }

    public List<Entry> todayPinned(Set<Long> covered) {
        return db
                .queryForList(
                        "SELECT * FROM memo_entry" + todayFilter(covered)
                                + " ORDER BY due NULLS LAST,updated_at DESC,id DESC LIMIT 3",
                        covered.toArray())
                .stream()
                .map(this::read)
                .toList();
    }

    public long todayPinnedCount() {
        return todayPinnedCount(Set.of());
    }

    public long todayPinnedCount(Set<Long> covered) {
        return db.queryForObject(
                "SELECT count(*) FROM memo_entry" + todayFilter(covered), Long.class, covered.toArray());
    }

    public List<Entry> pinned() {
        return db.queryForList("""
                        SELECT *
                        FROM memo_entry
                        WHERE pinned AND NOT completed AND NOT archived
                        ORDER BY due NULLS LAST,pinned_at DESC,id DESC
                        LIMIT 3""").stream().map(this::read).toList();
    }

    public Entry pinnedGoal() {
        return db.queryForList("""
                        SELECT *
                        FROM memo_entry
                        WHERE kind='GOAL' AND pinned AND NOT completed AND NOT archived
                        ORDER BY due NULLS LAST,pinned_at DESC,id DESC
                        LIMIT 1""").stream().findFirst().map(this::read).orElse(null);
    }
    /** The owner selects this explicitly; pinning is independent. */
    public Entry mainGoal() {
        return db.queryForList("SELECT * FROM memo_entry WHERE main_goal").stream()
                .findFirst()
                .map(this::read)
                .orElse(null);
    }

    public record MainGoal(
            long id,
            long version,
            String title,
            LocalDate due,
            boolean completed,
            long done,
            int total,
            Integer percent,
            List<Step> steps) {}

    public MainGoal mainGoalView() {
        var e = mainGoal();
        return e == null
                ? null
                : new MainGoal(
                        e.id,
                        e.version,
                        e.title,
                        e.due,
                        e.completed,
                        e.doneSteps(),
                        e.steps.size(),
                        e.steps.isEmpty() ? null : (int) (100 * e.doneSteps() / e.steps.size()),
                        e.steps);
    }

    private void clearMainExcept(long id) {
        db.update("""
                UPDATE memo_entry
                SET main_goal=FALSE,version=version+1,updated_at=CURRENT_TIMESTAMP
                WHERE main_goal AND id<>?""", id);
    }

    private static void eligibleMain(String kind, boolean archived, boolean completed, List<Step> steps) {
        if (!"GOAL".equals(kind) || archived)
            throw new IllegalArgumentException("Głównym celem może być cel spoza archiwum.");
        if (completed && steps.stream().anyMatch(s -> !s.done))
            throw new IllegalArgumentException(
                    "Przywróć cel do aktywnych i uzupełnij kroki przed wybraniem go jako główny.");
    }

    public long pinnedCount() {
        return db.queryForObject(
                "SELECT count(*) FROM memo_entry WHERE pinned AND NOT completed AND NOT archived", Long.class);
    }

    /** Null main choice keeps the selection, as older clients do not send it; false explicitly clears it. */
    public record Form(
            Long id,
            long version,
            UUID token,
            String kind,
            String title,
            String content,
            LocalDate due,
            boolean pinned,
            List<Step> steps,
            Boolean mainChoice,
            Options options) {
        public Form {
            title = title == null ? "" : title.strip();
            content = content == null ? "" : content;
            if (options == null) options = Options.NONE;
        }

        private void check() {
            if (token == null || !Set.of("NOTE", "TASK", "GOAL").contains(Objects.toString(kind, "")))
                throw new IllegalArgumentException("Wybierz rodzaj wpisu.");
            if (title.isBlank() || title.length() > 160 || content.length() > 5000)
                throw new IllegalArgumentException("Wpisz tytuł do 160 znaków i treść do 5000 znaków.");
            if (due != null) BusinessDates.period(due, "day");
            if (steps == null || steps.size() > 30 || (!kind.equals("GOAL") && !steps.isEmpty()))
                throw new IllegalArgumentException(
                        "Do celu dodaj maksymalnie 30 kroków. Usuń kroki przed zmianą rodzaju wpisu.");
            var ids = new HashSet<UUID>();
            for (var step : steps)
                if (!step.valid() || !ids.add(step.id))
                    throw new IllegalArgumentException(
                            "Kroki muszą mieć różne identyfikatory i tekst od 1 do 300 znaków.");
        }

        private List<Object> payload() {
            return Arrays.asList(
                    kind, title, content, due, pinned, steps, mainChoice, options == Options.NONE ? null : options);
        }
    }

    @Transactional
    public long save(Form form) {
        form.check();
        lock();
        String payload = replay.payload(form.payload());
        if (form.id == null) {
            var saved = db.queryForList("SELECT id FROM memo_entry WHERE request_token=?", Long.class, form.token);
            if (!saved.isEmpty()) return replay.existing("NOTE", form.token, payload, saved.get(0));
        }
        var current = form.id == null ? null : get(form.id);
        if (current != null && current.version != form.version) throw conflict();
        boolean main = becomesMain(form, current);
        boolean today =
                form.options.todayPinned == null ? current != null && current.todayPinned : form.options.todayPinned;
        if (main) clearMainExcept(current == null ? -1 : current.id);
        long id = current == null ? insert(form, main, today) : update(form, main, today);
        saveSteps(id, form.steps);
        saveOptions(id, form);
        if (current == null) replay.remember("NOTE", form.token, payload, id);
        return id;
    }

    private static boolean becomesMain(Form form, Entry current) {
        boolean archived = current != null && current.archived;
        boolean completed = current != null && current.completed;
        if (Boolean.TRUE.equals(form.mainChoice)) eligibleMain(form.kind, archived, completed, form.steps);
        boolean chosen = form.mainChoice == null ? current != null && current.mainGoal : form.mainChoice;
        if (!chosen || archived || !"GOAL".equals(form.kind)) return false;
        eligibleMain(form.kind, false, completed, form.steps);
        return true;
    }

    private long insert(Form form, boolean main, boolean today) {
        return db.queryForObject(
                """
                INSERT INTO memo_entry(request_token,kind,title,content,due,pinned,pinned_at,main_goal,today_pinned)
                VALUES (?,?,?,?,?,?,CASE WHEN ? THEN CURRENT_TIMESTAMP ELSE NULL END,?,?)
                RETURNING id""",
                Long.class,
                form.token,
                form.kind,
                form.title,
                form.content,
                form.due,
                form.pinned,
                form.pinned,
                main,
                today);
    }

    private long update(Form form, boolean main, boolean today) {
        changed(db.update(
                """
                UPDATE memo_entry
                SET kind=?,title=?,content=?,due=?,pinned_at=CASE WHEN ? AND NOT pinned THEN CURRENT_TIMESTAMP
                    ELSE pinned_at END,pinned=?,completed=CASE WHEN ?='NOTE' THEN FALSE ELSE completed END,main_goal=?,
                    today_pinned=?,version=version+1,updated_at=CURRENT_TIMESTAMP
                WHERE id=? AND version=?""",
                form.kind,
                form.title,
                form.content,
                form.due,
                form.pinned,
                form.pinned,
                form.kind,
                main,
                today,
                form.id,
                form.version));
        return form.id;
    }

    private void saveSteps(long id, List<Step> steps) {
        db.update("DELETE FROM memo_step WHERE entry_id=?", id);
        for (int position = 0; position < steps.size(); position++) {
            var step = steps.get(position);
            db.update(
                    "INSERT INTO memo_step(entry_id,id,position,text,done) VALUES (?,?,?,?,?)",
                    id,
                    step.id,
                    position,
                    step.text.strip(),
                    step.done);
        }
    }

    private void saveOptions(long id, Form form) {
        var options = form.options;
        reminders.configure(id, options.reminder);
        if (options.timePresent) {
            if (form.due == null && options.dueTime != null)
                throw new IllegalArgumentException("Podaj datę dla godziny terminu.");
            db.update("UPDATE memo_entry SET due_time=? WHERE id=?", options.dueTime, id);
        }
        if (options.entityReminders != null) entityReminders.save("MEMO", id, options.entityReminders);
        entityReminders.validateAnchor("MEMO", id);
    }

    /** What each button changes. Ticking a step is separate, as it changes the step and not the entry. */
    private static final Map<String, String> CHANGES = Map.of(
            "pin", "pinned=TRUE,pinned_at=CURRENT_TIMESTAMP",
            "unpin", "pinned=FALSE",
            "today-pin", "today_pinned=TRUE",
            "today-unpin", "today_pinned=FALSE",
            "done", "completed=TRUE",
            "reopen", "completed=FALSE",
            "archive", "archived=TRUE,main_goal=FALSE",
            "restore", "archived=FALSE",
            "main", "main_goal=TRUE",
            "unmain", "main_goal=FALSE");

    /** True only when the main goal has just been reached, which the screen celebrates. */
    @Transactional
    public boolean action(long id, long version, String action, UUID step, boolean checked) {
        String change = CHANGES.get(Objects.toString(action, ""));
        if (change == null && !"step".equals(action)) throw new IllegalArgumentException("Nieznana czynność.");
        lock();
        var entry = get(id);
        if (entry.version != version) throw conflict();
        if (change == null) tick(entry, step, checked);
        else {
            checkAction(entry, action);
            if (action.equals("main")) clearMainExcept(id);
            db.update("UPDATE memo_entry SET " + change + " WHERE id=?", id);
        }
        changed(db.update(
                "UPDATE memo_entry SET version=version+1,updated_at=CURRENT_TIMESTAMP WHERE id=? AND version=?",
                id,
                version));
        if (!action.equals("done")) return false;
        if (entry.kind.equals("GOAL")) achievements.goalCompleted(id);
        return entry.mainGoal && !entry.completed;
    }

    private void tick(Entry entry, UUID step, boolean checked) {
        if (entry.archived || (entry.mainGoal && entry.completed) || !entry.kind.equals("GOAL") || step == null)
            throw new IllegalArgumentException("Wybierz krok aktywnego celu.");
        changed(db.update("UPDATE memo_step SET done=? WHERE entry_id=? AND id=?", checked, entry.id, step));
    }

    private static void checkAction(Entry entry, String action) {
        if (action.equals("main")) eligibleMain(entry.kind, entry.archived, entry.completed, entry.steps);
        boolean finishing = action.equals("done");
        if (finishing && entry.mainGoal && (entry.completed || entry.unfinished()))
            throw new IllegalArgumentException(
                    "Najpierw uzupełnij kroki celu. Ukończony cel możesz przywrócić do aktywnych.");
        if ((finishing || action.equals("reopen")) && (entry.kind.equals("NOTE") || entry.archived))
            throw new IllegalArgumentException("Notatkę możesz zarchiwizować; ukończenie dotyczy zadań i celów.");
    }

    private static void changed(int count) {
        if (count != 1) throw conflict();
    }

    private static IllegalArgumentException conflict() {
        return new IllegalArgumentException(
                "Wpis zmienił się w innym oknie. Twoje pola są zachowane. Sprawdź aktualny wpis przed ponownym zapisem.");
    }
}
