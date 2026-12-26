package pl.nclean.crm.online;

import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;

public record VisitRouting(int travel, int setup, int pack, long version, Set<String> nearby) {
    public int gap() {
        return travel + setup + pack;
    }

    public record Visit(LocalDateTime start, LocalDateTime end, Long area) {}

    public record Pair(long a, long b, String label, boolean selected) {
        public String key() {
            return a + "_" + b;
        }
    }

    static VisitRouting load(JdbcTemplate db) {
        var nearby = new HashSet<>(db.queryForList("SELECT a||'_'||b FROM nearby_district", String.class));
        return db.queryForObject(
                "SELECT * FROM visit_routing WHERE id=1",
                (r, i) -> new VisitRouting(
                        r.getInt("travel"), r.getInt("setup"), r.getInt("pack"), r.getLong("version"), nearby));
    }

    public List<Pair> pairs(List<pl.nclean.crm.calendar.CalendarService.District> districts) {
        var values = new ArrayList<Pair>();
        for (var a : districts)
            for (var b : districts)
                if (a.id() < b.id())
                    values.add(new Pair(
                            a.id(), b.id(), a.name() + " ↔ " + b.name(), nearby.contains(a.id() + "_" + b.id())));
        return values;
    }
    /** A mistyped quantity can make a visit last for weeks. It takes one day at most, so it does not close the calendar for customers. */
    static List<Visit> visits(JdbcTemplate db, LocalDateTime from, LocalDateTime until) {
        return db.query(
                """
            SELECT begins,ends,area FROM (SELECT id,begins,least(ends,begins+interval '1 day') AS ends,area,planned FROM visit_window) v
            WHERE planned AND ends>? AND begins<? ORDER BY begins,id
            """,
                (r, i) -> new Visit(
                        r.getObject(1, LocalDateTime.class),
                        r.getObject(2, LocalDateTime.class),
                        r.getObject(3, Long.class)),
                from,
                until);
    }

    private int cost(Long a, Long b) {
        if (a == null || b == null) return 2;
        if (a.equals(b)) return 0;
        return nearby.contains(Math.min(a, b) + "_" + Math.max(a, b)) ? 1 : 3;
    }
    // Prefer a short insertion between neighbours. Never move a confirmed visit.
    int rank(List<Visit> visits, LocalDateTime start, int minutes, long area) {
        return assess(visits, start, minutes, area).rank();
    }

    record Fit(int rank, String reason) {}

    Fit assess(List<Visit> visits, LocalDateTime start, int minutes, long area) {
        var end = start.plusMinutes(minutes);
        Visit before = null, after = null;
        for (var v : visits) {
            if (start.isBefore(v.end().plusMinutes(gap()))
                    && end.plusMinutes(gap()).isAfter(v.start())) return new Fit(-1, "");
            if (!v.start().toLocalDate().equals(start.toLocalDate())) continue;
            if (!v.end().isAfter(start)) before = v;
            else if (after == null) after = v;
        }
        if (before == null && after == null) return new Fit(20000, "Wolny dzień");
        int left = before == null ? 2 : cost(before.area(), area);
        int right = after == null ? 2 : cost(area, after.area());
        long idle = 0;
        if (before != null) idle += Duration.between(before.end(), start).toMinutes() - gap();
        if (after != null) idle += Duration.between(end, after.start()).toMinutes() - gap();
        int affinity = Math.min(left, right);
        if (affinity >= 2) affinity = Math.max(left, right);
        String reason = switch (affinity) {
            case 0 -> "Wizyta w tej samej dzielnicy";
            case 1 -> "Wizyta w pobliskiej dzielnicy";
            default -> "Wolne okno w grafiku";
        };
        return new Fit((int) (affinity * 10000 + (left + right) * 1500 + idle), reason);
    }

    public List<String> advice(List<Visit> visits, LocalDate day) {
        var hints = new ArrayList<String>();
        for (int i = 1; i < visits.size(); i++) {
            var prev = visits.get(i - 1);
            var next = visits.get(i);
            if (!next.start().toLocalDate().equals(day)) continue;
            long missing = Duration.between(next.start(), prev.end().plusMinutes(gap()))
                    .toMinutes();
            if (missing > 0)
                hints.add("Przed wizytą o " + next.start().toLocalTime() + " brakuje " + missing
                        + " min. Sprawdź plan dnia.");
        }
        if (!hints.isEmpty()) return hints;
        var today =
                visits.stream().filter(v -> v.start().toLocalDate().equals(day)).toList();
        int best = 0;
        String swap = null;
        for (int i = 0; i + 1 < today.size(); i++) {
            var a = today.get(i);
            var b = today.get(i + 1);
            if (a.area() == null
                    || b.area() == null
                    || !a.start()
                            .minusMinutes(setup)
                            .isAfter(LocalDateTime.now(pl.nclean.crm.shared.BusinessDates.WARSAW))) continue;
            // Keep each appointment within the original time reserved for it.
            if (!Duration.between(a.start(), a.end()).equals(Duration.between(b.start(), b.end()))) continue;
            int saving = 0;
            if (i > 0) {
                var prev = today.get(i - 1).area();
                saving += cost(prev, a.area()) - cost(prev, b.area());
            }
            if (i + 2 < today.size()) {
                var next = today.get(i + 2).area();
                saving += cost(b.area(), next) - cost(a.area(), next);
            }
            if (saving > best) {
                best = saving;
                swap = "Rozważ zamianę wizyt o " + a.start().toLocalTime() + " i "
                        + b.start().toLocalTime() + ". Dzielnice będą lepiej pogrupowane. Uzgodnij zmianę z klientami.";
            }
        }
        return swap == null ? List.of() : List.of(swap);
    }
}
